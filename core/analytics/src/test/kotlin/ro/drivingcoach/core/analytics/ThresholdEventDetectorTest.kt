package ro.drivingcoach.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.MotionSample

// Values mirror config/analytics-v1.json. Tests use the same numbers as the signed bundle.
private val e01 =
    mapOf(
        "maxAcceleration" to -3.0,
        "minDuration" to 0.5,
        "minOnsetSpeed" to 10.0,
        "highIntensityMaxAcceleration" to -4.5,
        "releaseAcceleration" to -2.0,
    )
private val e02 =
    mapOf(
        "minAcceleration" to 2.5,
        "minDuration" to 0.7,
        "minPeakSpeed" to 10.0,
        "releaseAcceleration" to 1.5,
    )
private val e04 =
    mapOf(
        "minAbsLateralAcceleration" to 3.0,
        "minDuration" to 0.7,
        "minSpeed" to 15.0,
        "releaseAbsLateralAcceleration" to 2.0,
    )

private const val PERIOD_NANOS = 40_000_000L // 25 Hz

private class Timeline(
    private val periodNanos: Long = PERIOD_NANOS,
) {
    val samples = mutableListOf<MotionSample>()
    var t = 0L

    fun run(
        seconds: Double,
        speed: Double = 30.0,
        accel: Double = 0.0,
        lateral: Double? = null,
        curvature: Boolean = true,
    ) {
        val count = Math.round(seconds * 1_000_000_000.0 / periodNanos).toInt()
        repeat(count) {
            samples += MotionSample(t, speed, accel, lateral, curvature)
            t += periodNanos
        }
    }

    fun skip(seconds: Double) {
        t += Math.round(seconds * 1_000_000_000.0)
    }
}

private fun detect(
    type: EventType,
    rules: Map<String, Double>,
    timeline: Timeline,
    maxGap: Double = 0.25,
) = ThresholdEventDetector(type, rules, mergeSeconds = 0.5, rearmSeconds = 1.0, maxGapSeconds = maxGap).let { detector ->
    val out = mutableListOf<ro.drivingcoach.core.domain.DrivingEvent>()
    timeline.samples.forEach { out += detector.accept(it) }
    out += detector.finish()
    out
}

class ThresholdEventDetectorTest {
    @Test
    fun exactlyAtOnsetAndDurationQualifies() {
        // 50 ms samples: eleven samples span exactly 0.5 s, the inclusive minimum.
        val at = Timeline(50_000_000L).apply { run(0.55, accel = -3.0) }
        assertEquals(1, detect(EventType.E01, e01, at).size)
        val below = Timeline(50_000_000L).apply { run(0.55, accel = -2.99) }
        assertTrue(detect(EventType.E01, e01, below).isEmpty())
        val short = Timeline(50_000_000L).apply { run(0.5, accel = -4.0) }
        assertTrue(detect(EventType.E01, e01, short).isEmpty())
    }

    @Test
    fun onsetSpeedIsInclusiveAndRequired() {
        assertTrue(detect(EventType.E01, e01, Timeline().apply { run(1.0, speed = 9.9, accel = -4.0) }).isEmpty())
        assertEquals(1, detect(EventType.E01, e01, Timeline().apply { run(1.0, speed = 10.0, accel = -4.0) }).size)
    }

    @Test
    fun highIntensityFlagFollowsSignedPeak() {
        val hard = detect(EventType.E01, e01, Timeline().apply { run(1.0, accel = -4.6) }).single()
        val gentle = detect(EventType.E01, e01, Timeline().apply { run(1.0, accel = -4.0) }).single()
        assertTrue(hard.highIntensity)
        assertTrue(!gentle.highIntensity)
        assertEquals(-4.6, hard.peak, 1e-9)
    }

    @Test
    fun hysteresisKeepsOneEventThroughSmallRebound() {
        val timeline =
            Timeline().apply {
                run(0.6, accel = -3.5)
                run(0.4, accel = -2.5)
                run(0.4, accel = -3.5)
            }
        assertEquals(1, detect(EventType.E01, e01, timeline).size)
    }

