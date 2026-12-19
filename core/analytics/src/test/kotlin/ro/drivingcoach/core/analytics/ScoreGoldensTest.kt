package ro.drivingcoach.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.QualityLimits
import ro.drivingcoach.core.domain.ScoreWeights

// Numbers mirror config/analytics-v1.json (R3 examples in the test matrix).
private val bundledLimits = QualityLimits(20.0, 0.25, 2.0, 1.0, 5.0, 0.8)
private val bundledWeights =
    ScoreWeights(
        distanceNormalizationKm = 10.0,
        penaltyMultiplier = 5.0,
        smoothness = mapOf(EventType.E01 to 1.0, EventType.E02 to 1.0, EventType.E04 to 1.0),
        anticipation = mapOf(EventType.E03 to 2.0, EventType.E05 to 1.0),
        smoothnessFraction = 0.6,
        anticipationFraction = 0.4,
    )

private fun at(
    id: String,
    type: EventType,
    start: Long,
    end: Long,
) = DrivingEvent(id, type, start, end, -3.0, 30.0, 20.0, false, 1)

private fun run(
    events: List<DrivingEvent>,
    exposure: Exposure,
    ledger: AnnotationLedger = AnnotationLedger(),
) = ScoringPipeline.run(events, exposure, bundledWeights, bundledLimits, ledger)

private fun DimensionScore.value() = (this as DimensionScore.Assessed).value

class ScoreGoldensTest {
    private val full = Exposure(10.0, 1.0)

    // One each of E01, E02 and E04, plus an E03 that overlaps an E05 (the heavier E03 wins).
    private val r3 =
        listOf(
            at("e01", EventType.E01, 0, 10),
            at("e02", EventType.E02, 20, 30),
            at("e04", EventType.E04, 40, 50),
            at("e03", EventType.E03, 60, 80),
            at("e05", EventType.E05, 70, 90),
        )

    @Test
    fun r3WorkedExampleScores85And90And87() {
        val result = run(r3, full)
        assertEquals(85.0, result.report.smoothness.value(), 1e-12)
        assertEquals(90.0, result.report.anticipation.value(), 1e-12)
        assertEquals(87.0, result.report.overall!!, 1e-12)
        assertEquals(listOf("e05"), result.suppressed.map { it.eventId })
        assertEquals(4, result.included.size)
    }

    @Test
    fun excludingOnlyTheHardBrakeGives90EverywhereAndKeepsTheOriginalEvidence() {
        val ledger = AnnotationLedger().apply { annotate("e01", AnnotationKind.FALSE_POSITIVE) }
        val result = run(r3, full, ledger)
        assertEquals(90.0, result.report.smoothness.value(), 1e-12)
        assertEquals(90.0, result.report.anticipation.value(), 1e-12)
        assertEquals(90.0, result.report.overall!!, 1e-12)
        assertEquals(listOf("e01"), result.excluded.map { it.eventId })
        // The input list and the audit stay intact, and undoing restores the first report exactly.
        assertEquals(5, r3.size)
        assertEquals(1, ledger.snapshot().size)
        ledger.undo("e01")
        assertEquals(87.0, run(r3, full, ledger).report.overall!!, 1e-12)
        assertEquals(2, ledger.snapshot().size)
    }

    @Test
    fun justBelowEqualAndAboveTheDistanceGate() {
        assertTrue(run(emptyList(), Exposure(4.999, 1.0)).report.smoothness is DimensionScore.Unassessed)
        assertTrue(run(emptyList(), Exposure(5.0, 1.0)).report.smoothness is DimensionScore.Assessed)
        assertTrue(run(emptyList(), Exposure(5.001, 1.0)).report.smoothness is DimensionScore.Assessed)
    }

    @Test
    fun justBelowEqualAndAboveTheCoverageGate() {
        assertTrue(run(emptyList(), Exposure(10.0, 0.7999)).report.anticipation is DimensionScore.Unassessed)
        assertTrue(run(emptyList(), Exposure(10.0, 0.8)).report.anticipation is DimensionScore.Assessed)
        assertTrue(run(emptyList(), Exposure(10.0, 0.8001)).report.anticipation is DimensionScore.Assessed)
        assertNull(run(emptyList(), Exposure(10.0, 0.7999)).report.overall)
    }

    @Test
    fun noMovementIsUnassessedEvenWithEventsAndNeverPerfectOrPenalised() {
        val none = run(r3, Exposure(0.0, 0.0))
        assertEquals("no exposure", (none.report.smoothness as DimensionScore.Unassessed).reason)
        assertEquals("no exposure", (none.report.anticipation as DimensionScore.Unassessed).reason)
        assertNull(none.report.overall)
    }

    @Test
    fun aTripWithEnoughEvidenceAndNoEventsScoresExactly100() {
        val report = run(emptyList(), full).report
        assertEquals(100.0, report.smoothness.value(), 0.0)
        assertEquals(100.0, report.anticipation.value(), 0.0)
        assertEquals(100.0, report.overall!!, 0.0)
    }

    @Test
    fun overlapAcrossDimensionsIsRetained() {
        // An E02 inside an E03 does not suppress either one: resolution applies only between E03 and E05.
        val result = run(listOf(at("e02", EventType.E02, 0, 100), at("e03", EventType.E03, 10, 20)), full)
        assertTrue(result.suppressed.isEmpty())
        assertEquals(95.0, result.report.smoothness.value(), 1e-12)
        assertEquals(90.0, result.report.anticipation.value(), 1e-12)
    }

    @Test
    fun clusterEventsE10NeverChangeAnyScore() {
        val clean = run(emptyList(), full)
        val clustered = run(listOf(at("e10", EventType.E10, 0, 1000), at("e10b", EventType.E10, 2000, 3000)), full)
        assertEquals(clean.report, clustered.report)
    }

    @Test
    fun inputOrderDoesNotChangeTheReportOrTheSuppressions() {
        val expected = run(r3, full)
        repeat(10) { seed ->
            val shuffled = r3.shuffled(java.util.Random(seed.toLong()))
            val result = run(shuffled, full)
            assertEquals(expected.report, result.report)
            assertEquals(expected.suppressed, result.suppressed)
            assertEquals(expected.included.map { it.id }, result.included.map { it.id })
        }
    }

    @Test
    fun extremeCountsAndDistancesStayFiniteAndInRange() {
        val many = (0 until 200_000).map { at("e$it", EventType.E01, it * 10L, it * 10L + 5) }
        val heavy = run(many, full).report.smoothness.value()
        assertEquals(0.0, heavy, 0.0)
        val longTrip = run(listOf(at("e", EventType.E01, 0, 1)), Exposure(1.0e7, 1.0)).report.smoothness.value()
        assertTrue(longTrip.isFinite() && longTrip in 99.999..100.0)
        assertTrue(run(many, Exposure(1.0e-9, 1.0)).report.smoothness is DimensionScore.Unassessed)
    }

    @Test
    fun theSameInputsAlwaysGiveTheSameBits() {
        val a = run(r3, Exposure(7.3, 0.91)).report
        val b = run(r3.reversed(), Exposure(7.3, 0.91)).report
        assertEquals(a, b)
    }
}
