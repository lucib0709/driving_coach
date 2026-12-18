package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.DataIssue
import ro.drivingcoach.core.domain.EventFact
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.ObservationKey
import ro.drivingcoach.core.domain.RecordedEvents
import ro.drivingcoach.core.domain.ReportFacts
import ro.drivingcoach.core.domain.ReportObservation
import ro.drivingcoach.core.domain.ReportStatus
import ro.drivingcoach.core.domain.ScoreFigures
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary

// What the pinned rules require. Supplied by the caller so this layer holds no numbers of its own.
data class ReportLimits(
    val pinnedRules: String,
    val minimumKm: Double,
    val minimumCoverage: Double,
    val supportedAlgorithm: String,
)

object BuildTripReport {
    private val scored = listOf(EventType.E01, EventType.E02, EventType.E03, EventType.E04, EventType.E05)

    fun build(
        summary: TripSummary,
        evidence: RecordedEvents,
        figures: ScoreFigures?,
        limits: ReportLimits,
    ): ReportFacts {
        val observedNanos = summary.observedNanos?.takeIf { it > 0 }
        val movingNanos = evidence.eligibleMovingNanos?.takeIf { observedNanos != null && it in 1..observedNanos }
        val qualifiedKm = evidence.eligibleDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 }?.div(1000.0)
        val coverage = if (observedNanos != null && movingNanos != null) movingNanos.toDouble() / observedNanos else null
        val issues = issues(summary, evidence, limits, observedNanos, qualifiedKm, coverage)
        val usable = issues.isEmpty()
        val setAsideIds = evidence.feedback.keys
        val events =
            EventType.entries.mapNotNull { type ->
                val rows = evidence.rows.filter { it.type == type }
                if (rows.isEmpty() && type !in scored) return@mapNotNull null
                val aside = rows.count { it.id in setAsideIds }
                val counted = rows.size - aside
                val rate = if (usable && type in scored && qualifiedKm != null && qualifiedKm > 0) counted * 100.0 / qualifiedKm else null
                EventFact(type, rows.size, aside, counted, rate)
            }
        val status =
            when {
                issues.any { it == DataIssue.UNSUPPORTED_ALGORITHM || it == DataIssue.RULES_NOT_PINNED } -> ReportStatus.UNSUPPORTED
                issues.any { it.ordinal in DataIssue.INTERRUPTED.ordinal..DataIssue.EVENT_COUNT_MISMATCH.ordinal } -> ReportStatus.DEGRADED
                issues.isNotEmpty() -> ReportStatus.INSUFFICIENT
                else -> ReportStatus.ASSESSED
            }
        // Either review choice sets the event aside from scoring. Only events present in this record count.
        val excluded = evidence.rows.count { it.id in setAsideIds }
        return ReportFacts(
            status,
            issues,
            observedNanos?.let { it / 1e9 },
            movingNanos?.let { it / 1e9 },
            summary.distanceMeters?.takeIf { it.isFinite() && !summary.quarantined }?.div(1000.0),
            qualifiedKm,
            coverage,
            if (status == ReportStatus.ASSESSED) figures?.anticipation else null,
            events,
            evidence.rows.size,
            excluded,
            figures?.suppressed ?: 0,
            evidence.rows.any { it.type == EventType.E01 },
            minimumKm = limits.minimumKm,
            minimumCoverage = limits.minimumCoverage,
        )
    }

    private fun issues(
        summary: TripSummary,
        evidence: RecordedEvents,
        limits: ReportLimits,
        observedNanos: Long?,
        qualifiedKm: Double?,
        coverage: Double?,
    ): List<DataIssue> =
        buildList {
            if (evidence.algorithm != limits.supportedAlgorithm) add(DataIssue.UNSUPPORTED_ALGORITHM)
            if (evidence.rules != limits.pinnedRules) add(DataIssue.RULES_NOT_PINNED)
            if (summary.outcome != TripOutcome.COMPLETED) add(DataIssue.INTERRUPTED)
            if (summary.rawExpired) add(DataIssue.RAW_EXPIRED)
            if (evidence.limitReached) add(DataIssue.EVIDENCE_TRUNCATED)
            if (!evidence.limitReached && summary.eventCount != null && evidence.rows.size.toLong() != summary.eventCount) {
                add(DataIssue.EVENT_COUNT_MISMATCH)
            }
            if (observedNanos == null || qualifiedKm == null || coverage == null || qualifiedKm <= 0.0) {
                add(DataIssue.NO_EXPOSURE)
            } else {
                if (qualifiedKm < limits.minimumKm) add(DataIssue.DISTANCE_BELOW_MINIMUM)
                if (coverage < limits.minimumCoverage) add(DataIssue.COVERAGE_BELOW_MINIMUM)
            }
        }
}

// One to three neutral observations, or the data-quality reasons when no report is possible. Never advice, never live.
object SelectTips {
    private const val LIMIT = 3

    fun select(facts: ReportFacts): List<ReportObservation> =
        if (facts.status == ReportStatus.ASSESSED) observations(facts) else dataQuality(facts)

    private fun observations(facts: ReportFacts): List<ReportObservation> {
        val scoredFacts = facts.events.filter { it.ratePer100Km != null }
        val common =
            scoredFacts
                .filter { it.counted > 0 }
                .sortedWith(compareByDescending<EventFact> { it.ratePer100Km }.thenBy { it.type })
                .firstOrNull()
        return buildList {
            if (common != null) {
                add(ReportObservation(ObservationKey.MOST_COMMON_EVENT, common.type, common.counted, common.ratePer100Km))
            } else {
                add(ReportObservation(ObservationKey.NO_EVENTS_DETECTED))
            }
            if (facts.setAside > 0) add(ReportObservation(ObservationKey.SET_ASIDE_BY_REVIEW, count = facts.setAside))
            if (facts.overlapping > 0) add(ReportObservation(ObservationKey.OVERLAP_COUNTED_ONCE, count = facts.overlapping))
            if (facts.brakingAmbiguous && facts.events.any { it.type == EventType.E01 && it.counted > 0 }) {
                add(ReportObservation(ObservationKey.BRAKING_CONTEXT))
            }
            facts.coverage?.takeIf { it < 1.0 }?.let { add(ReportObservation(ObservationKey.PARTIAL_COVERAGE, value = it * 100)) }
        }.take(LIMIT)
    }

    private fun dataQuality(facts: ReportFacts): List<ReportObservation> =
        facts.issues
            .map {
                when (it) {
                    DataIssue.UNSUPPORTED_ALGORITHM, DataIssue.RULES_NOT_PINNED -> ReportObservation(ObservationKey.DATA_UNSUPPORTED)
                    DataIssue.INTERRUPTED, DataIssue.RAW_EXPIRED, DataIssue.EVIDENCE_TRUNCATED, DataIssue.EVENT_COUNT_MISMATCH ->
                        ReportObservation(ObservationKey.DATA_DEGRADED)
                    DataIssue.NO_EXPOSURE -> ReportObservation(ObservationKey.DATA_NO_EXPOSURE)
                    DataIssue.DISTANCE_BELOW_MINIMUM -> ReportObservation(ObservationKey.DATA_DISTANCE, value = facts.minimumKm)
                    DataIssue.COVERAGE_BELOW_MINIMUM ->
                        ReportObservation(ObservationKey.DATA_COVERAGE, value = facts.minimumCoverage * 100)
                }
            }.distinctBy { it.key }
            .take(LIMIT)
}
