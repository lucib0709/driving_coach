package ro.drivingcoach.data.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.ReadPurpose
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead

class StandardRegistryTest {
    private class Vector(
        val pid: String,
        val signal: Signal,
        val unit: String,
        val hex: String,
        val expected: Double,
        val min: Double,
        val max: Double,
    )

    private val cases =
        listOf(
            Vector("0D", Signal.SPEED, "km/h", "64", 100.0, 0.0, 255.0),
            Vector("0C", Signal.RPM, "rpm", "2EE0", 3000.0, 0.0, 16383.75),
            Vector("04", Signal.LOAD, "%", "33", 20.0, 0.0, 100.0),
            Vector("05", Signal.COOLANT, "°C", "82", 90.0, -40.0, 215.0),
            Vector("11", Signal.THROTTLE, "%", "66", 40.0, 0.0, 100.0),
            Vector("49", Signal.PEDAL_D, "%", "33", 20.0, 0.0, 100.0),
            Vector("4A", Signal.PEDAL_E, "%", "99", 60.0, 0.0, 100.0),
            Vector("4B", Signal.PEDAL_F, "%", "CC", 80.0, 0.0, 100.0),
            Vector("10", Signal.MAF, "g/s", "04D2", 12.34, 0.0, 655.35),
            Vector("0B", Signal.MAP, "kPa", "65", 101.0, 0.0, 255.0),
            Vector("0F", Signal.INTAKE_TEMP, "°C", "1E", -10.0, -40.0, 215.0),
            Vector("2F", Signal.FUEL_LEVEL, "%", "99", 60.0, 0.0, 100.0),
            Vector("42", Signal.ECU_VOLTAGE, "V", "36B0", 14.0, 0.0, 65.535),
            Vector("5C", Signal.OIL_TEMP, "°C", "8C", 100.0, -40.0, 215.0),
            Vector("5E", Signal.FUEL_RATE, "L/h", "0123", 14.55, 0.0, 3276.75),
            Vector("06", Signal.SHORT_TRIM_B1, "%", "70", -12.5, -100.0, 99.21875),
            Vector("07", Signal.LONG_TRIM_B1, "%", "90", 12.5, -100.0, 99.21875),
        )

    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun everySampleHasItsOwnGoldenVectorBoundsUnitAndRejectionCases() {
        val samples = StandardRead.entries.filter { it.purpose == ReadPurpose.SAMPLE }
        assertEquals(samples.toSet(), cases.map { StandardRead.parse("01", it.pid) }.toSet())
        assertEquals(cases.size, samples.map { it.signal }.distinct().size)
        for (case in cases) {
            val read = checkNotNull(StandardRead.parse("01", case.pid))
            val prefix = "41" + case.pid

            fun decode(hex: String) = StandardSignals.decode(read, bytes(hex))
            assertEquals(case.signal, read.signal)
            assertEquals(case.unit, case.signal.unit)
            assertEquals(Reading.Measured(case.expected), decode(prefix + case.hex))
            assertEquals(Reading.Measured(case.min), decode(prefix + "0".repeat(case.hex.length)))
            assertEquals(Reading.Measured(case.max), decode(prefix + "F".repeat(case.hex.length)))
            val invalid = Reading.Missing(MissingReason.INVALID)
            assertEquals(invalid, decode(prefix + case.hex.dropLast(2)))
            assertEquals(invalid, decode(prefix + case.hex + "00"))
            assertEquals(invalid, decode("42" + case.pid + case.hex))
            assertEquals(invalid, decode("4100" + case.hex))
        }
    }

    @Test
    fun springExcludesCombustionSignalsEvenWhenAdvertised() {
        val ev =
            StandardRead.entries
                .filter { StandardSignals.applicable(it, true) }
                .map { it.signal }
                .toSet()
        assertEquals(setOf(Signal.SPEED, Signal.ECU_VOLTAGE, Signal.PEDAL_D, Signal.PEDAL_E, Signal.PEDAL_F), ev)
        assertTrue(StandardSignals.applicable(StandardRead.ENGINE_LOAD, electric = false))
        assertFalse(StandardSignals.applicable(StandardRead.STORED_DTC, electric = false))
    }
}
