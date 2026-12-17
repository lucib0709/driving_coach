package ro.drivingcoach.core.application

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripStore
import java.time.Instant

private class FakeStore(
    private val failCheckpointAt: Int = Int.MAX_VALUE,
) : TripStore {
    override val checkpointIntervalMillis = 5_000L

    val opens = mutableListOf<String>()
    val checkpoints = mutableListOf<String>()
    val finishes = mutableListOf<Pair<String, TripOutcome>>()
    private var writes = 0

    override suspend fun open(
        tripId: String,
        vehicleId: String,
        adapterId: String,
    ) {
        opens += tripId
    }

    val rows = mutableListOf<Observation>()

    override fun append(
        tripId: String,
        observation: Observation,
        events: List<DrivingEvent>,
    ) {
        rows += observation
    }

    override suspend fun checkpoint(
        tripId: String,
        at: Tick,
    ) {
        writes++
        if (writes >= failCheckpointAt) throw IllegalStateException("disk full")
        checkpoints += tripId
    }

    override suspend fun finish(
        tripId: String,
        outcome: TripOutcome,
    ) {
        finishes += tripId to outcome
    }
}

private class FakeLease(
    var current: Boolean = true,
) : OwnedLease {
    var releases = 0

    override fun isCurrent(): Boolean = current

    override suspend fun release() {
        releases++
        current = false
    }
}

private class FixedClock : SessionClock {
    override fun elapsed(): Tick = Tick(1_000_000_000L)

    override fun utc(): Instant = Instant.EPOCH
}

private fun ids(): () -> String {
    var n = 0
    return { "trip-${++n}" }
}

private val neverEnding: Flow<Telemetry> = flow { awaitCancellation() }
private val ends: Flow<Telemetry> = flow { }

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingSessionCoordinatorTest {
    private fun coordinator(
        scope: kotlinx.coroutines.CoroutineScope,
        store: TripStore,
    ): RecordingSessionCoordinator {
        val next = ids()
        return RecordingSessionCoordinator(store, FixedClock(), IdSource { next() }, scope)
    }

    @Test
    fun repeatedStartCreatesOneTripAndOneCollectorPerSource() =
        runTest {
            val store = FakeStore()
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, store)
            val sources = listOf(NamedSource("gps", neverEnding), NamedSource("imu", neverEnding))
            val first = coordinator.start("car", "adapter", lease, sources)
            val second = coordinator.start("car", "adapter", lease, sources)
            assertEquals(first, second)
            assertEquals(1, store.opens.size)
            coordinator.stop()
        }

    @Test
    fun staleLeaseWritesNothing() =
        runTest {
            val store = FakeStore()
            val coordinator = coordinator(backgroundScope, store)
            val lease = FakeLease(current = false)
            val result = coordinator.start("car", "adapter", lease, listOf(NamedSource("gps", neverEnding)))
            assertTrue(result is StartResult.Rejected)
            assertTrue(store.opens.isEmpty())
            assertEquals(RecordingStatus.Idle, coordinator.status.value)
        }

    @Test
    fun stopIsIdempotentAndReleasesOnce() =
        runTest {
            val store = FakeStore()
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", lease, listOf(NamedSource("gps", neverEnding)))
            coordinator.stop()
            coordinator.stop()
            assertEquals(listOf("trip-1" to TripOutcome.COMPLETED), store.finishes)
            assertEquals(1, lease.releases)
            assertEquals(RecordingStatus.Completed("trip-1"), coordinator.status.value)
        }

    @Test
    fun oneSourceLossDegradesButContinues() =
        runTest {
            val store = FakeStore()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", FakeLease(), listOf(NamedSource("gps", ends), NamedSource("imu", neverEnding)))
            advanceTimeBy(1)
            val status = coordinator.status.value as RecordingStatus.Recording
            assertTrue(status.degraded)
            assertEquals(GapReason.DISCONNECTED, (store.rows.single().telemetry as Telemetry.Gap).reason)
            assertEquals(listOf("trip-1"), store.checkpoints)
            assertEquals(42L, status.checkpointAgeNanos(Tick(1_000_000_042)))
            assertEquals(setOf("imu"), status.liveSources)
            coordinator.stop()
        }

    @Test
    fun losingEverySourceInterruptsAndReleases() =
        runTest {
            val store = FakeStore()
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", lease, listOf(NamedSource("gps", ends)))
            advanceTimeBy(1)
            assertTrue(coordinator.status.value is RecordingStatus.Interrupted)
            assertEquals(listOf("trip-1" to TripOutcome.INTERRUPTED), store.finishes)
            assertEquals(1, lease.releases)
        }

    @Test
    fun samplesReachJournalAndExpiredLeaseInterruptsEvenWhenSilent() =
        runTest {
            val store = FakeStore()
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, store)
            val gap = Telemetry.Gap(Tick(20), GapReason.OUT_OF_ORDER, 2)
            coordinator.start(
                "car",
                "adapter",
                lease,
                listOf(
                    NamedSource(
                        "imu",
                        flow {
                            emit(gap)
                            awaitCancellation()
                        },
                    ),
                ),
            )
            advanceTimeBy(1)
            assertEquals(listOf(Observation("imu", gap)), store.rows)
            lease.current = false
            advanceTimeBy(5000)
            assertEquals(RecordingStatus.Interrupted("trip-1", "lease expired"), coordinator.status.value)
            assertEquals(1, lease.releases)
        }

    @Test
    fun writerFailureInterruptsAtTheCheckpoint() =
        runTest {
            val store = FakeStore(failCheckpointAt = 1)
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", lease, listOf(NamedSource("gps", neverEnding)))
            advanceTimeBy(5_001)
            assertEquals(RecordingStatus.Interrupted("trip-1", "checkpoint write failed"), coordinator.status.value)
            assertEquals(1, lease.releases)
            assertTrue(store.checkpoints.isEmpty())
        }

    @Test
    fun stopDuringHangingSourcesFinishesPromptly() =
        runTest {
            val store = FakeStore()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", FakeLease(), listOf(NamedSource("gps", neverEnding)))
            coordinator.stop()
            assertEquals(RecordingStatus.Completed("trip-1"), coordinator.status.value)
        }

    @Test
    fun relaunchNeverResumesWithoutAnExplicitChoice() {
        assertEquals(SessionRecovery.Plan.AwaitUserChoice("t"), SessionRecovery.plan("t", userChoseRecovery = false))
        assertEquals(SessionRecovery.Plan.NothingToRecover, SessionRecovery.plan(null, userChoseRecovery = true))
        assertEquals(SessionRecovery.Plan.RecoverPrefix("t"), SessionRecovery.plan("t", userChoseRecovery = true))
    }
}
