package ro.drivingcoach.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SpeedFusionTest {
    private val ms = 1_000_000L
    private val rules = FusionRules(250 * ms, 1_000 * ms, 2_500 * ms, 1.0, 1.0, 400.0)

    private fun obd(
        atMs: Long,
        kmh: Double,
    ) = SpeedPoint(atMs * ms, kmh, SpeedSource.OBD)

    private fun gnss(
        atMs: Long,
        kmh: Double,
        accuracy: Double? = 0.5,
    ) = SpeedPoint(atMs * ms, kmh, SpeedSource.GNSS, accuracy)

    private fun run(points: List<SpeedPoint>): Pair<List<FusedSpeed>, FusedExposure> {
        val fusion = SpeedFusion(rules)
        val out = points.flatMap { fusion.accept(it) } + fusion.finish()
        return out to fusion.exposure()
    }

    @Test
    fun constantSpeedIntegratesToTheKnownDistance() {
        val (_, exposure) = run((0..10).map { obd(it * 1_000L, 36.0) })
        assertEquals(100.0, exposure.distanceMeters, 1e-9)
        assertEquals(1.0, exposure.coverage, 0.0)
        assertEquals(10_000 * ms, exposure.movingNanos)
    }

    @Test
    fun irregularSamplingUsesTrapezoids() {
        val (_, exposure) = run(listOf(obd(0, 0.0), obd(400, 36.0), obd(1_000, 72.0)))
        assertEquals((18.0 / 3.6 * 0.4 / 1) + (54.0 / 3.6 * 0.6), exposure.distanceMeters, 1e-9)
    }

    @Test
    fun aGapIsUnknownTimeNeverDistance() {
        val (_, exposure) = run(listOf(obd(0, 36.0), obd(1_000, 36.0), obd(5_000, 36.0), obd(6_000, 36.0)))
        assertEquals(20.0, exposure.distanceMeters, 1e-9)
        assertEquals(4_000 * ms, exposure.unknownNanos)
        assertEquals(2.0 / 6.0, exposure.coverage, 1e-12)
    }

    @Test
    fun anExplicitBreakAccountsForTheTimeUntilNewData() {
        val fusion = SpeedFusion(rules)
        fusion.accept(obd(0, 36.0))
        fusion.accept(obd(1_000, 36.0))
        fusion.breakAt(1_500 * ms)
        fusion.accept(obd(3_000, 36.0))
        fusion.accept(obd(4_000, 36.0))
        fusion.finish()
        val exposure = fusion.exposure()
        assertEquals(20.0, exposure.distanceMeters, 1e-9)
        assertEquals(2_000 * ms, exposure.unknownNanos)
    }

    @Test
    fun deliveryOrderInsideTheAllowanceDoesNotChangeTheResult() {
        val points = (0..40).map { obd(it * 100L, 20.0 + it % 7) }
        val expected = run(points)
        repeat(20) { seed ->
            val random = Random(seed)
            val shuffled = points.chunked(2).flatMap { it.shuffled(random) }
            assertEquals(expected, run(shuffled))
        }
    }

    @Test
    fun lateAndDuplicateReadingsAreCountedNotUsed() {
        val fusion = SpeedFusion(rules)
        fusion.accept(obd(0, 10.0))
        fusion.accept(obd(2_000, 10.0))
        fusion.accept(obd(100, 10.0))
        fusion.accept(obd(2_000, 99.0))
        fusion.finish()
        assertEquals(1L, fusion.rejections()[Rejection.LATE])
        assertEquals(1L, fusion.rejections()[Rejection.DUPLICATE])
    }

    @Test
    fun implausibleUnitsAreRejected() {
        val fusion = SpeedFusion(rules)
        listOf(obd(0, -1.0), obd(10, 5_000.0), obd(20, Double.NaN), gnss(30, 10.0, accuracy = -1.0)).forEach { fusion.accept(it) }
        assertEquals(4L, fusion.rejections()[Rejection.IMPLAUSIBLE])
        assertEquals(0.0, fusion.exposure().distanceMeters, 0.0)
    }

    @Test
    fun gnssFillsOnlyWhereObdIsAbsentAndNeverDoubleCounts() {
        val points =
            (0..3).map { obd(it * 500L, 36.0) } +
                (0..8).map { gnss(it * 500L, 36.0) } +
                (6..10).map { gnss(it * 1_000L, 36.0) }
        val (out, exposure) = run(points)
        assertTrue(out.filter { it.source == SpeedSource.GNSS }.none { it.nanos <= (1_500 + 1_000) * ms })
        val obdMeters = exposure.obdMeters
        assertEquals(15.0, obdMeters, 1e-9)
        assertTrue(exposure.gnssMeters > 0.0)
        assertTrue(out.none { it.source == SpeedSource.GNSS && it.derivativeEligible })
    }

    @Test
    fun poorOrMissingGnssAccuracyIsRejected() {
        val fusion = SpeedFusion(rules)
        fusion.accept(gnss(0, 30.0, accuracy = 3.0))
        fusion.accept(gnss(1_000, 30.0, accuracy = null))
        fusion.finish()
        assertEquals(2L, fusion.rejections()[Rejection.GNSS_ACCURACY])
        assertEquals(0.0, fusion.exposure().distanceMeters, 0.0)
    }

    @Test
    fun aSourceSwitchIsNotBridged() {
        val (_, exposure) = run(listOf(obd(0, 36.0), obd(500, 36.0), gnss(3_000, 36.0), gnss(4_000, 36.0)))
        assertEquals(5.0, exposure.obdMeters, 1e-9)
        assertEquals(10.0, exposure.gnssMeters, 1e-9)
        assertEquals(2_500 * ms, exposure.unknownNanos)
    }

    @Test
    fun standstillCountsAsObservedButNotMoving() {
        val (_, exposure) = run((0..5).map { obd(it * 1_000L, 0.0) })
        assertEquals(0.0, exposure.distanceMeters, 0.0)
        assertEquals(5_000 * ms, exposure.observedNanos)
        assertEquals(0L, exposure.movingNanos)
    }
}
