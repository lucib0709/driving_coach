package ro.drivingcoach.data.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.StandardRead

class PollSchedulerTest {
    private val plan =
        listOf(
            PollEntry(StandardRead.VEHICLE_SPEED, 500, priority = 1),
            PollEntry(StandardRead.ENGINE_RPM, 1000, priority = 2),
            PollEntry(StandardRead.COOLANT_TEMPERATURE, 5000, priority = 3),
        )

    @Test
    fun onlyOneRequestIsInFlightAndPriorityWins() {
        val scheduler = PollScheduler(plan)
        assertEquals(StandardRead.VEHICLE_SPEED, scheduler.next(0))
        assertNull(scheduler.next(0))
        scheduler.complete(StandardRead.VEHICLE_SPEED, PollOutcome.Sample, 0)
        assertEquals(StandardRead.ENGINE_RPM, scheduler.next(0))
    }

    @Test
    fun unsupportedSignalsLeaveRotationWithoutPenaltyAndTimeoutsAreDistinct() {
        val scheduler = PollScheduler(plan)
        assertEquals(StandardRead.VEHICLE_SPEED, scheduler.next(0))
        scheduler.complete(StandardRead.VEHICLE_SPEED, PollOutcome.Unsupported, 0)
        assertEquals(SignalState.Unsupported, scheduler.stateOf(StandardRead.VEHICLE_SPEED))
        assertTrue(
            StandardRead.VEHICLE_SPEED !in
                generateSequence(0L) { it + 500 }
                    .take(20)
                    .mapNotNull { t ->
                        scheduler.next(t)?.also { scheduler.complete(it, PollOutcome.Sample, t) }
                    }.toList(),
        )
        // A second signal that keeps timing out becomes unavailable with a timeout reason, not unsupported.
        repeat(3) { attempt ->
            val now = 10_000L + attempt * 10_000L
            assertEquals(StandardRead.ENGINE_RPM, scheduler.next(now))
            scheduler.complete(StandardRead.ENGINE_RPM, PollOutcome.Timeout, now)
        }
        assertEquals(SignalState.Unavailable(MissingReason.TIMEOUT), scheduler.stateOf(StandardRead.ENGINE_RPM))
    }

    @Test
    fun busAnomalyHaltsEverythingAndRejectsNothingSilently() {
        val scheduler = PollScheduler(plan)
        scheduler.next(0)
        scheduler.complete(StandardRead.VEHICLE_SPEED, PollOutcome.BusAnomaly, 0)
        assertTrue(scheduler.isHalted)
        assertNull(scheduler.next(100_000))
    }

    @Test(expected = IllegalStateException::class)
    fun completingAnUnstartedRequestIsRejected() {
        PollScheduler(plan).complete(StandardRead.ENGINE_RPM, PollOutcome.Sample, 0)
    }

    @Test
    fun invalidIntervalsAndDuplicatesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { PollEntry(StandardRead.VEHICLE_SPEED, 100, 1) }
        assertThrows(IllegalArgumentException::class.java) { PollScheduler(listOf(plan[0], plan[0])) }
    }
}
