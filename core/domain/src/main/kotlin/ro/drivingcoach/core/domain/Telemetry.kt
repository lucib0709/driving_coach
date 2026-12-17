package ro.drivingcoach.core.domain

import java.time.Instant

@JvmInline
value class Tick(
    val nanos: Long,
) : Comparable<Tick> {
    init {
        require(nanos >= 0)
    }

    override fun compareTo(other: Tick): Int = nanos.compareTo(other.nanos)
}

interface SessionClock {
    fun elapsed(): Tick

    fun utc(): Instant
}

fun interface IdSource {
    fun next(): String
}

enum class Signal(
    val unit: String,
) {
    SPEED("km/h"),
    RPM("rpm"),
    LOAD("%"),
    COOLANT("°C"),
    PEDAL_D("%"),
    PEDAL_E("%"),
    PEDAL_F("%"),
    THROTTLE("%"),
    MAF("g/s"),
    MAP("kPa"),
    FUEL_RATE("L/h"),
    INTAKE_TEMP("°C"),
    ECU_VOLTAGE("V"),
    OIL_TEMP("°C"),
    SHORT_TRIM_B1("%"),
    LONG_TRIM_B1("%"),
    FUEL_LEVEL("%"),
    GNSS_LATITUDE("°"),
    GNSS_LONGITUDE("°"),
    GNSS_SPEED("m/s"),
    GNSS_BEARING("°"),
    GNSS_ACCURACY("m"),
    PHONE_ACCEL_X("m/s²"),
    PHONE_ACCEL_Y("m/s²"),
    PHONE_ACCEL_Z("m/s²"),
    PHONE_GYRO_X("rad/s"),
    PHONE_GYRO_Y("rad/s"),
    PHONE_GYRO_Z("rad/s"),
    PHONE_ROTATION_X("1"),
    PHONE_ROTATION_Y("1"),
    PHONE_ROTATION_Z("1"),
    PHONE_ROTATION_W("1"),
    LONGITUDINAL_ACCELERATION("m/s²"),
}

enum class Origin { STANDARD_OBD, PHONE, SYNTHETIC }

enum class MissingReason { UNSUPPORTED, TIMEOUT, INVALID, STALE, UNKNOWN, TEMPORARY, AMBIGUOUS, NOT_APPLICABLE }

sealed interface Reading {
    data class Measured(
        val value: Double,
    ) : Reading {
        init {
            require(value.isFinite())
        }
    }

    data class Missing(
        val reason: MissingReason,
    ) : Reading
}

sealed interface Telemetry {
    val at: Tick

    data class Sample(
        override val at: Tick,
        val signal: Signal,
        val origin: Origin,
        val reading: Reading,
    ) : Telemetry

    data class Gap(
        override val at: Tick,
        val reason: GapReason,
        val dropped: Long,
    ) : Telemetry {
        init {
            require(dropped > 0 || (reason in setOf(GapReason.DISCONNECTED, GapReason.SENSOR_GAP) && dropped == 0L))
        }
    }
}

enum class GapReason { QUEUE_FULL, OUT_OF_ORDER, DISCONNECTED, SENSOR_GAP }
