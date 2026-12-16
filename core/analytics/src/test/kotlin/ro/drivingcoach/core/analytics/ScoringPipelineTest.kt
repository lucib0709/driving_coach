package ro.drivingcoach.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.QualityLimits
import ro.drivingcoach.core.domain.ScoreWeights

private val limits = QualityLimits(20.0, 0.25, 2.0, 1.0, 5.0, 0.8)
private val weights =
    ScoreWeights(
        distanceNormalizationKm = 10.0,
        penaltyMultiplier = 5.0,
        smoothness = mapOf(EventType.E01 to 1.0),
        anticipation = mapOf(EventType.E03 to 2.0, EventType.E05 to 1.0),
        smoothnessFraction = 0.6,
        anticipationFraction = 0.4,
    )

private fun ev(
    id: String,
    type: EventType,
    start: Long,
    end: Long,
) = DrivingEvent(id, type, start, end, -3.0, 30.0, 20.0, false, 1)

class ScoringPipelineTest {
    private val exposure = Exposure(10.0, 0.95)

    @Test
    fun annotatedEventIsExcludedAndUndoRestoresTheExactReport() {
        val events = listOf(ev("E01-1", EventType.E01, 0, 10))
        val ledger = AnnotationLedger()
        val baseline = ScoringPipeline.run(events, exposure, weights, limits, ledger)
        ledger.annotate("E01-1", AnnotationKind.NECESSARY)
        val excluded = ScoringPipeline.run(events, exposure, weights, limits, ledger)
        assertEquals(listOf(Excluded("E01-1", AnnotationKind.NECESSARY)), excluded.excluded)
        assertTrue(excluded.included.isEmpty())
        ledger.undo("E01-1")
        val restored = ScoringPipeline.run(events, exposure, weights, limits, ledger)
        assertEquals(baseline.report, restored.report)
        assertEquals(2, ledger.snapshot().size)
    }

    @Test
    fun overlappingAnticipationEventsKeepTheHigherWeightOnly() {
        val e03 = ev("E03-5", EventType.E03, 0, 100)
        val e05 = ev("E05-1", EventType.E05, 50, 150)
        val result = ScoringPipeline.run(listOf(e05, e03), exposure, weights, limits, AnnotationLedger())
        assertEquals(listOf("E03-5"), result.included.map { it.id })
        assertEquals(listOf(Suppressed("E05-1", "E03-5")), result.suppressed)
    }

    @Test
    fun touchingHalfOpenIntervalsAreBothKept() {
        val a = ev("E03-1", EventType.E03, 0, 100)
        val b = ev("E05-2", EventType.E05, 100, 200)
        val result = ScoringPipeline.run(listOf(a, b), exposure, weights, limits, AnnotationLedger())
        assertEquals(2, result.included.size)
        assertTrue(result.suppressed.isEmpty())
    }

    @Test
    fun exclusionsAreAppliedBeforeOverlapResolution() {
        val e03 = ev("E03-1", EventType.E03, 0, 100)
        val e05 = ev("E05-2", EventType.E05, 50, 150)
        val ledger = AnnotationLedger()
        ledger.annotate("E03-1", AnnotationKind.FALSE_POSITIVE)
        val result = ScoringPipeline.run(listOf(e03, e05), exposure, weights, limits, ledger)
        assertEquals(listOf("E05-2"), result.included.map { it.id })
        assertTrue(result.suppressed.isEmpty())
    }

    @Test
    fun recomputationIsDeterministicAndRawEventsAreUnchanged() {
        val events = listOf(ev("E01-1", EventType.E01, 0, 10), ev("E01-2", EventType.E01, 30, 40))
        val ledger = AnnotationLedger()
        ledger.annotate("E01-2", AnnotationKind.FALSE_POSITIVE)
        val first = ScoringPipeline.run(events, exposure, weights, limits, ledger)
        val second = ScoringPipeline.run(events, exposure, weights, limits, ledger)
        assertEquals(first, second)
        assertEquals(listOf(ev("E01-1", EventType.E01, 0, 10), ev("E01-2", EventType.E01, 30, 40)), events)
    }

    @Test(expected = IllegalArgumentException::class)
    fun undoWithoutAnActiveAnnotationIsRejected() {
        AnnotationLedger().undo("missing")
    }
}
