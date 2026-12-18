package ro.drivingcoach

import ro.drivingcoach.core.analytics.Annotation
import ro.drivingcoach.core.analytics.AnnotationKind
import ro.drivingcoach.core.analytics.AnnotationLedger
import ro.drivingcoach.core.analytics.DimensionScore
import ro.drivingcoach.core.analytics.Exposure
import ro.drivingcoach.core.analytics.ScoringPipeline
import ro.drivingcoach.core.application.ReportLimits
import ro.drivingcoach.core.domain.EventFeedback
import ro.drivingcoach.core.domain.RecordedEvents
import ro.drivingcoach.core.domain.Rescorer
import ro.drivingcoach.core.domain.RuleSet
import ro.drivingcoach.core.domain.ScoreFigures
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary

// Recomputes the experimental anticipation figure from stored events, the pinned rules and the stored exposure.
// Raw events are never touched. Any condition that makes the figure untrustworthy returns null so history cannot change.
internal object ScoreRescoring {
    fun limits(rules: RuleSet) =
        ReportLimits(
            "${rules.version}-${rules.digest}",
            rules.quality.scoreMinEligibleKm,
            rules.quality.scoreMinMovingTimeCoverage,
            "speed-experimental-v1",
        )

    fun rescorer(
        rules: RuleSet?,
        summary: TripSummary,
    ) = Rescorer { evidence, feedback -> figures(rules, summary, evidence, feedback) }

    fun figures(
        rules: RuleSet?,
        summary: TripSummary,
        evidence: RecordedEvents,
        feedback: Map<String, EventFeedback>,
    ): ScoreFigures? {
        if (rules == null || evidence.rules != "${rules.version}-${rules.digest}") return null
        val exposure = exposure(summary, evidence) ?: return null
        val annotations = feedback.map { (id, kind) -> Annotation(id, AnnotationKind.valueOf(kind.name), revoked = false) }
        val result = ScoringPipeline.run(evidence.rows, exposure, rules.score, rules.quality, AnnotationLedger(annotations))
        val anticipation = result.report.anticipation
        return ScoreFigures(
            (anticipation as? DimensionScore.Assessed)?.value,
            (anticipation as? DimensionScore.Unassessed)?.reason,
            result.included.size,
            result.excluded.size,
            result.suppressed.size,
            evidence.rows.size,
        )
    }

    fun exposure(
        summary: TripSummary,
        evidence: RecordedEvents,
    ): Exposure? {
        if (evidence.algorithm != "speed-experimental-v1" ||
            evidence.limitReached ||
            evidence.rows.size.toLong() != summary.eventCount ||
            summary.outcome != TripOutcome.COMPLETED
        ) {
            return null
        }
        val time = summary.observedNanos?.takeIf { it > 0 } ?: return null
        val moving = evidence.eligibleMovingNanos?.takeIf { it in 1..time } ?: return null
        val distance = evidence.eligibleDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
        return Exposure(distance / 1000, moving.toDouble() / time)
    }
}
