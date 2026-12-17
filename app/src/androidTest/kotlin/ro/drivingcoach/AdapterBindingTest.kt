package ro.drivingcoach

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.application.ConnectVehicle
import ro.drivingcoach.core.application.ConnectionState
import ro.drivingcoach.core.domain.AdapterBinding
import ro.drivingcoach.core.domain.AdapterDirectory
import ro.drivingcoach.core.domain.CapabilitySnapshot
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.PairedAdapter
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.SetupSource
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.VehicleInstance
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RoomCapabilityHistory
import ro.drivingcoach.data.storage.RoomGarageRepository
import ro.drivingcoach.data.vehiclecatalog.BundledCatalog

class AdapterBindingTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val choice = PairedAdapter("synthetic-adapter", "Synthetic", true)
    private var allowed = false
    private var revoke = false
    private var evidence = IdentityEvidence.MISMATCH
    private val directory =
        object : AdapterDirectory {
            override suspend fun paired(known: List<AdapterBinding>) = listOf(choice)

            override fun binding(id: String): AdapterBinding {
                if (!allowed) throw SecurityException()
                check(id == choice.id)
                return AdapterBinding(choice.id, "synthetic-private", null)
            }
        }
    private val source =
        object : SetupSource {
            override fun observe(target: SetupTarget) =
                flow {
                    val snapshot =
                        CapabilitySnapshot(
                            "synthetic-test",
                            Origin.STANDARD_OBD,
                            setOf(Signal.SPEED),
                            observedAt = Tick(1),
                            decoder = "test",
                        )
                    emit(SetupFrame(snapshot, null, evidence, emptyMap(), emptyMap(), null))
                    if (revoke) throw SecurityException()
                }
        }

    @Test
    fun deniedMismatchGrantRevocationAndStaleSelection() =
        runBlocking {
            val db = CoachDatabase.inMemory(context)
            try {
                val catalog =
                    BundledCatalog {
                        context.assets
                            .list("vehicle-profiles")
                            .orEmpty()
                            .filter { it.endsWith(".json") && !it.endsWith(".schema.json") }
                            .associateWith { context.assets.open("vehicle-profiles/$it").use { stream -> stream.readBytes() } }
                    }
                val profile = catalog.catalog().first { it.generic }
                val repo = RoomGarageRepository(db)
                val vehicle =
                    VehicleInstance(InstanceId.random(), profile.id, profile.revision, profile.digest, null, null, null, null, null)
                repo.saveVehicle(vehicle)
                repo.select(vehicle.id, null, null, 1)
                val selection = repo.snapshot().selection
                val service = ConnectVehicle(repo, catalog, repo, directory, source, source, RoomCapabilityHistory(db))

                suspend fun connect() = service.connect(selection, choice, parked = true, consent = true).toList()
                assertEquals(ConnectionState.Failed(LinkFailure.PERMISSION), connect().last())
                allowed = true
                assertEquals(ConnectionState.Failed(LinkFailure.WRONG_CAR), connect().last())
                assertTrue(repo.snapshot().adapters.isEmpty())
                evidence = IdentityEvidence.MATCH
                revoke = true
                val frames = connect()
                val ready = frames.filterIsInstance<ConnectionState.Connected>().single()
                assertEquals(choice.id, ready.selection.adapterId)
                assertEquals(ready.selection, repo.snapshot().selection)
                assertEquals(ConnectionState.Failed(LinkFailure.PERMISSION), frames.last())
                assertEquals(ConnectionState.Failed(LinkFailure.SELECTION), connect().single())
                assertEquals(2, repo.revisions().size)
            } finally {
                db.close()
            }
        }
}
