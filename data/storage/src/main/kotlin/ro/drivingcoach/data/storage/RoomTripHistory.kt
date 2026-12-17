package ro.drivingcoach.data.storage

import ro.drivingcoach.core.domain.TripHistory
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary

data class HistoryRow(
    val tripId: String,
    val vehicleId: String,
    val startUtc: Long,
    val observedNanos: Long?,
    val eventCount: Long?,
    val outcome: String,
    val distanceMeters: Double?,
    val rules: String,
    val expired: Boolean,
    val quarantined: Boolean,
)

class RoomTripHistory(
    database: CoachDatabase,
) : TripHistory {
    private val dao = database.trips()

    override suspend fun recent(
        beforeUtc: Long,
        limit: Int,
    ): List<TripSummary> {
        require(limit in 1..100)
        return dao.history(beforeUtc, limit).map { row ->
            TripSummary(
                row.tripId,
                row.vehicleId,
                row.startUtc,
                row.observedNanos?.takeIf { it >= 0 },
                TripOutcome.valueOf(row.outcome),
                row.distanceMeters.takeUnless { row.quarantined },
                row.eventCount,
                row.rules,
                row.expired,
                row.quarantined,
            )
        }
    }

    override suspend fun delete(id: String): Boolean = dao.deleteClosed(id) == 1
}
