package ro.drivingcoach.core.analytics

import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventDetector
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.MotionSample
import kotlin.math.abs
import kotlin.math.roundToLong

private fun nanosOf(seconds: Double): Long {
    require(seconds.isFinite() && seconds >= 0) { "invalid duration $seconds" }
    return (seconds * 1_000_000_000.0).roundToLong()
}

// E03: a qualifying gain phase followed, within the transition gap, by a qualifying loss phase.
// The event spans from the end of the gain to the start of the loss. Each gain is consumed by at most one loss.
class AnticipationGainLossDetector(
    private val rules: Map<String, Double>,
) : EventDetector {
    private val gainDurationNanos = nanosOf(rules.getValue("minAccelerationDuration"))
    private val lossDurationNanos = nanosOf(rules.getValue("minDecelerationDuration"))
    private val transitionNanos = nanosOf(rules.getValue("maxTransitionGap"))

    private class Gain(
        val startNanos: Long,
        val startSpeed: Double,
    )

    private class Settled(
        val endNanos: Long,
        val endSpeed: Double,
    )

    private class Loss(
        val startNanos: Long,
        val startSpeed: Double,
    )

    private var gain: Gain? = null
    private var lastGainNanos = 0L
    private var lastGainSpeed = 0.0
    private var settled: Settled? = null
    private var loss: Loss? = null
    private var lastLossNanos = 0L

    override fun accept(sample: MotionSample): List<DrivingEvent> {
        val emitted = mutableListOf<DrivingEvent>()
        val a = sample.longitudinalAcceleration
        val t = sample.atNanos
        val gainPhase = gain
        if (gainPhase != null) {
            if (a >= rules.getValue("minAcceleration")) {
                lastGainNanos = t
                lastGainSpeed = sample.speedKmh
            } else {
                gain = null
                if (lastGainNanos - gainPhase.startNanos >= gainDurationNanos &&
                    lastGainSpeed - gainPhase.startSpeed >= rules.getValue("minSpeedGain")
                ) {
                    settled = Settled(lastGainNanos, lastGainSpeed)
                }
            }
        } else if (a >= rules.getValue("minAcceleration")) {
            gain = Gain(t, sample.speedKmh)
            lastGainNanos = t
            lastGainSpeed = sample.speedKmh
        }

        settled?.let { phase ->
            if (t - phase.endNanos > transitionNanos) settled = null
        }
        val pending = settled
        if (pending != null && gain == null) {
            if (a <= rules.getValue("maxDeceleration")) {
                val begin = loss ?: Loss(t, sample.speedKmh).also { loss = it }
                lastLossNanos = t
                if (lastLossNanos - begin.startNanos >= lossDurationNanos &&
                    begin.startSpeed - sample.speedKmh >= rules.getValue("minSpeedLoss")
                ) {
                    emitted +=
                        DrivingEvent(
                            id = "E03-${pending.endNanos}",
                            type = EventType.E03,
                            startNanos = pending.endNanos,
                            endNanos = begin.startNanos,
                            peak = a,
                            peakSpeedKmh = pending.endSpeed,
                            minSpeedKmh = sample.speedKmh,
                            highIntensity = false,
                            mergedEpisodes = 1,
                        )
                    settled = null
                    loss = null
                }
            } else {
                loss = null
            }
        }
        return emitted
    }

    override fun finish(): List<DrivingEvent> {
        // A gain without a completed loss is not evidence. Nothing is emitted at end of stream.
        gain = null
        settled = null
        loss = null
        return emptyList()
    }

    override fun reset() {
        gain = null
        settled = null
        loss = null
    }
}

