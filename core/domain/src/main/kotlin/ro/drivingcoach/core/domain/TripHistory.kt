package ro.drivingcoach.core.domain

data class TripSummary(
    val id: String,
    val vehicleId: String,
    val startUtc: Long,
    val observedNanos: Long?,
    val outcome: TripOutcome,
    val distanceMeters: Double?,
    val eventCount: Long?,
    val rules: String,
    val rawExpired: Boolean,
    val quarantined: Boolean,
    val fusion: FusionSummary? = null,
)

enum class EventFeedback { NECESSARY, FALSE_POSITIVE }

data class RecordedEvents(
    val rows: List<DrivingEvent>,
    val limitReached: Boolean,
    val eligibleDistanceMeters: Double?,
    val eligibleMovingNanos: Long?,
    val rules: String,
    val algorithm: String,
    val segments: Long,
    val feedback: Map<String, EventFeedback>,
)

interface TripHistory {
    suspend fun recent(
        beforeUtc: Long,
        limit: Int,
    ): List<TripSummary>

    suspend fun details(id: String): RecordedEvents?

    suspend fun recordFeedback(
        id: String,
        eventKey: String,
        choice: EventFeedback?,
    )

    suspend fun delete(id: String): Boolean

    // Every closed trip, newest first, up to a fixed cap. Used for export previews and exports.
    suspend fun all(max: Int = 5_000): List<TripSummary>

    // Removes every closed trip with its chunks, events, feedback and fusion figures. A trip still recording is left alone.
    suspend fun deleteAll(): Int
}
