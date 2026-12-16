package ro.drivingcoach.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.MotionSample

private val e03 =
    mapOf(
        "minAcceleration" to 1.5,
        "minAccelerationDuration" to 0.7,
        "minSpeedGain" to 5.0,
        "maxTransitionGap" to 5.0,
        "maxDeceleration" to -2.0,
        "minDecelerationDuration" to 0.5,
        "minSpeedLoss" to 5.0,
    )
private val e05 = mapOf("minCycles" to 3.0, "minSpeedSwing" to 8.0, "windowSeconds" to 60.0)
private val e10 = mapOf("minEvents" to 3.0, "windowSeconds" to 300.0)

private const val STEP = 50_000_000L // 20 Hz

private class Feed {
    val samples = mutableListOf<MotionSample>()
    var t = 0L

    fun hold(
        seconds: Double,
        speed: (Int) -> Double,
        accel: Double,
    ) {
        val n = Math.round(seconds * 1e9 / STEP).toInt()
        repeat(n) { i ->
            samples += MotionSample(t, speed(i), accel, null, false)
            t += STEP
        }
    }

    fun idle(seconds: Double) = hold(seconds, { 30.0 }, 0.0)
}

private fun runE03(feed: Feed): List<DrivingEvent> {
    val d = AnticipationGainLossDetector(e03)
    val out = mutableListOf<DrivingEvent>()
    feed.samples.forEach { out += d.accept(it) }
    return out + d.finish()
}

private fun runE05(feed: Feed): List<DrivingEvent> {
    val d = SpeedOscillationDetector(e05)
    val out = mutableListOf<DrivingEvent>()
    feed.samples.forEach { out += d.accept(it) }
    return out
}

class PatternDetectorsTest {
    private fun gainThenBrake(
        gap: Double,
        brakeSpeedLoss: Double = 10.0,
        brakeSeconds: Double = 0.8,
    ): Feed =
        Feed().apply {
            hold(1.0, { 20.0 + it * 0.3 }, 2.0)
            idle(gap)
            hold(brakeSeconds, { 30.0 - brakeSpeedLoss * (it + 1) / (brakeSeconds * 20.0) }, -2.5)
            idle(1.0)
        }

    @Test
    fun gainThenBrakeWithinTransitionGapEmitsOneEvent() {
        val events = runE03(gainThenBrake(gap = 2.0))
        assertEquals(1, events.size)
        assertEquals(EventType.E03, events.single().type)
    }

    @Test
    fun transitionLongerThanTheGapEmitsNothing() {
        assertTrue(runE03(gainThenBrake(gap = 6.0)).isEmpty())
    }

    @Test
    fun insufficientSpeedLossOrShortBrakeEmitsNothing() {
        assertTrue(runE03(gainThenBrake(gap = 2.0, brakeSpeedLoss = 3.0)).isEmpty())
        assertTrue(runE03(gainThenBrake(gap = 2.0, brakeSeconds = 0.3)).isEmpty())
    }

    @Test
    fun aGainIsConsumedOnlyOnce() {
        val feed = gainThenBrake(gap = 1.0)
        feed.hold(1.0, { 30.0 - it * 0.1 }, -2.5)
        assertEquals(1, runE03(feed).size)
    }

    @Test
    fun threeCyclesOfSpeedSwingEmitOnceAndConsumeTheLegs() {
        // Six legs of 10 km/h alternating, all within 60 s.
        val feed = Feed()
        var base = 20.0
        for (leg in 0 until 6) {
            val target = if (leg % 2 == 0) base + 10.0 else base - 10.0
            feed.hold(2.0, { i -> base + (target - base) * (i + 1) / 40.0 }, 0.0)
            base = target
        }
        feed.idle(1.0)
        assertEquals(1, runE05(feed).size)
    }

    @Test
    fun smallSwingsAreNotCycles() {
        val feed = Feed()
        var base = 20.0
        for (leg in 0 until 8) {
            val target = if (leg % 2 == 0) base + 4.0 else base - 4.0
            feed.hold(2.0, { i -> base + (target - base) * (i + 1) / 40.0 }, 0.0)
            base = target
        }
        assertTrue(runE05(feed).isEmpty())
    }

    @Test
    fun clusterEmitsOnEntryAndRearmsBelowThreshold() {
        val cluster = EventClusterDetector(e10)

        fun event(endSeconds: Long) =
            DrivingEvent(
                "E01-$endSeconds",
                EventType.E01,
                endSeconds * 1_000_000_000L,
                endSeconds * 1_000_000_000L,
                -3.5,
                30.0,
                20.0,
                false,
                1,
            )
        assertEquals(null, cluster.accept(event(10)))
        assertEquals(null, cluster.accept(event(20)))
        val entry = cluster.accept(event(30))
        assertEquals(EventType.E10, entry?.type)
        assertEquals(null, cluster.accept(event(40)))
        // Once the earlier events age out, the cluster rearms and a fresh cluster emits again.
        assertEquals(null, cluster.accept(event(400)))
        assertEquals(null, cluster.accept(event(410)))
        assertEquals(EventType.E10, cluster.accept(event(420))?.type)
    }

    @Test(expected = IllegalArgumentException::class)
    fun clusterNeverClustersItsOwnOutput() {
        EventClusterDetector(e10).accept(DrivingEvent("E10-1", EventType.E10, 1, 1, 0.0, 0.0, 0.0, false, 1))
    }
}