// E05: alternating speed legs, each at least minSpeedSwing, inside the window. Three cycles are six legs.
// A completed set is emitted once and its legs are consumed.
class SpeedOscillationDetector(
    private val rules: Map<String, Double>,
) : EventDetector {
    private val legsRequired = rules.getValue("minCycles").toInt() * 2
    private val windowNanos = nanosOf(rules.getValue("windowSeconds"))
    private val minSwing = rules.getValue("minSpeedSwing")

    private class Leg(
        val startNanos: Long,
        val endNanos: Long,
        val startSpeed: Double,
        val endSpeed: Double,
        val direction: Int,
    )

    private val legs = ArrayDeque<Leg>()
    private var direction = 0
    private var legStartNanos = 0L
    private var legStartSpeed = 0.0
    private var lastNanos = 0L
    private var lastSpeed = 0.0
    private var hasSample = false

    override fun accept(sample: MotionSample): List<DrivingEvent> {
        val speed = sample.speedKmh
        if (!hasSample) {
            hasSample = true
            legStartNanos = sample.atNanos
            legStartSpeed = speed
            lastNanos = sample.atNanos
            lastSpeed = speed
            return emptyList()
        }
        val delta = speed - lastSpeed
        val step =
            if (abs(delta) < 0.5) {
                0
            } else if (delta > 0) {
                1
            } else {
                -1
            }
        val emitted = mutableListOf<DrivingEvent>()
        if (step != 0 && direction != 0 && step != direction) {
            closeLeg()?.let { leg ->
                legs.addLast(leg)
                while (legs.isNotEmpty() && leg.endNanos - legs.first().startNanos > windowNanos) legs.removeFirst()
                if (legs.size >= legsRequired) {
                    val first = legs.first()
                    emitted +=
                        DrivingEvent(
                            id = "E05-${first.startNanos}",
                            type = EventType.E05,
                            startNanos = first.startNanos,
                            endNanos = leg.endNanos,
                            peak = legs.maxOf { abs(it.endSpeed - it.startSpeed) },
                            peakSpeedKmh = legs.maxOf { maxOf(it.startSpeed, it.endSpeed) },
                            minSpeedKmh = legs.minOf { minOf(it.startSpeed, it.endSpeed) },
                            highIntensity = false,
                            mergedEpisodes = legs.size,
                        )
                    legs.clear()
                }
            }
            legStartNanos = lastNanos
            legStartSpeed = lastSpeed
            direction = step
        } else if (step != 0 && direction == 0) {
            direction = step
        }
        lastNanos = sample.atNanos
        if (step != 0) lastSpeed = speed
        return emitted
    }

    private fun closeLeg(): Leg? {
        val swing = lastSpeed - legStartSpeed
        if (direction == 0 || abs(swing) < minSwing) return null
        return Leg(legStartNanos, lastNanos, legStartSpeed, lastSpeed, direction)
    }

    override fun finish(): List<DrivingEvent> {
        legs.clear()
        return emptyList()
    }

    override fun reset() {
        legs.clear()
        direction = 0
        hasSample = false
    }
}

// E10: a cluster of qualified events inside the trailing window. Emitted on entry, rearmed below the threshold.
// Its evidence is never scored.
class EventClusterDetector(
    private val rules: Map<String, Double>,
) : EventDetector {
    private val windowNanos = nanosOf(rules.getValue("windowSeconds"))
    private val minEvents = rules.getValue("minEvents").toInt()
    private val recent = ArrayDeque<Long>()
    private var inCluster = false

    // Cluster input is a stream of events from other detectors, not raw samples.
    fun accept(event: DrivingEvent): DrivingEvent? {
        require(event.type != EventType.E10) { "a cluster cannot cluster itself" }
        recent.addLast(event.endNanos)
        while (recent.isNotEmpty() && event.endNanos - recent.first() > windowNanos) recent.removeFirst()
        if (recent.size < minEvents) {
            inCluster = false
            return null
        }
        if (inCluster) return null
        inCluster = true
        return DrivingEvent(
            id = "E10-${event.endNanos}",
            type = EventType.E10,
            startNanos = event.endNanos,
            endNanos = event.endNanos,
            peak = recent.size.toDouble(),
            peakSpeedKmh = 0.0,
            minSpeedKmh = 0.0,
            highIntensity = false,
            mergedEpisodes = recent.size,
        )
    }

    override fun accept(sample: MotionSample): List<DrivingEvent> = emptyList()

    override fun finish(): List<DrivingEvent> = emptyList()

    override fun reset() {
        recent.clear()
        inCluster = false
    }
}
