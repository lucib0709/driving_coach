package ro.drivingcoach.data.obd

import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead

// Decoders for the standard Mode 01 signals only. Formulas and ranges follow SAE J1979 as published in the signed profile notes.
object StandardSignals {
    fun signalOf(read: StandardRead): Signal? =
        when (read) {
            StandardRead.VEHICLE_SPEED -> Signal.SPEED
            StandardRead.ENGINE_RPM -> Signal.RPM
            StandardRead.ENGINE_LOAD -> Signal.LOAD
            StandardRead.COOLANT_TEMPERATURE -> Signal.COOLANT
            else -> null
        }

    // Payload is the reply with the service byte and PID echo still attached: 41 pid data...
    fun decode(
        read: StandardRead,
        payload: ByteArray,
    ): Reading {
        val pid = read.pid ?: return Reading.Missing(MissingReason.UNSUPPORTED)
        if (payload.size < 3 || payload[0] != 0x41.toByte() || (payload[1].toInt() and 0xFF) != pid) {
            return Reading.Missing(MissingReason.INVALID)
        }
        val a = payload[2].toInt() and 0xFF
        val b = (payload.getOrNull(3)?.toInt() ?: 0) and 0xFF
        val value: Double =
            when (read) {
                StandardRead.ENGINE_LOAD -> if (payload.size == 3) a * 100.0 / 255.0 else return Reading.Missing(MissingReason.INVALID)
                StandardRead.COOLANT_TEMPERATURE -> if (payload.size == 3) a - 40.0 else return Reading.Missing(MissingReason.INVALID)
                StandardRead.ENGINE_RPM -> if (payload.size == 4) ((a * 256) + b) / 4.0 else return Reading.Missing(MissingReason.INVALID)
                StandardRead.VEHICLE_SPEED -> if (payload.size == 3) a.toDouble() else return Reading.Missing(MissingReason.INVALID)
                else -> return Reading.Missing(MissingReason.UNSUPPORTED)
            }
        val inRange =
            when (read) {
                StandardRead.ENGINE_LOAD -> value in 0.0..100.0
                StandardRead.COOLANT_TEMPERATURE -> value in -40.0..215.0
                StandardRead.ENGINE_RPM -> value in 0.0..16_383.75
                StandardRead.VEHICLE_SPEED -> value in 0.0..255.0
                else -> false
            }
        return if (inRange) Reading.Measured(value) else Reading.Missing(MissingReason.INVALID)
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
