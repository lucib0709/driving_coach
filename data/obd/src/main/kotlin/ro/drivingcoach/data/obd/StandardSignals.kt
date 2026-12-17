package ro.drivingcoach.data.obd

import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead

// Legacy Mode 01 only. Conversion evidence and scope are recorded in D16.
object StandardSignals {
    const val VERSION = "mode01-v2"

    fun signalOf(read: StandardRead): Signal? = read.signal

    fun applicable(
        read: StandardRead,
        electric: Boolean,
    ): Boolean =
        read.signal != null &&
            (!electric || read.signal in setOf(Signal.SPEED, Signal.ECU_VOLTAGE, Signal.PEDAL_D, Signal.PEDAL_E, Signal.PEDAL_F))

    fun decode(
        read: StandardRead,
        payload: ByteArray,
    ): Reading {
        val signal = read.signal ?: return Reading.Missing(MissingReason.UNSUPPORTED)
        val invalid = Reading.Missing(MissingReason.INVALID)
        val width =
            when (signal) {
                Signal.RPM, Signal.MAF, Signal.ECU_VOLTAGE, Signal.FUEL_RATE -> 2
                else -> 1
            }
        if (payload.size != width + 2 || payload[0] != 0x41.toByte() || payload[1].toInt() != read.pid) return invalid
        val a = payload[2].toInt() and 255
        val raw = if (width == 2) a * 256 + (payload[3].toInt() and 255) else a

        fun bounded(
            value: Double,
            low: Double,
            high: Double,
        ) = if (value in low..high) Reading.Measured(value) else invalid
        return when (signal) {
            Signal.SPEED, Signal.MAP -> bounded(raw.toDouble(), 0.0, 255.0)
            Signal.LOAD, Signal.THROTTLE, Signal.FUEL_LEVEL, Signal.PEDAL_D, Signal.PEDAL_E, Signal.PEDAL_F ->
                bounded(raw * 100.0 / 255, 0.0, 100.0)
            Signal.COOLANT, Signal.OIL_TEMP, Signal.INTAKE_TEMP -> bounded(raw - 40.0, -40.0, 215.0)
            Signal.SHORT_TRIM_B1, Signal.LONG_TRIM_B1 -> bounded((raw - 128) * 100.0 / 128, -100.0, 99.21875)
            Signal.RPM -> bounded(raw / 4.0, 0.0, 16383.75)
            Signal.MAF -> bounded(raw / 100.0, 0.0, 655.35)
            Signal.ECU_VOLTAGE -> bounded(raw / 1000.0, 0.0, 65.535)
            Signal.FUEL_RATE -> bounded(raw / 20.0, 0.0, 3276.75)
            Signal.LONGITUDINAL_ACCELERATION -> invalid
        }
    }
}

// Supported-PID bitmaps. A block reports 32 PIDs, MSB first. The final bit advertises the next block.
// Only continuations that the previous block advertised may be read.
object SupportBitmap {
    // Returns the PIDs supported in this block and whether the next block is advertised.
    data class Block(
        val supported: Set<Int>,
        val continuesAt: Int?,
    )

    fun parse(
        base: Int,
        payload: ByteArray,
    ): Block {
        require(base == 0x00 || base == 0x20 || base == 0x40) { "unknown bitmap base" }
        // Four data bytes after 41 and the PID echo.
        require(payload.size == 6) { "bitmap must be exactly four data bytes" }
        require(payload[0] == 0x41.toByte() && (payload[1].toInt() and 0xFF) == base) { "bitmap header mismatch" }
        var bits = 0L
        for (i in 2..5) bits = (bits shl 8) or (payload[i].toLong() and 0xFF)
        val supported = mutableSetOf<Int>()
        for (offset in 1..32) {
            if (bits and (1L shl (32 - offset)) != 0L) supported += base + offset
        }
        val advertisesNext = bits and 1L != 0L
        return Block(supported, if (advertisesNext) base + 32 else null)
    }
}
