package ro.drivingcoach

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ro.drivingcoach.core.application.EraseOutcome
import ro.drivingcoach.core.application.VehicleEraser
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRevisions
import ro.drivingcoach.data.obd.ConnectionSources
import ro.drivingcoach.data.obd.SessionArbiter
import ro.drivingcoach.data.storage.AdapterEntity
import ro.drivingcoach.data.storage.CheckpointWriter
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RoomGarageRepository
import ro.drivingcoach.data.storage.RoomTripHistory
import ro.drivingcoach.data.storage.SelectionEntity
import ro.drivingcoach.data.storage.StoragePolicy
import ro.drivingcoach.data.storage.VehicleEntity
import java.time.Instant

// Synthetic data only. Removing one vehicle must take its trips and fingerprint and leave everything else alone.
class VehicleErasureTest : SessionClock {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "synthetic-erasure-${System.nanoTime()}.db"
    private lateinit var db: CoachDatabase
    private lateinit var writer: CheckpointWriter
    private var nanos = 0L
    private var revision = 0L
    private val event = DrivingEvent("synthetic", EventType.E01, 0, 1, -3.0, 35.0, 25.0, false, 1)
    private val checks = context.getSharedPreferences("vehicle_checks", 0)

    override fun elapsed() = Tick(nanos)

    override fun utc(): Instant = Instant.ofEpochMilli(100L + nanos / 1_000_000)

    @Before
    fun open() {
        db = CoachDatabase.open(context, name)
        val policy =
            StoragePolicy.parse(
                context.assets
                    .open("config/storage-v1.json")
                    .bufferedReader()
                    .use { it.readText() },
            )
        writer = CheckpointWriter(db, policy, this, TripRevisions("rules", "snapshot", "cal", "decoder", "algo")) { Long.MAX_VALUE }
    }

    @After
    fun cleanup() {
        db.close()
        context.deleteDatabase(name)
        checks
            .edit()
            .remove(CAR_A)
            .remove(CAR_B)
            .commit()
    }

    private suspend fun trip(
        id: String,
        vehicle: String,
        close: Boolean,
    ) {
        // The writer only opens a trip for the vehicle and adapter currently selected.
        db.garage().writeSelection(SelectionEntity(1, ++revision, vehicle, null, ADAPTER))
        writer.open(id, vehicle, ADAPTER)
        nanos += 10_000_000
        val sent = elapsed()
        writer.append(
            id,
            Observation(
                "replay",
                Telemetry.Sample(elapsed(), Signal.SPEED, Origin.SYNTHETIC, Reading.Measured(20.0)),
                sent,
                "ecu1",
                "valid",
            ),
            listOf(event),
        )
        if (close) {
            writer.checkpoint(id, elapsed())
            writer.finish(id, TripOutcome.COMPLETED)
        }
    }

    @Test
    fun removingOneVehicleDeletesItsClosedTripsAndEvidenceAndKeepsEverythingElse() =
        runBlocking {
            val garage = db.garage()
            garage.upsertVehicle(VehicleEntity(CAR_A, "generic-obd2", 7, "a".repeat(64), null, null, null, null, null))
            garage.upsertVehicle(VehicleEntity(CAR_B, "generic-obd2", 7, "a".repeat(64), null, null, null, null, null))
            garage.upsertAdapter(AdapterEntity(ADAPTER, "00:11:22:33:44:55", null))
            trip("a1", CAR_A, close = true)
            trip("a2", CAR_A, close = true)
            trip("b1", CAR_B, close = true)
            trip("a-live", CAR_A, close = false)
            val history = RoomTripHistory(db)
            assertEquals(2, history.deleteForVehicle(CAR_A))
            assertNull(db.trips().trip("a1"))
            assertNull(db.trips().checkpoint("a1", 1, 1))
            assertTrue(db.trips().events("a2", 1, 1).isEmpty())
            assertNotNull(db.trips().trip("b1"))
            assertEquals(1, db.trips().events("b1", 1, 1).size)
            // A trip that is still open is not a closed trip and is left alone.
            assertNotNull(db.trips().trip("a-live"))
            assertEquals(0, history.deleteForVehicle(CAR_A))
            val repository = RoomGarageRepository(db)
            repository.removeVehicle(InstanceId(CAR_A), 500)
            assertEquals(listOf(CAR_B), repository.snapshot().vehicles.map { it.id.value })
            assertEquals(1, repository.snapshot().adapters.size)
            assertEquals(1, history.all().size)
        }

    @Test
    fun fingerprintsAreForgottenPerVehicleAndSweptWhenTheVehicleIsGone() {
        val sources = ConnectionSources(context, SessionArbiter())
        checks
            .edit()
            .putString(CAR_A, "x")
            .putString(CAR_B, "y")
            .commit()
        sources.forgetIdentity(InstanceId(CAR_A))
        assertNull(checks.getString(CAR_A, null))
        assertEquals("y", checks.getString(CAR_B, null))
        // Sweeping to an empty garage removes what is left, and repeating it changes nothing.
        sources.retainIdentities(emptySet())
        assertNull(checks.getString(CAR_B, null))
        sources.retainIdentities(emptySet())
        sources.forgetIdentity(InstanceId(CAR_A))
    }

    @Test
    fun anEraseInterruptedAfterTheTripsStepFinishesWhenRepeatedAfterARestart() =
        runBlocking {
            val garage = db.garage()
            garage.upsertVehicle(VehicleEntity(CAR_A, "generic-obd2", 7, "a".repeat(64), null, null, null, null, null))
            garage.upsertAdapter(AdapterEntity(ADAPTER, "00:11:22:33:44:55", null))
            trip("a1", CAR_A, close = true)
            checks.edit().putString(CAR_A, "x").commit()
            // The process stops right after the trips are gone: the vehicle and its fingerprint are still there.
            assertEquals(1, RoomTripHistory(db).deleteForVehicle(CAR_A))
            db.close()
            db = CoachDatabase.open(context, name)
            assertEquals(listOf(CAR_A), RoomGarageRepository(db).snapshot().vehicles.map { it.id.value })
            assertEquals("x", checks.getString(CAR_A, null))
            val sources = ConnectionSources(context, SessionArbiter())
            val repository = RoomGarageRepository(db)
            val eraser = VehicleEraser(RoomTripHistory(db), { false }, repository::removeVehicle, { sources.forgetIdentity(it) }, { 9L })
            assertEquals(EraseOutcome.DONE, eraser.erase(InstanceId(CAR_A)))
            assertEquals(0, eraser.removedTrips)
            assertTrue(repository.snapshot().vehicles.isEmpty())
            assertNull(checks.getString(CAR_A, null))
            // And once more, as a user retrying after the same interruption would.
            assertEquals(EraseOutcome.DONE, eraser.erase(InstanceId(CAR_A)))
        }
}

private const val CAR_A = "11111111-1111-4111-8111-11111111111a"
private const val CAR_B = "11111111-1111-4111-8111-11111111111b"

private const val ADAPTER = "adapter-one-1"
