package ro.drivingcoach.data.storage

import androidx.room.withTransaction
import ro.drivingcoach.core.domain.EventFeedback
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.RecordedEvents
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
    val fusedDistanceMeters: Double? = null,
    val fusedObservedNanos: Long? = null,
    val fusedUnknownNanos: Long? = null,
)

private fun fusionOf(row: HistoryRow): FusionSummary? {
    val distance = row.fusedDistanceMeters ?: return null
    val observed = row.fusedObservedNanos ?: return null
    val unknown = row.fusedUnknownNanos ?: return null
    return runCatching { FusionSummary(distance, observed, unknown) }.getOrNull()
}

class RoomTripHistory(
    private val database: CoachDatabase,
) : TripHistory {
    private val dao = database.trips()

    override suspend fun recent(
        beforeUtc: Long,
        limit: Int,
    ): List<TripSummary> {
        require(limit in 1..100)
        return page(beforeUtc, limit)
    }

    override suspend fun all(max: Int): List<TripSummary> {
        require(max in 1..10_000)
        return page(Long.MAX_VALUE, max)
    }

    override suspend fun deleteAll(): Int = dao.deleteAllClosed()

    private suspend fun page(
        beforeUtc: Long,
        limit: Int,
    ): List<TripSummary> =
        dao.history(beforeUtc, limit).map { row ->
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
                if (row.quarantined) null else fusionOf(row),
            )
        }

    override suspend fun details(id: String): RecordedEvents? =
        database.withTransaction {
            val trip = dao.trip(id)?.takeIf { it.outcome != null && !it.quarantined } ?: return@withTransaction null
            val rows = dao.reportEvents(id, 501)
            RecordedEvents(
                rows.take(500).map { row -> ChunkCodec.decodeEvent(row).copy(id = row.key()) },
                rows.size > 500,
                trip.eligibleDistanceMeters,
                trip.eligibleMovingNanos,
                trip.rules,
                trip.algorithm,
                trip.segment,
                dao
                    .feedback(id)
                    .mapNotNull { item ->
                        item.kind?.let(EventFeedback::valueOf)?.let { item.eventKey to it }
                    }.toMap(),
            )
        }

    override suspend fun recordFeedback(
        id: String,
        eventKey: String,
        choice: EventFeedback?,
    ) {
        database.withTransaction {
            val current = dao.feedback(id).singleOrNull { it.eventKey == eventKey }?.kind
            require(dao.reportEvents(id, 500).any { it.key() == eventKey })
            if (current != choice?.name) {
                dao.insert(
                    EventFeedbackEntity(tripId = id, eventKey = eventKey, kind = choice?.name, utcMillis = System.currentTimeMillis()),
                )
            }
        }
    }

    private fun EventEntity.key(): String = "$segment.$batch.$position"

    override suspend fun delete(id: String): Boolean = dao.deleteClosed(id) == 1
}
