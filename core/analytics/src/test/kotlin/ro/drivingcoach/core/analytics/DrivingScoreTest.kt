package ro.drivingcoach.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        smoothness = mapOf(EventType.E01 to 1.0, EventType.E02 to 1.0, EventType.E04 to 1.0),
        anticipation = mapOf(EventType.E03 to 2.0, EventType.E05 to 1.0),
        smoothnessFraction = 0.6,
        anticipationFraction = 0.4,
    )

private fun event(
    type: EventType,
    index: Int,
) = DrivingEvent("$type-$index", type, index.toLong(), index + 1L, -3.5, 30.0, 20.0, false, 1)

class DrivingScoreTest {
    @Test
    fun cleanTripScoresFullMarks() {
        val report = DrivingScoreCalculator.score(emptyList(), Exposure(10.0, 0.95), weights, limits)
        assertEquals(100.0, (report.smoothness as DimensionScore.Assessed).value, 1e-12)
        assertEquals(100.0, report.overall!!, 1e-12)
    }

    @Test
    fun weightedRateNormalizesByDistanceExactly() {
        // Five E01 over 10 km gives R = 5 × 10 / 10 = 5, so the dimension is 100 − 5 × 5 = 75.
        val events = (1..5).map { event(EventType.E01, it) }
        val smoothness = DrivingScoreCalculator.score(events, Exposure(10.0, 0.95), weights, limits).smoothness as DimensionScore.Assessed
        assertEquals(75.0, smoothness.value, 1e-12)
        assertEquals(5.0, smoothness.weightedCount, 1e-12)
    }

    @Test
    fun anticipationWeightsAreAppliedPerType() {
        val events = listOf(event(EventType.E03, 1), event(EventType.E05, 2))
        val anticipation =
            DrivingScoreCalculator
                .score(
                    events,
                    Exposure(10.0, 0.95),
                    weights,
                    limits,
                ).anticipation as DimensionScore.Assessed
        assertEquals(3.0, anticipation.weightedCount, 1e-12)
        assertEquals(85.0, anticipation.value, 1e-12)
    }

    @Test
    fun scoreClampsAtZeroAndNeverIncreasesWithMoreEvents() {
        var previous = 100.0
        for (count in 0..200 step 10) {
            val events = (1..count).map { event(EventType.E02, it) }
            val value =
                (
                    DrivingScoreCalculator
                        .score(
                            events,
                            Exposure(10.0, 0.95),
                            weights,
                            limits,
                        ).smoothness as DimensionScore.Assessed
                ).value
            assertTrue(value <= previous)
            assertTrue(value in 0.0..100.0)
            previous = value
        }
        assertEquals(0.0, previous, 1e-12)
    }

    @Test
    fun shortOrPoorlyCoveredExposureIsUnassessedNotZero() {
        val short = DrivingScoreCalculator.score(listOf(event(EventType.E01, 1)), Exposure(4.9, 0.95), weights, limits)
        assertTrue(short.smoothness is DimensionScore.Unassessed)
        assertNull(short.overall)
        val sparse = DrivingScoreCalculator.score(emptyList(), Exposure(10.0, 0.79), weights, limits)
        assertTrue(sparse.anticipation is DimensionScore.Unassessed)
        assertNull(sparse.overall)
        val none = DrivingScoreCalculator.score(emptyList(), Exposure(0.0, 1.0), weights, limits)
        assertEquals("no exposure", (none.smoothness as DimensionScore.Unassessed).reason)
    }

    @Test
    fun overallNeedsBothDimensionsAndUsesConfiguredFractions() {
        val events = listOf(event(EventType.E01, 1), event(EventType.E03, 2))
        val report = DrivingScoreCalculator.score(events, Exposure(10.0, 0.95), weights, limits)
        val s = (report.smoothness as DimensionScore.Assessed).value
        val a = (report.anticipation as DimensionScore.Assessed).value
        assertEquals(0.6 * s + 0.4 * a, report.overall!!, 1e-12)
    }

    @Test
    fun exactDistanceAndCoverageMinimaQualify() {
        val report = DrivingScoreCalculator.score(emptyList(), Exposure(5.0, 0.8), weights, limits)
        assertTrue(report.smoothness is DimensionScore.Assessed)
    }
}
