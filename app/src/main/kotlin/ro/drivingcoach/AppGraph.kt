package ro.drivingcoach

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.application.ConnectVehicle
import ro.drivingcoach.core.application.GarageService
import ro.drivingcoach.core.domain.InterruptedTrip
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.TripRevisions
import ro.drivingcoach.data.obd.ConnectionSources
import ro.drivingcoach.data.obd.SessionArbiter
import ro.drivingcoach.data.storage.CheckpointWriter
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RecoveryReader
import ro.drivingcoach.data.storage.RoomCapabilityHistory
import ro.drivingcoach.data.storage.RoomGarageRepository
import ro.drivingcoach.data.storage.StoragePolicy
import ro.drivingcoach.data.vehiclecatalog.BundledCatalog

class AppGraph(
    private val context: Context,
) {
    private val catalog =
        BundledCatalog {
            val names = requireNotNull(context.assets.list("vehicle-profiles"))
            names
                .filter { it.endsWith(".json") && !it.endsWith(".schema.json") }
                .associateWith { name ->
                    context.assets.open("vehicle-profiles/$name").use { it.readBytes() }
                }
        }

    private val database = CoachDatabase.open(context)

    private val repository = RoomGarageRepository(database)
    private val sources = ConnectionSources(context, arbiter)
    val garageService = GarageService(repository, catalog)
    val connection =
        ConnectVehicle(
            repository,
            catalog,
            repository,
            sources.directory,
            sources.source(false),
            sources.source(true),
            RoomCapabilityHistory(database),
        )

    private val policy by lazy {
        context.assets
            .open("config/storage-v1.json")
            .bufferedReader()
            .use { StoragePolicy.parse(it.readText()) }
    }

    suspend fun recoverJournal(): List<InterruptedTrip> =
        withContext(Dispatchers.IO) {
            startup.withLock {
                recovered ?: RecoveryReader(database, policy, System::currentTimeMillis).recover().also { recovered = it }
            }
        }

    suspend fun journal(
        clock: SessionClock,
        revisions: TripRevisions,
    ): CheckpointWriter {
        recoverJournal()
        return CheckpointWriter(database, policy, clock, revisions) { context.filesDir.usableSpace }
    }

    // Activity recreation during recording must never interrupt the service's live session.
    private companion object {
        val arbiter = SessionArbiter()
        val startup = Mutex()
        var recovered: List<InterruptedTrip>? = null
    }
}
