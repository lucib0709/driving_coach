package ro.drivingcoach.core.domain

// One validated, time-aligned motion observation. Speed is km/h. Accelerations are m/s² with sign preserved.
// curvatureConfirmed is supplied by fusion (006). It is never inferred from lateral acceleration alone.
data class MotionSample(
    val atNanos: Long,
    val speedKmh: Double,
    val longitudinalAcceleration: Double,
    val lateralAcceleration: Double?,
    val curvatureConfirmed: Boolean,
) {
    init {
        require(atNanos >= 0)
        require(speedKmh.isFinite() && speedKmh >= 0)
        require(longitudinalAcceleration.isFinite())
        require(lateralAcceleration == null || lateralAcceleration.isFinite())
    }
}

// Evidence for one qualified event. Times are continuous nanoseconds. Display rounding is applied only in the UI.
data class DrivingEvent(
    val id: String,
    val type: EventType,
    val startNanos: Long,
    val endNanos: Long,
    val peak: Double,
    val peakSpeedKmh: Double,
    val minSpeedKmh: Double,
    val highIntensity: Boolean,
    val mergedEpisodes: Int,
) {
    init {
        require(endNanos >= startNanos)
    }
}

interface EventDetector {
    fun accept(sample: MotionSample): List<DrivingEvent>

    // Ends the stream. Qualified evidence is flushed without extending its time bounds.
    fun finish(): List<DrivingEvent>

    // Clears episode state after a validity break. Evidence already emitted is kept.
    fun reset()
}
