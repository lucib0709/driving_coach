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
)

data class RecordedEvents(
    val rows: List<DrivingEvent>,
    val limitReached: Boolean,
    val eligibleDistanceMeters: Double?,
    val eligibleMovingNanos: Long?,
    val rules: String,
    val algorithm: String,
    val segments: Long,
)

interface TripHistory {
    suspend fun recent(
        beforeUtc: Long,
        limit: Int,
    ): List<TripSummary>

    suspend fun details(id: String): RecordedEvents?

    suspend fun delete(id: String): Boolean
}
