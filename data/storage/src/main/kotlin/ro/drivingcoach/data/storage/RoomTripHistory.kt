package ro.drivingcoach.data.storage

import androidx.room.withTransaction
import ro.drivingcoach.core.domain.AnnotationResult
import ro.drivingcoach.core.domain.EventFeedback
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.RecordedEvents
import ro.drivingcoach.core.domain.Rescorer
import ro.drivingcoach.core.domain.ScoreFigures
import ro.drivingcoach.core.domain.ScoreRevision
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.SpeedSample
import ro.drivingcoach.core.domain.SpeedTrace
import ro.drivingcoach.core.domain.Telemetry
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
    val decoder: String = "",
    val algorithm: String = "",
    val profileDigest: String = "",
    val distanceSource: String? = null,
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

    override suspend fun deleteForVehicle(vehicleId: String): Int = dao.deleteClosedForVehicle(vehicleId)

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
                "decoder:${row.decoder}|algorithm:${row.algorithm}|profile:${row.profileDigest.take(
                    16,
                )}|distance:${row.distanceSource ?: "none"}",
            )
        }

    override suspend fun details(id: String): RecordedEvents? = database.withTransaction { load(id) }

    override suspend fun speedTrace(
        id: String,
        maxSamples: Int,
    ): SpeedTrace? {
        require(maxSamples in 1..200_000)
        return database.withTransaction {
            dao.trip(id)?.takeIf { it.outcome != null && !it.quarantined && !it.expired } ?: return@withTransaction null
            val keys = dao.chunkKeys(id)
            if (keys.isEmpty()) return@withTransaction null
            val samples = ArrayList<SpeedSample>()
            val breaks = ArrayList<Long>()
            var incomplete = false
            var breakPending = false
            var segment = keys.first().segment
            for (key in keys) {
                if (key.segment != segment) {
                    segment = key.segment
                    breakPending = true
                }
                val rows =
                    dao.chunk(id, key.segment, key.batch)?.let { runCatching { ChunkCodec.decode(it) }.getOrNull() }
                if (rows == null) {
                    incomplete = true
                    breakPending = true
                    continue
                }
                for (row in rows) {
                    when (val item = row.telemetry) {
                        is Telemetry.Gap -> if (item.reason != GapReason.OUT_OF_ORDER) breaks += item.at.nanos
                        is Telemetry.Sample -> {
                            val reading = item.reading
                            if (item.signal == Signal.SPEED && item.origin != Origin.PHONE && reading is Reading.Measured) {
                                if (samples.size >= maxSamples) {
                                    incomplete = true
                                    return@withTransaction SpeedTrace(samples, breaks, incomplete)
                                }
                                if (breakPending) {
                                    breaks += item.at.nanos
                                    breakPending = false
                                }
                                samples += SpeedSample(item.at.nanos, reading.value)
                            }
                        }
                    }
                }
            }
            SpeedTrace(samples, breaks, incomplete)
        }
    }

    // Must run inside a transaction so the evidence, the feedback and the revision number come from one moment.
    private suspend fun load(id: String): RecordedEvents? {
        val trip = dao.trip(id)?.takeIf { it.outcome != null && !it.quarantined } ?: return null
        val rows = dao.reportEvents(id, 501)
        return RecordedEvents(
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
            dao.latestRevision(id),
        )
    }

    override suspend fun annotate(
        id: String,
        eventKey: String,
        choice: EventFeedback?,
        expectedRevision: Int,
        commandId: String,
        rescore: Rescorer,
    ): AnnotationResult {
        require(commandId.isNotBlank() && commandId.length <= 64)
        return database.withTransaction {
            dao.revisionByCommand(id, commandId)?.let { return@withTransaction AnnotationResult.Duplicate(it.revision) }
            val evidence = load(id) ?: return@withTransaction AnnotationResult.NotFound
            if (evidence.rows.none { it.id == eventKey }) return@withTransaction AnnotationResult.NotFound
            if (evidence.revision != expectedRevision) return@withTransaction AnnotationResult.Conflict(evidence.revision)
            if (evidence.feedback[eventKey] == choice) return@withTransaction AnnotationResult.Unchanged(evidence.revision)
            val after = evidence.feedback.toMutableMap().also { if (choice == null) it.remove(eventKey) else it[eventKey] = choice }
            val beforeFigures = rescore.figures(evidence, evidence.feedback) ?: return@withTransaction AnnotationResult.Unavailable
            val afterFigures = rescore.figures(evidence, after) ?: return@withTransaction AnnotationResult.Unavailable
            val now = System.currentTimeMillis()
            dao.insert(EventFeedbackEntity(tripId = id, eventKey = eventKey, kind = choice?.name, utcMillis = now))
            val next = evidence.revision + 1
            dao.insert(
                ScoreRevisionEntity(
                    id,
                    next,
                    evidence.revision.takeIf { it > 0 },
                    commandId,
                    eventKey,
                    choice?.name,
                    now,
                    evidence.rules,
                    beforeFigures.columns(),
                    afterFigures.columns(),
                ),
            )
            AnnotationResult.Applied(next)
        }
    }

    override suspend fun revisions(id: String): List<ScoreRevision> =
        dao.revisions(id).map {
            ScoreRevision(
                it.tripId,
                it.revision,
                it.supersedes,
                it.commandId,
                it.eventKey,
                it.choice?.let(EventFeedback::valueOf),
                it.utcMillis,
                it.rules,
                it.before.figures(),
                it.after.figures(),
            )
        }

    private fun ScoreFigures.columns() = FiguresColumns(anticipation, unassessedReason, included, excluded, suppressed, raw)

    private fun FiguresColumns.figures() = ScoreFigures(anticipation, unassessedReason, included, excluded, suppressed, raw)

    private fun EventEntity.key(): String = "$segment.$batch.$position"

    override suspend fun delete(id: String): Boolean = dao.deleteClosed(id) == 1
}
