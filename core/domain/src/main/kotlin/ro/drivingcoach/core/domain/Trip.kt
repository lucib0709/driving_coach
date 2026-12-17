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

    fun appendClosingEvents(
        tripId: String,
        events: List<DrivingEvent>,
    ) = Unit

    suspend fun checkpoint(
        tripId: String,
        at: Tick,
    )

    suspend fun startReconnectedSegment(
        tripId: String,
        capabilityRevision: String,
        at: Tick,
    ): Unit = error("reconnect is unavailable")

    // Optional shadow exposure from source fusion. Stores that do not keep it ignore it.
    suspend fun recordFusion(
        tripId: String,
        summary: FusionSummary,
    ) = Unit

    suspend fun finish(
        tripId: String,
        outcome: TripOutcome,
    )
}

// Distance and time accounting from the experimental fusion path. It never replaces the primary distance.
data class FusionSummary(
    val distanceMeters: Double,
    val observedNanos: Long,
    val unknownNanos: Long,
) {
    init {
        require(distanceMeters.isFinite() && distanceMeters >= 0 && observedNanos >= 0 && unknownNanos >= 0)
    }
}

enum class TripOutcome { COMPLETED, INTERRUPTED }

enum class SourceState { LIVE, LOST, RECONNECTING }

enum class MountState { PARKED_WINDOW, STRAIGHT_MOVEMENT, ESTIMATED, INVALIDATED }

// Counts since the trip started. watermark is the newest accepted sample time. Older samples are journaled as gaps.
data class SourceQuality(
    val state: SourceState,
    val samples: Long,
    val gaps: Long,
    val dropped: Long,
    val watermark: Tick?,
)

sealed interface RecordingStatus {
    data object Idle : RecordingStatus

    // Published at the checkpoint cadence and on source loss, never per sample.
    data class Recording(
        val tripId: String,
        val liveSources: Set<String>,
        val lastCheckpoint: Tick?,
        val degraded: Boolean,
        val sources: Map<String, SourceQuality> = emptyMap(),
        val startedAt: Tick? = null,
        val analysisFailed: Boolean = false,
        val mountState: MountState? = null,
    ) : RecordingStatus {
        fun checkpointAgeNanos(now: Tick): Long? = lastCheckpoint?.let { (now.nanos - it.nanos).coerceAtLeast(0) }

        fun elapsedNanos(now: Tick): Long? = startedAt?.let { (now.nanos - it.nanos).coerceAtLeast(0) }
    }

    data class Completed(
        val tripId: String,
    ) : RecordingStatus

    data class Interrupted(
        val tripId: String,
        val reason: String,
    ) : RecordingStatus
}