    @Test
    fun recurrenceInsideMergeGapIsCoalesced() {
        val timeline =
            Timeline().apply {
                run(0.6, accel = -3.5)
                run(0.3, accel = -1.0)
                run(0.6, accel = -3.5)
                run(1.0, accel = 0.0)
            }
        val event = detect(EventType.E01, e01, timeline).single()
        assertEquals(2, event.mergedEpisodes)
    }

    @Test
    fun recoveryShorterThanRearmSuppressesANewEventButLongerRearms() {
        val suppressed =
            Timeline().apply {
                run(0.6, accel = -3.5)
                run(0.8, accel = -1.0)
                run(0.6, accel = -3.5)
                run(1.0, accel = 0.0)
            }
        assertEquals(1, detect(EventType.E01, e01, suppressed).size)
        val rearmed =
            Timeline().apply {
                run(0.6, accel = -3.5)
                run(1.5, accel = -1.0)
                run(0.6, accel = -3.5)
                run(1.0, accel = 0.0)
            }
        assertEquals(2, detect(EventType.E01, e01, rearmed).size)
    }

    @Test
    fun gapBreaksContinuityAndNeverSpansTheGap() {
        val timeline =
            Timeline().apply {
                run(0.6, accel = -3.5)
                skip(2.0)
                run(0.6, accel = -3.5)
                run(1.0, accel = 0.0)
            }
        val events = detect(EventType.E01, e01, timeline)
        assertEquals(2, events.size)
        assertTrue(events.all { it.endNanos - it.startNanos < 1_000_000_000L })
    }

    @Test
    fun finishFlushesQualifiedEvidenceWithoutExtendingIt() {
        val timeline = Timeline().apply { run(0.8, accel = -3.5) }
        val event = detect(EventType.E01, e01, timeline).single()
        assertEquals(timeline.samples.last().atNanos, event.endNanos)
    }

    @Test
    fun acceleratingEventNeedsPeakSpeed() {
        assertTrue(detect(EventType.E02, e02, Timeline().apply { run(1.0, speed = 5.0, accel = 3.0) }).isEmpty())
        assertEquals(1, detect(EventType.E02, e02, Timeline().apply { run(1.0, speed = 20.0, accel = 3.0) }).size)
    }

    @Test
    fun lateralEventRequiresIndependentCurvatureAndSpeed() {
        val impulseWithoutCurvature = Timeline().apply { run(1.0, speed = 30.0, lateral = 4.0, curvature = false) }
        assertTrue(detect(EventType.E04, e04, impulseWithoutCurvature).isEmpty())
        val slow = Timeline().apply { run(1.0, speed = 10.0, lateral = 4.0) }
        assertTrue(detect(EventType.E04, e04, slow).isEmpty())
        val corner = Timeline().apply { run(1.0, speed = 30.0, lateral = -4.0) }
        assertEquals(1, detect(EventType.E04, e04, corner).size)
    }

    @Test
    fun mirroredTurnsProduceMirroredOnsetsWithoutSignLoss() {
        val left = detect(EventType.E04, e04, Timeline().apply { run(1.0, speed = 30.0, lateral = 4.0) }).single()
        val right = detect(EventType.E04, e04, Timeline().apply { run(1.0, speed = 30.0, lateral = -4.0) }).single()
        assertEquals(left.peak, right.peak, 1e-9)
    }

    @Test
    fun reprocessingIsDeterministic() {
        val timeline =
            Timeline().apply {
                run(0.6, accel = -3.5)
                run(0.3, accel = -1.0)
                run(0.6, accel = -3.5)
            }
        assertEquals(detect(EventType.E01, e01, timeline), detect(EventType.E01, e01, timeline))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedDetectorTypeIsRejected() {
        ThresholdEventDetector(EventType.E03, e01, 0.5, 1.0, 0.25)
    }

    @Test(expected = IllegalArgumentException::class)
    fun mergeMustBeShorterThanRearm() {
        ThresholdEventDetector(EventType.E01, e01, 1.0, 1.0, 0.25)
    }
}
