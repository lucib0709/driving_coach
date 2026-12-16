package ro.drivingcoach.core.application

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionStatus
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.test.replay.ReplaySource
import ro.drivingcoach.test.replay.SyntheticIds
import ro.drivingcoach.test.replay.VirtualClock
import java.time.Instant

class ObserveSessionTest {
    private fun sample(nanos: Long) = Telemetry.Sample(Tick(nanos), Signal.SPEED, Origin.SYNTHETIC, Reading.Missing(MissingReason.TIMEOUT))

    @Test
    fun replayIsOrderedAndDoesNotInventValues() =
        runTest {
            suspend fun replay(): List<Pair<String, Telemetry>> {
                val clock = VirtualClock()
                val ids = SyntheticIds()
                val source = ReplaySource(listOf(sample(2), sample(1), sample(4)), clock)
                source.connect("synthetic", "synthetic")
                val result = ObserveSession(source).ordered().toList()
                assertEquals(listOf(sample(2), Telemetry.Gap(Tick(2), GapReason.OUT_OF_ORDER, 1), sample(4)), result)
                assertEquals(SessionStatus.Idle, source.status.value)
                return result.map { ids.next() to it }
            }
            assertEquals(replay(), replay())
        }

    @Test
    fun reportsOverflowOnceEvenIfProducerStops() {
        val clock = VirtualClock()
        val queue = SampleQueue(1, clock)
        queue.offer(sample(1))
        queue.offer(sample(2))
        queue.offer(sample(3))
        clock.now = Tick(4)
        clock.anchor = Instant.parse("2026-01-01T00:00:00Z")
        assertEquals(sample(1), queue.poll())
        assertEquals(Telemetry.Gap(Tick(4), GapReason.QUEUE_FULL, 2), queue.poll())
        assertNull(queue.poll())
    }

    @Test
    fun cancellationReleasesSource() =
        runTest {
            val source = ReplaySource(listOf(sample(1)), VirtualClock())
            source.connect("synthetic", "synthetic")
            val job = launch { ObserveSession(source).ordered().collect { awaitCancellation() } }
            yield()
            job.cancelAndJoin()
            assertEquals(SessionStatus.Idle, source.status.value)
        }
}
