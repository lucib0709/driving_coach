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
    LONGITUDINAL_ACCELERATION("m/s²"),
}

enum class Origin { STANDARD_OBD, PHONE, SYNTHETIC }

enum class MissingReason { UNSUPPORTED, TIMEOUT, INVALID, STALE, UNKNOWN }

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
            require(dropped > 0 || (reason == GapReason.DISCONNECTED && dropped == 0L))
        }
    }
}

enum class GapReason { QUEUE_FULL, OUT_OF_ORDER, DISCONNECTED }
