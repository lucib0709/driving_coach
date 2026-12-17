package ro.drivingcoach

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ro.drivingcoach.core.domain.AdapterBinding
import ro.drivingcoach.core.domain.CapabilitySnapshot
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LocalDriver
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.SignalEvidence
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.VehicleInstance
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RoomCapabilityHistory
import ro.drivingcoach.data.storage.RoomGarageRepository
import java.io.File

class GarageRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val digest = "b".repeat(64)
    private val fileName = "garage-test-${System.nanoTime()}.db"
    private var db: CoachDatabase? = null

    @Before
    fun open() {
        db = CoachDatabase.open(context, fileName)
    }

    @After
    fun close() {
        db?.close()
        context.getDatabasePath(fileName).delete()
    }

    private fun repo() = RoomGarageRepository(requireNotNull(db))

    private fun vehicle(nickname: String?) =
        VehicleInstance(InstanceId.random(), "dacia-spring-i-2021", 1, digest, "EU", null, 2021, null, nickname)

    private fun driver(
        id: String,
        name: String,
    ) = LocalDriver(id, name, consentedAtMillis = 10, revokedAtMillis = null)

    @Test
    fun twoInstancesOfOneModelKeepIndependentDriversAcrossRestart() =
        runBlocking {
            val repo = repo()
            val first = vehicle("Spring A")
            val second = vehicle("Spring B")
            repo.saveVehicle(first)
            repo.saveVehicle(second)
            repo.saveDriver(driver("driver-ana-01", "Ana"))
            repo.saveDriver(driver("driver-ion-02", "Ion"))
            repo.select(first.id, "driver-ana-01", null, 100)
            repo.select(second.id, "driver-ion-02", null, 200)

            db?.close()
            db = CoachDatabase.open(context, fileName)
            val snapshot = repo().snapshot()
            assertEquals(setOf(first.id, second.id), snapshot.vehicles.map { it.id }.toSet())
            assertEquals(second.id, snapshot.selection.vehicleId)
            assertEquals("driver-ion-02", snapshot.selection.driverId)
            assertEquals(2L, snapshot.selection.revision)
        }

    @Test
    fun nullableFieldsRoundTrip() =
        runBlocking {
            val repo = repo()
            val bare = VehicleInstance(InstanceId.random(), "generic-obd2", 1, digest, null, null, null, null, null)
            repo.saveVehicle(bare)
            val stored = repo.snapshot().vehicles.single()
            assertEquals(bare, stored)
        }

    @Test
    fun failedSelectionKeepsThePreviousConsistentSelection() =
        runBlocking {
            val repo = repo()
            val car = vehicle("Spring")
            repo.saveVehicle(car)
            repo.select(car.id, null, null, 100)
            val failure =
                runCatching { repo.select(InstanceId.random(), null, null, 200) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
            val snapshot = repo.snapshot()
            assertEquals(car.id, snapshot.selection.vehicleId)
            assertEquals(1L, snapshot.selection.revision)
            assertEquals(1, repo.revisions().size)
        }

    @Test
    fun revokedOrNeverGivenConsentCannotBeSelected() =
        runBlocking {
            val repo = repo()
            val car = vehicle("Spring")
            repo.saveVehicle(car)
            repo.saveDriver(LocalDriver("driver-new-03", "Mara", consentedAtMillis = null, revokedAtMillis = null))
            assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.select(car.id, "driver-new-03", null, 1) } }
            repo.saveDriver(driver("driver-ana-01", "Ana"))
            repo.select(car.id, "driver-ana-01", null, 2)
            repo.revokeConsent("driver-ana-01", 30)
            val snapshot = repo.snapshot()
            assertNull(snapshot.selection.driverId)
            assertEquals(car.id, snapshot.selection.vehicleId)
            assertTrue(snapshot.drivers.single { it.id == "driver-ana-01" }.revokedAtMillis == 30L)
            assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.select(car.id, "driver-ana-01", null, 4) } }
            Unit
        }

    @Test
    fun removingTheSelectedVehicleClearsOnlyThatSelection() =
        runBlocking {
            val repo = repo()
            val kept = vehicle("Keep")
            val removed = vehicle("Remove")
            repo.saveVehicle(kept)
            repo.saveVehicle(removed)
            repo.select(removed.id, null, null, 10)
            repo.removeVehicle(removed.id, 20)
            val snapshot = repo.snapshot()
            assertEquals(listOf(kept.id), snapshot.vehicles.map { it.id })
            assertNull(snapshot.selection.vehicleId)
            assertEquals(2L, snapshot.selection.revision)
        }

    @Test
    fun revisionsPinTheCatalogDigestInForceAtEachChange() =
        runBlocking {
            val repo = repo()
            val car = vehicle("Spring")
            repo.saveVehicle(car)
            repo.select(car.id, null, null, 5)
            repo.removeVehicle(car.id, 6)
            val history = repo.revisions()
            assertEquals(listOf(1L, 2L), history.map { it.revision })
            assertEquals(digest, history.first().catalogDigest)
            // The pinned fact survives removal of the vehicle itself.
            assertEquals(car.id, history.first().vehicleId)
            assertNull(history.last().vehicleId)
        }

    @Test
    fun adapterBindingsStayPrivateToTheirRow() =
        runBlocking {
            val repo = repo()
            repo.saveAdapter(AdapterBinding("adapter-one-1", "00:11:22:33:44:55", "fw-1"))
            assertEquals(
                "00:11:22:33:44:55",
                repo
                    .snapshot()
                    .adapters
                    .single()
                    .routingId,
            )
            assertTrue(File(context.getDatabasePath(fileName).path).exists())
        }

    @Test
    fun capabilityHistoryPinsContextAndSurvivesReopen() =
        runBlocking {
            val garage = repo()
            var car = vehicle(null)
            val adapter = AdapterBinding("synthetic-adapter", "private-test", null)
            garage.saveVehicle(car)
            garage.saveAdapter(adapter)
            garage.select(car.id, null, adapter.id, 1)
            val selection = garage.snapshot().selection
            val history = RoomCapabilityHistory(requireNotNull(db))
            val speed = SignalEvidence(setOf("ecu-7E8"), null, Tick(10), 1000, 3, 2.5, 2.0)
            val initial =
                CapabilitySnapshot(
                    "r1",
                    Origin.STANDARD_OBD,
                    setOf(Signal.SPEED),
                    mapOf(Signal.SPEED to speed),
                    Tick(10),
                    2.5,
                    "v1",
                    "a".repeat(64),
                )
            var frame = SetupFrame(initial, "A6", IdentityEvidence.MANUAL, emptyMap(), emptyMap(), null)

            suspend fun record(id: String) {
                frame = frame.copy(snapshot = frame.snapshot.copy(revision = id))
                history.record(selection, car, frame, 10)
            }
            record("r1")
            record("r2")
            frame = frame.copy(snapshot = initial.copy(evidence = mapOf(Signal.SPEED to speed.copy(hz = 1.0))))
            record("r3")
            frame = frame.copy(protocol = "A8")
            record("r4")
            frame = frame.copy(snapshot = frame.snapshot.copy(firmwareDigest = "c".repeat(64)))
            record("r5")
            car = car.copy(catalogRevision = 2)
            garage.saveVehicle(car)
            record("r6")
            frame = frame.copy(snapshot = frame.snapshot.copy(evidence = mapOf(Signal.SPEED to speed.copy(responders = setOf("ecu-7E9")))))
            record("r7")
            val fake = frame.copy(snapshot = initial.copy(origin = Origin.SYNTHETIC))
            assertTrue(runCatching { history.record(selection, car, fake, 11) }.exceptionOrNull() is IllegalArgumentException)
            garage.select(car.id, null, adapter.id, 12)
            assertTrue(runCatching { record("r8") }.exceptionOrNull() is LinkException)
            db?.close()
            db = CoachDatabase.open(context, fileName)
            val dao = requireNotNull(db).capabilities()
            assertEquals("r7", dao.latest(car.id.value)?.revision)
            assertEquals("r1", dao.revision("r2")?.previous)
            assertTrue(dao.changes("r2").isEmpty())
            assertEquals("USABLE", dao.changes("r3").single().previousStatus)
            assertEquals("LOW_RATE", dao.changes("r3").single().status)
            for (id in listOf("r4", "r5", "r6", "r7")) assertTrue(requireNotNull(dao.revision(id)).invalidated)
            assertEquals("ecu-7E8", dao.signals("r1").single().responders)
            repo().removeVehicle(car.id, 13)
            assertNull(dao.latest(car.id.value))
            assertTrue(dao.signals("r1").isEmpty())
        }
}
