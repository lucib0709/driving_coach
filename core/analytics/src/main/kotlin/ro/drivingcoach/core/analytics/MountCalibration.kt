package ro.drivingcoach.core.analytics

import ro.drivingcoach.core.domain.MountState
import ro.drivingcoach.core.domain.QualityLimits
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

data class MotionVector(
    val x: Double,
    val y: Double,
    val z: Double,
) {
    operator fun plus(other: MotionVector) = MotionVector(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: MotionVector) = MotionVector(x - other.x, y - other.y, z - other.z)

    operator fun times(scale: Double) = MotionVector(x * scale, y * scale, z * scale)

    fun dot(other: MotionVector) = x * other.x + y * other.y + z * other.z

    fun length() = sqrt(dot(this))

    fun normal(): MotionVector? = length().takeIf { it.isFinite() && it > 1e-6 }?.let { times(1 / it) }
}

// This estimator uses a parked gravity window, then several independent straight speed changes.
// Initial thresholds are conservative beta settings. Its output does not unlock phone-derived scoring.
class MountCalibration(
    quality: QualityLimits,
    private val parkedNanos: Long,
    private val stillTolerance: Double,
    private val mountTiltCosine: Double,
    private val directionCosine: Double,
    private val directionSamples: Int,
) {
    init {
        require(parkedNanos in 2_000_000_000L..10_000_000_000L)
        require(stillTolerance in 0.05..0.5 && mountTiltCosine in 0.9..0.999)
        require(directionCosine in 0.85..0.99 && directionSamples in 3..10)
    }

    private data class Timed(
        val at: Long,
        val value: MotionVector,
    )

    private val imuGap = (quality.imuMaxGapSeconds * 1e9).toLong()
    private val speedGap = (quality.speedMaxGapSeconds * 1e9).toLong()
    private val minImuHz = quality.imuMinHz
    private var parkedAt: Long? = null
    private var parkedCount = 0
    private var parkedMean: MotionVector? = null
    private var gravity: MotionVector? = null
    private var originUp: MotionVector? = null
    private var direction: MotionVector? = null
    private var directionCount = 0
    private var gyro: Timed? = null
    private var acceleration: Timed? = null
    private var orientation: Timed? = null
    private var lastSpeed: Pair<Long, Double>? = null

    var state = MountState.PARKED_WINDOW
        private set

    fun orientation(
        at: Long,
        up: MotionVector,
    ) {
        orientation = Timed(at, up)
        val initial = originUp ?: return
        if (initial.dot(up) < mountTiltCosine) invalidate()
    }

    fun gyro(
        at: Long,
        vector: MotionVector,
    ) {
        gyro = Timed(at, vector)
        if (state == MountState.ESTIMATED && vector.length() > HANDLING_RAD_PER_SECOND) invalidate()
    }

    fun acceleration(
        at: Long,
        vector: MotionVector,
    ) {
        val prior = acceleration
        acceleration = Timed(at, vector)
        if (prior != null && at - prior.at !in 1..imuGap) {
            if (state == MountState.ESTIMATED) invalidate()
            resetWindow()
        }
        if (state != MountState.PARKED_WINDOW) return
        val speed = lastSpeed?.takeIf { abs(at - it.first) <= speedGap }?.second
        val rotation = recent(orientation, at)
        val currentGyro = recent(gyro, at)
        val stable =
            speed == 0.0 &&
                rotation != null &&
                currentGyro != null &&
                currentGyro.length() <= PARKED_GYRO_LIMIT &&
                vector.length() in 8.5..11.2
        if (!stable) {
            resetWindow()
            return
        }
        val mean = parkedMean ?: vector
        if ((vector - mean).length() > stillTolerance) {
            resetWindow()
            return
        }
        val first = parkedAt ?: at
        parkedAt = first
        parkedCount++
        parkedMean = mean + (vector - mean) * (1.0 / parkedCount)
        val duration = at - first
        if (duration >= parkedNanos && (parkedCount - 1) * 1e9 / duration >= minImuHz) {
            gravity = parkedMean
            originUp = rotation
            state = MountState.STRAIGHT_MOVEMENT
        }
    }

    fun speed(
        at: Long,
        kmh: Double,
    ) {
        val before = lastSpeed
        lastSpeed = at to kmh
        if (state != MountState.STRAIGHT_MOVEMENT || before == null) return
        val elapsed = at - before.first
        if (elapsed !in 1..speedGap) {
            resetDirection()
            return
        }
        val delta = (kmh - before.second) / 3.6 * 1e9 / elapsed
        val down = gravity ?: return
        val up = down.normal() ?: return
        val raw = recent(acceleration, at)
        val turn = recent(gyro, at)
        if (raw == null || turn == null || abs(delta) !in 0.6..4.0 || kmh < 5 || turn.length() > STRAIGHT_GYRO_LIMIT) {
            resetDirection()
            return
        }
        val linear = raw - down
        val horizontal = linear - up * linear.dot(up)
        val expected = abs(delta)
        val aligned = horizontal.normal()
        if (aligned == null || horizontal.length() !in (expected / 2)..(expected * 2)) {
            resetDirection()
            return
        }
        val signed = aligned * sign(delta)
        val existing = direction
        if (existing != null && existing.dot(signed) < directionCosine) {
            resetDirection()
            return
        }
        directionCount++
        direction = (signed + (existing ?: signed) * (directionCount - 1).toDouble()).normal()
        if (directionCount >= directionSamples) state = MountState.ESTIMATED
    }

    fun gap() {
        lastSpeed = null
        gyro = null
        acceleration = null
        orientation = null
        resetWindow()
        resetDirection()
        if (state == MountState.ESTIMATED || state == MountState.STRAIGHT_MOVEMENT) invalidate()
    }

    private fun recent(
        value: Timed?,
        at: Long,
    ) = value?.takeIf { abs(at - it.at) <= imuGap }?.value

    private fun resetWindow() {
        parkedAt = null
        parkedCount = 0
        parkedMean = null
    }

    private fun resetDirection() {
        directionCount = 0
        direction = null
    }

    private fun invalidate() {
        state = MountState.INVALIDATED
    }

    private companion object {
        const val PARKED_GYRO_LIMIT = 0.05
        const val STRAIGHT_GYRO_LIMIT = 0.15
        const val HANDLING_RAD_PER_SECOND = 0.9
    }
}
