package ro.drivingcoach.core.analytics

import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.MotionSample
import ro.drivingcoach.core.domain.RuleSet
import kotlin.math.abs

// Experimental speed-derived motion. Mounted-phone calibration is a separate source of evidence.
class StandardSpeedAnalysis(
    rules: RuleSet,
) {
    private data class Point(
        val nanos: Long,
        val speedKmh: Double,
    )

    private val lastSecond = ArrayDeque<Point>()
    private val maxGap = (rules.quality.speedMaxGapSeconds * 1e9).toLong()
    private val minHz = rules.quality.speedMinHz
    private val thresholds =
        listOf(EventType.E01, EventType.E02).map { type ->
            ThresholdEventDetector(
                type,
                rules.events.getValue(type),
                rules.mergeSeconds,
                rules.rearmSeconds,
                rules.quality.speedMaxGapSeconds,
            )
        }
    private val sequence = AnticipationGainLossDetector(rules.events.getValue(EventType.E03))
    private val oscillation = SpeedOscillationDetector(rules.events.getValue(EventType.E05))
    private val cluster = EventClusterDetector(rules.events.getValue(EventType.E10))
    private var lastClusterInput = -1L
    var acceptedMotion: Boolean = false
        private set

    fun accept(
        nanos: Long,
        speedKmh: Double,
    ): List<DrivingEvent> {
        acceptedMotion = false
        val prior = lastSecond.lastOrNull()
        if (prior != null && nanos - prior.nanos !in 1..maxGap) reset()
        lastSecond.addLast(Point(nanos, speedKmh))
        while (lastSecond.first().nanos < nanos - WINDOW_NANOS) lastSecond.removeFirst()
        if (lastSecond.size < 3) return emptyList()
        val origin = lastSecond.first().nanos
        val span = (nanos - origin) / 1e9
        if ((lastSecond.size - 1) / span < minHz) {
            clearEpisodes()
            return emptyList()
        }
        val meanT = lastSecond.map { (it.nanos - origin) / 1e9 }.average()
        val meanV = lastSecond.map { it.speedKmh / 3.6 }.average()
        val slope =
            lastSecond.sumOf { ((it.nanos - origin) / 1e9 - meanT) * (it.speedKmh / 3.6 - meanV) } /
                lastSecond.sumOf {
                    val dt = (it.nanos - origin) / 1e9 - meanT
                    dt * dt
                }
        if (!slope.isFinite() ||
            lastSecond.any {
                abs(it.speedKmh / 3.6 - meanV - slope * ((it.nanos - origin) / 1e9 - meanT)) > RESIDUAL_LIMIT
            }
        ) {
            clearEpisodes()
            return emptyList()
        }
        acceptedMotion = true
        val sample = MotionSample(nanos, speedKmh, slope, null, false)
        val events = thresholds.flatMap { it.accept(sample) } + sequence.accept(sample) + oscillation.accept(sample)
        return withClusters(events)
    }

    fun finish(): List<DrivingEvent> = withClusters(thresholds.flatMap { it.finish() } + sequence.finish() + oscillation.finish())

    private fun withClusters(events: List<DrivingEvent>): List<DrivingEvent> =
        events +
            events.filter { it.type == EventType.E01 }.sortedBy { it.endNanos }.mapNotNull { event ->
                if (event.endNanos < lastClusterInput) return@mapNotNull null
                lastClusterInput = event.endNanos
                cluster.accept(event)
            }

    fun reset() {
        lastSecond.clear()
        clearEpisodes()
    }

    private fun clearEpisodes() {
        thresholds.forEach { it.reset() }
        sequence.reset()
        oscillation.reset()
        cluster.reset()
        lastClusterInput = -1L
    }

    private companion object {
        const val WINDOW_NANOS = 1_000_000_000L
        const val RESIDUAL_LIMIT = 0.6
    }
}
