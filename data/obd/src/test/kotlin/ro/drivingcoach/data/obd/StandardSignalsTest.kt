package ro.drivingcoach.data.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.StandardRead

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

class StandardSignalsTest {
    @Test
    fun goldenBytesDecodeToPublishedFormulas() {
        assertEquals(Reading.Measured(3000.0), StandardSignals.decode(StandardRead.ENGINE_RPM, bytes(0x41, 0x0C, 0x2E, 0xE0)))
        assertEquals(Reading.Measured(100.0), StandardSignals.decode(StandardRead.VEHICLE_SPEED, bytes(0x41, 0x0D, 0x64)))
        assertEquals(Reading.Measured(0.0), StandardSignals.decode(StandardRead.COOLANT_TEMPERATURE, bytes(0x41, 0x05, 0x28)))
        assertEquals(Reading.Measured(255.0 * 100 / 255), StandardSignals.decode(StandardRead.ENGINE_LOAD, bytes(0x41, 0x04, 0xFF)))
    }

    @Test
    fun boundsAndLengthsAreEnforced() {
        // Speed is one byte. Any extra byte means the reply is not this PID.
        assertEquals(
            Reading.Missing(MissingReason.INVALID),
            StandardSignals.decode(StandardRead.VEHICLE_SPEED, bytes(0x41, 0x0D, 0x64, 0x00)),
        )
        // RPM needs exactly two data bytes.
        assertEquals(Reading.Missing(MissingReason.INVALID), StandardSignals.decode(StandardRead.ENGINE_RPM, bytes(0x41, 0x0C, 0x2E)))
        // Wrong PID echo is never decoded.
        assertEquals(Reading.Missing(MissingReason.INVALID), StandardSignals.decode(StandardRead.ENGINE_RPM, bytes(0x41, 0x0D, 0x2E, 0xE0)))
        // Truncated replies are invalid rather than zero.
        assertEquals(Reading.Missing(MissingReason.INVALID), StandardSignals.decode(StandardRead.COOLANT_TEMPERATURE, bytes(0x41)))
    }

    @Test
    fun supportedBitmapFollowsOnlyAdvertisedContinuations() {
        // 0x80180001: PIDs 0x01, 0x0C and 0x0D set, and the final bit advertises PID 0x20.
        val first = SupportBitmap.parse(0x00, bytes(0x41, 0x00, 0x80, 0x18, 0x00, 0x01))
        assertTrue(0x01 in first.supported)
        assertTrue(0x0C in first.supported)
        assertTrue(0x0D in first.supported)
        assertTrue(0x0E !in first.supported)
        assertEquals(0x20, first.continuesAt)
    }

    @Test
    fun noContinuationWhenTheLastBitIsClear() {
        val block = SupportBitmap.parse(0x00, bytes(0x41, 0x00, 0x80, 0x00, 0x08, 0x00))
        assertNull(block.continuesAt)
    }

    @Test
    fun truncatedOrMismatchedBitmapIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { SupportBitmap.parse(0x00, bytes(0x41, 0x00, 0x80, 0x00, 0x08)) }
        assertThrows(IllegalArgumentException::class.java) { SupportBitmap.parse(0x00, bytes(0x41, 0x20, 0x80, 0x00, 0x08, 0x01)) }
        assertThrows(IllegalArgumentException::class.java) { SupportBitmap.parse(0x60, bytes(0x41, 0x60, 0x00, 0x00, 0x00, 0x00)) }
    }
}
