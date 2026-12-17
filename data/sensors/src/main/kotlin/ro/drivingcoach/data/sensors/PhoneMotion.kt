package ro.drivingcoach.data.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick

// Samples use the sensor hardware timestamp. The callback never blocks on a busy consumer.
class PhoneMotion(
    context: Context,
    private val periodMicros: Int,
    private val maxGapNanos: Long,
) {
    private val manager = context.getSystemService(SensorManager::class.java)

    fun sources(): Map<String, kotlinx.coroutines.flow.Flow<Observation>> =
        mapOf(
            "accelerometer" to
                stream(
                    "accelerometer",
                    Sensor.TYPE_ACCELEROMETER,
                    listOf(Signal.PHONE_ACCEL_X, Signal.PHONE_ACCEL_Y, Signal.PHONE_ACCEL_Z),
                ),
            "gyroscope" to
                stream(
                    "gyroscope",
                    Sensor.TYPE_GYROSCOPE,
                    listOf(Signal.PHONE_GYRO_X, Signal.PHONE_GYRO_Y, Signal.PHONE_GYRO_Z),
                ),
            "rotation" to
                stream(
                    "rotation",
                    Sensor.TYPE_ROTATION_VECTOR,
                    listOf(Signal.PHONE_ROTATION_W, Signal.PHONE_ROTATION_X, Signal.PHONE_ROTATION_Y, Signal.PHONE_ROTATION_Z),
                ),
        )

    private data class Frame(
        val timestamp: Long,
        val accuracy: Int,
        val values: FloatArray,
        val dropped: Long,
    )

    private fun stream(
        name: String,
        type: Int,
        axes: List<Signal>,
    ): kotlinx.coroutines.flow.Flow<Observation> {
        val frames =
            callbackFlow {
                val sensor = manager.getDefaultSensor(type)
                if (sensor == null) {
                    close()
                    return@callbackFlow
                }
                val worker = HandlerThread("coach-$name").apply { start() }
                val listener =
                    object : SensorEventListener {
                        private var dropped = 0L

                        override fun onSensorChanged(event: SensorEvent) {
                            if (event.values.size < 3 ||
                                event.timestamp <= 0 ||
                                event.timestamp > SystemClock.elapsedRealtimeNanos()
                            ) {
                                return
                            }
                            val values =
                                if (type == Sensor.TYPE_ROTATION_VECTOR) {
                                    FloatArray(4).also { SensorManager.getQuaternionFromVector(it, event.values) }
                                } else {
                                    event.values.copyOf(3)
                                }
                            val published = trySend(Frame(event.timestamp, event.accuracy, values, dropped))
                            if (published.isSuccess) dropped = 0 else dropped += values.size
                        }

                        override fun onAccuracyChanged(
                            sensor: Sensor?,
                            accuracy: Int,
                        ) = Unit
                    }
                try {
                    if (!manager.registerListener(listener, sensor, periodMicros, Handler(worker.looper))) close()
                    awaitClose()
                } finally {
                    manager.unregisterListener(listener)
                    worker.quitSafely()
                }
            }
        val observations =
            kotlinx.coroutines.flow.flow {
                var previous: Long? = null
                frames.collect { frame ->
                    val prior = previous
                    if (prior != null && frame.timestamp <= prior) return@collect
                    val at = Tick(frame.timestamp)
                    if (frame.dropped > 0) {
                        emit(Observation(name, Telemetry.Gap(Tick(prior ?: frame.timestamp), GapReason.QUEUE_FULL, frame.dropped)))
                    } else if (prior != null && frame.timestamp - prior > maxGapNanos) {
                        emit(Observation(name, Telemetry.Gap(Tick(prior), GapReason.SENSOR_GAP, 0)))
                    }
                    previous = frame.timestamp
                    axes.zip(frame.values.toList()).forEach { (axis, value) ->
                        val reading =
                            if (value.isFinite() && frame.accuracy != SensorManager.SENSOR_STATUS_UNRELIABLE) {
                                Reading.Measured(value.toDouble())
                            } else {
                                Reading.Missing(MissingReason.INVALID)
                            }
                        emit(Observation(name, Telemetry.Sample(at, axis, Origin.PHONE, reading), quality = "accuracy-${frame.accuracy}"))
                    }
                }
            }
        return observations
    }
}
