package ro.drivingcoach.core.domain

// append queues observations. Only acknowledged checkpoints and terminal writes are durable.
interface TripStore {
    val checkpointIntervalMillis: Long

    suspend fun open(
        tripId: String,
        vehicleId: String,
        adapterId: String,
    )

    fun append(
        tripId: String,
        observation: Observation,
        events: List<DrivingEvent> = emptyList(),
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
    ) : RecordingStatus {
        fun checkpointAgeNanos(now: Tick): Long? = lastCheckpoint?.let { (now.nanos - it.nanos).coerceAtLeast(0) }
    }

    data class Completed(
        val tripId: String,
    ) : RecordingStatus

    data class Interrupted(
        val tripId: String,
        val reason: String,
    ) : RecordingStatus
}
