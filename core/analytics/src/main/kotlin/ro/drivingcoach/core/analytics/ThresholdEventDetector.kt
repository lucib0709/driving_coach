package ro.drivingcoach.core.analytics

import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventDetector
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.MotionSample
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

// Deterministic threshold lifecycle for E01, E02 and E04 (D09). Every threshold comes from the signed analytics bundle.
// States: an open episode, one pending qualified event waiting for the merge window, and a rearm deadline after release.
class ThresholdEventDetector(
    private val type: EventType,
    private val rules: Map<String, Double>,
    mergeSeconds: Double,
    rearmSeconds: Double,
    maxGapSeconds: Double,
) : EventDetector {
    private val mergeNanos = seconds(mergeSeconds)
    private val rearmNanos = seconds(rearmSeconds)
    private val maxGapNanos = seconds(maxGapSeconds)
    private val minDurationNanos = seconds(rules.getValue("minDuration"))

    init {
        require(type == EventType.E01 || type == EventType.E02 || type == EventType.E04) { "unsupported detector $type" }
        require(mergeNanos < rearmNanos && maxGapNanos > 0) { "merge must be shorter than rearm and gap must be positive" }
    }

    private class Episode(
        val startNanos: Long,
        var lastValidNanos: Long,
        var peak: Double,
        var peakSpeed: Double,
        var minSpeed: Double,
        var merged: Int,
    )

    private var open: Episode? = null
    private var pending: Episode? = null
    private var rearmAt: Long = Long.MIN_VALUE
    private var lastSample: Long? = null

    override fun accept(sample: MotionSample): List<DrivingEvent> {
        val out = mutableListOf<DrivingEvent>()
        val previous = lastSample
        if (previous != null && sample.atNanos - previous > maxGapNanos) {
            // A validity break closes the open episode at its last valid sample and forbids merging across it.
            out += closeOpen()
            out += flushPending()
            rearmAt = Long.MIN_VALUE
        }
        lastSample = sample.atNanos

        val current = open
        if (current != null) {
            if (continuing(sample)) {
                current.lastValidNanos = sample.atNanos
                absorb(current, sample)
            } else {
                out += closeOpen()
            }
            return out
        }

        pending?.let { waiting ->
            if (sample.atNanos > waiting.lastValidNanos + mergeNanos) out += flushPending()
        }
        if (!onset(sample)) return out
        val waiting = pending
        when {
            waiting != null && sample.atNanos <= waiting.lastValidNanos + mergeNanos -> {
                // Same-type recurrence inside the merge gap extends the earlier evidence instead of creating a second event.
                pending = null
                waiting.merged++
                waiting.lastValidNanos = sample.atNanos
                absorb(waiting, sample)
                open = waiting
            }
            sample.atNanos >= rearmAt -> {
                open =
                    Episode(
                        startNanos = sample.atNanos,
                        lastValidNanos = sample.atNanos,
                        peak = valueOf(sample),
                        peakSpeed = sample.speedKmh,
                        minSpeed = sample.speedKmh,
                        merged = 1,
                    )
            }
            // Onset before recovery completed is ignored. Continuous recovery is required before rearming.
        }
        return out
    }

    override fun finish(): List<DrivingEvent> {
        val out = mutableListOf<DrivingEvent>()
        out += closeOpen()
        out += flushPending()
        return out
    }

    override fun reset() {
        open = null
        pending = null
        rearmAt = Long.MIN_VALUE
        lastSample = null
    }

    private fun closeOpen(): List<DrivingEvent> {
        val episode = open ?: return emptyList()
        open = null
        rearmAt = episode.lastValidNanos + rearmNanos
        if (!qualifies(episode)) return emptyList()
        val earlier = pending
        pending = episode
        return if (earlier != null) listOf(toEvent(earlier)) else emptyList()
    }

    private fun flushPending(): List<DrivingEvent> {
        val waiting = pending ?: return emptyList()
        pending = null
        return listOf(toEvent(waiting))
    }

    private fun onset(sample: MotionSample): Boolean =
        when (type) {
            EventType.E01 ->
                sample.speedKmh >= rules.getValue("minOnsetSpeed") &&
                    sample.longitudinalAcceleration <= rules.getValue("maxAcceleration")
            EventType.E02 -> sample.longitudinalAcceleration >= rules.getValue("minAcceleration")
            EventType.E04 -> {
                val lateral = sample.lateralAcceleration
                lateral != null &&
                    sample.curvatureConfirmed &&
                    sample.speedKmh >= rules.getValue("minSpeed") &&
                    abs(lateral) >= rules.getValue("minAbsLateralAcceleration")
            }
            else -> false
        }

    // Release thresholds are looser than onset thresholds, which gives hysteresis.
    private fun continuing(sample: MotionSample): Boolean =
        when (type) {
            EventType.E01 -> sample.longitudinalAcceleration <= rules.getValue("releaseAcceleration")
            EventType.E02 -> sample.longitudinalAcceleration >= rules.getValue("releaseAcceleration")
            EventType.E04 -> {
                val lateral = sample.lateralAcceleration
                lateral != null && sample.curvatureConfirmed && abs(lateral) >= rules.getValue("releaseAbsLateralAcceleration")
            }
            else -> false
        }

    private fun valueOf(sample: MotionSample): Double =
        when (type) {
            EventType.E04 -> abs(sample.lateralAcceleration ?: 0.0)
            else -> sample.longitudinalAcceleration
        }

    private fun absorb(
        episode: Episode,
        sample: MotionSample,
    ) {
        val value = valueOf(sample)
        episode.peak =
            when (type) {
                EventType.E02, EventType.E04 -> max(episode.peak, value)
                else -> min(episode.peak, value)
            }
        episode.peakSpeed = max(episode.peakSpeed, sample.speedKmh)
        episode.minSpeed = min(episode.minSpeed, sample.speedKmh)
    }

    private fun qualifies(episode: Episode): Boolean {
        if (episode.lastValidNanos - episode.startNanos < minDurationNanos) return false
        return type != EventType.E02 || episode.peakSpeed >= rules.getValue("minPeakSpeed")
    }

    private fun toEvent(episode: Episode): DrivingEvent =
        DrivingEvent(
            id = "${type.name}-${episode.startNanos}",
            type = type,
            startNanos = episode.startNanos,
            endNanos = episode.lastValidNanos,
            peak = episode.peak,
            peakSpeedKmh = episode.peakSpeed,
            minSpeedKmh = episode.minSpeed,
            highIntensity = type == EventType.E01 && episode.peak <= rules.getValue("highIntensityMaxAcceleration"),
            mergedEpisodes = episode.merged,
        )

    private companion object {
        fun seconds(value: Double): Long {
            require(value.isFinite() && value >= 0) { "invalid duration $value" }
            return (value * 1_000_000_000.0).roundToLong()
        }
    }
}
