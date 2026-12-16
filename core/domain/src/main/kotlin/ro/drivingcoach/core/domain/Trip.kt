package ro.drivingcoach.core.domain

// Durable trip writes. Implementations must commit each call atomically and report failures by throwing.
interface TripStore {
    suspend fun open(
        tripId: String,
        vehicleId: String,
        adapterId: String,
    )

    suspend fun checkpoint(
        tripId: String,
        at: Tick,
    )

    suspend fun finish(
        tripId: String,
        outcome: TripOutcome,
    )
}

enum class TripOutcome { COMPLETED, INTERRUPTED }

sealed interface RecordingStatus {
    data object Idle : RecordingStatus

    data class Recording(
        val tripId: String,
        val liveSources: Set<String>,
        val lastCheckpoint: Tick?,
        val degraded: Boolean,
    ) : RecordingStatus

    data class Completed(
        val tripId: String,
    ) : RecordingStatus

    data class Interrupted(
        val tripId: String,
        val reason: String,
    ) : RecordingStatus
}
