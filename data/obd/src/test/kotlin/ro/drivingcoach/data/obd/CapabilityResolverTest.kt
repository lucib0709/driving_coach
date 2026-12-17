package ro.drivingcoach.data.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick

class CapabilityResolverTest {
    private val entries = listOf(PollEntry(StandardRead.VEHICLE_SPEED, 500, 1), PollEntry(StandardRead.ENGINE_RPM, 1000, 3))
    private val policy = LinkPolicy(800, 700, 500, 100, entries, 3, 8, 2, 2.0, 1000000000L)
    private val bitmap =
        BitmapDiscovery().apply {
            block(0, ElmOutcome.Positive(mapOf("7E8" to byteArrayOf(0x41, 0, 0, 0x18, 0, 0))))
        }
    private val resolver = CapabilityResolver(policy, bitmap, false, Origin.STANDARD_OBD, null)
    private val required = setOf(Signal.SPEED)

    private fun tick(ms: Long) = Tick(ms * 1000000)

    private fun sample(
        ms: Long,
        signal: Signal = Signal.SPEED,
        latency: Long = 10,
        value: Reading = Reading.Measured(0.0),
    ): ro.drivingcoach.core.domain.SetupFrame {
        val observation = Observation("obd", Telemetry.Sample(tick(ms), signal, Origin.STANDARD_OBD, value), tick(ms - latency), "ecu-7E8")
        return resolver.frame("A6", IdentityEvidence.MANUAL, tick(ms), observation)
    }

    @Test
    fun onlyMeasuredFreshAndFastEnoughSignalsQualify() {
        val first = sample(10).snapshot
        assertFalse(first.permits(required, tick(10)))
        val second = sample(510).snapshot
        assertEquals(2.0, second.throughputHz)
        assertEquals(10000000L, second.evidence.getValue(Signal.SPEED).latencyNanos)
        assertTrue(second.permits(required, tick(1510)))
        assertFalse(second.permits(required, tick(1511)))
        assertFalse(second.permits(required + Signal.RPM, tick(510)))
        assertEquals(second.revision, sample(1010).snapshot.revision)
        val stale = sample(2011, Signal.RPM)
        assertEquals(Reading.Missing(MissingReason.STALE), stale.readings[Signal.SPEED])
        assertNull(sample(2021).ratesHz[Signal.SPEED])
        val slow = sample(2821)
        assertEquals(1.25, slow.ratesHz[Signal.SPEED])
        assertFalse(slow.snapshot.permits(required, tick(2821)))
        val late = sample(4000, latency = 1100)
        assertEquals(Reading.Missing(MissingReason.STALE), late.readings[Signal.SPEED])
        assertNull(sample(4010).ratesHz[Signal.SPEED])
        sample(4200, value = Reading.Missing(MissingReason.INVALID))
        assertNull(sample(4500).ratesHz[Signal.SPEED])
    }

    @Test
    fun slowLinkReservesSpeedDeadlineAndNeverCatchesUpInBursts() {
        val scheduler = PollScheduler(entries)
        val speed = StandardRead.VEHICLE_SPEED
        assertEquals(speed, scheduler.next(0))
        scheduler.complete(speed, PollOutcome.Sample, 200)
        assertNull(scheduler.next(350))
        assertEquals(150L, scheduler.waitMillis(350, 200))
        assertEquals(speed, scheduler.next(500))
        scheduler.complete(speed, PollOutcome.Sample, 1300)
        assertEquals(StandardRead.ENGINE_RPM, scheduler.next(1300))
        scheduler.complete(StandardRead.ENGINE_RPM, PollOutcome.Sample, 1400)
        assertNull(scheduler.next(1400))
        assertEquals(speed, scheduler.next(1800))
    }
}
