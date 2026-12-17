package ro.drivingcoach

import ro.drivingcoach.core.analytics.MotionVector
import ro.drivingcoach.core.analytics.MountCalibration
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry

internal class MountInput(
    private val mount: MountCalibration,
) {
    val state get() = mount.state

    private val acceleration = Components(ACCEL_AXES)
    private val gyro = Components(GYRO_AXES)
    private val rotation = Components(ROTATION_AXES)

    fun accept(
        sample: Telemetry.Sample,
        qualifiedSpeed: Boolean,
    ) {
        val measured = sample.reading as? Reading.Measured
        val at = sample.at.nanos
        when {
            sample.origin == Origin.STANDARD_OBD && sample.signal == Signal.SPEED -> {
                if (qualifiedSpeed && measured != null) {
                    mount.speed(at, measured.value)
                } else {
                    mount.gap()
                }
            }
            sample.origin == Origin.PHONE && measured != null -> {
                when (sample.signal) {
                    in ACCEL_AXES ->
                        acceleration.accept(sample.signal, at, measured.value)?.let {
                            mount.acceleration(at, MotionVector(it[0], it[1], it[2]))
                        }
                    in GYRO_AXES ->
                        gyro.accept(sample.signal, at, measured.value)?.let {
                            mount.gyro(at, MotionVector(it[0], it[1], it[2]))
                        }
                    in ROTATION_AXES ->
                        rotation.accept(sample.signal, at, measured.value)?.let {
                            val (w, x, y, z) = it
                            MotionVector(2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y))
                                .normal()
                                ?.let { up -> mount.orientation(at, up) }
                        }
                    else -> Unit
                }
            }
        }
    }

    fun reset() = mount.gap()

    private class Components(
        private val axes: List<Signal>,
    ) {
        private var stamp = -1L
        private val accepted = mutableMapOf<Signal, Double>()

        fun accept(
            signal: Signal,
            tick: Long,
            value: Double,
        ): List<Double>? {
            if (tick != stamp) {
                accepted.clear()
                stamp = tick
            }
            accepted[signal] = value
            return if (accepted.size == axes.size) axes.map(accepted::getValue) else null
        }
    }

    private companion object {
        val ACCEL_AXES = listOf(Signal.PHONE_ACCEL_X, Signal.PHONE_ACCEL_Y, Signal.PHONE_ACCEL_Z)
        val GYRO_AXES = listOf(Signal.PHONE_GYRO_X, Signal.PHONE_GYRO_Y, Signal.PHONE_GYRO_Z)
        val ROTATION_AXES = listOf(Signal.PHONE_ROTATION_W, Signal.PHONE_ROTATION_X, Signal.PHONE_ROTATION_Y, Signal.PHONE_ROTATION_Z)
    }
}
