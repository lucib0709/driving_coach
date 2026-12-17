package ro.drivingcoach.core.application

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.InterruptedTrip
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.RecordingLinkUpdate
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.SourceState
import ro.drivingcoach.core.domain.StartResult
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRepository
import ro.drivingcoach.core.domain.TripStore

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
    fun reconnectRemainsOneTripAndWritesABoundaryBeforeNewData() =
        runTest {
            val store = FakeStore()
            val recorder = coordinator(backgroundScope, store)
            val vehicle =
                NamedSource.vehicleLink(
                    flow {
                        emit(RecordingLinkUpdate.Reconnecting)
                        delay(500)
                        emit(RecordingLinkUpdate.Reattached("revalidated"))
                        emit(RecordingLinkUpdate.Sample(Observation("obd", speed(1_100_000_000L))))
                        awaitCancellation()
                    },
                )
            recorder.start("car", "adapter", FakeLease(), listOf(vehicle, NamedSource("phone", neverEnding)))
            advanceTimeBy(1)
            val degraded = recorder.status.value as RecordingStatus.Recording
            assertEquals(SourceState.RECONNECTING, degraded.sources.getValue("obd").state)
            assertEquals(setOf("phone"), degraded.liveSources)
            assertEquals(GapReason.DISCONNECTED, (store.rows.single().telemetry as Telemetry.Gap).reason)
            advanceTimeBy(500)
            assertEquals(listOf("trip-1"), store.opens)
            assertEquals(listOf("trip-1" to "revalidated"), store.reattached)
            assertEquals(2, store.rows.size)
            assertEquals(SourceState.LIVE, (recorder.status.value as RecordingStatus.Recording).sources.getValue("obd").state)
            recorder.stop()
        }

    @Test
    fun stopDuringBackoffInterruptsAndRejectsLateAttachment() =
        runTest {
            val store = FakeStore()
            val lease = FakeLease()
            val recorder = coordinator(backgroundScope, store)
            val vehicle =
                NamedSource.vehicleLink(
                    flow {
                        emit(RecordingLinkUpdate.Reconnecting)
                        delay(500)
                        emit(RecordingLinkUpdate.Reattached("too-late"))
                        awaitCancellation()
                    },
                )
            recorder.start("car", "adapter", lease, listOf(vehicle))
            advanceTimeBy(1)
            recorder.stop()
            advanceTimeBy(1_000)
            assertEquals(listOf("trip-1" to TripOutcome.INTERRUPTED), store.finishes)
            assertTrue(store.reattached.isEmpty())
            assertEquals(1, lease.releases)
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

    private fun launched(
        scope: kotlinx.coroutines.CoroutineScope,
        store: TripStore,
        prepare: suspend () -> PreparedSession?,
        analysis: () -> SessionAnalysis = { SessionAnalysis.None },
        queue: Int = RecordingSessionCoordinator.SOURCE_QUEUE,
    ): RecordingSessionCoordinator {
        val next = ids()
        return RecordingSessionCoordinator(
            store,
            FixedClock(),
            IdSource { next() },
            scope,
            launcher = SessionLauncher { prepare() },
            analysis = analysis,
            sourceQueue = queue,
        )
    }

    @Test
    fun concurrentControlStartsClaimOneSessionAndOnePoller() =
        runTest {
            val store = FakeStore()
            var prepared = 0
            val coordinator =
                launched(backgroundScope, store, {
                    prepared++
                    PreparedSession("car", "adapter", FakeLease(), listOf(NamedSource("gps", neverEnding)))
                })
            val results = (1..8).map { async { coordinator.start() } }.awaitAll()
            assertEquals(1, prepared)
            assertEquals(1, results.toSet().size)
            assertEquals(1, store.opens.size)
            coordinator.stop()
        }

    @Test
    fun startWithoutAReadySessionPublishesNoRecordingState() =
        runTest {
            val store = FakeStore()
            val notReady = launched(backgroundScope, store, { null })
            assertEquals(StartResult.Rejected("session is not ready"), notReady.start())
            val broken = launched(backgroundScope, store, { throw IllegalStateException("arbiter busy") })
            assertEquals(StartResult.Rejected("session is not ready"), broken.start())
            val none = RecordingSessionCoordinator(store, FixedClock(), IdSource { "x" }, backgroundScope)
            assertEquals(StartResult.Rejected("no session launcher"), none.start())
            assertTrue(store.opens.isEmpty())
            for (c in listOf(notReady, broken, none)) assertEquals(RecordingStatus.Idle, c.status.value)
        }

    @Test
    fun everyRejectedStartReleasesTheLeaseItWasGiven() =
        runTest {
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, FakeStore())
            assertTrue(coordinator.start("car", "adapter", lease, emptyList()) is StartResult.Rejected)
            assertEquals(1, lease.releases)
            val aliasLease = FakeLease()
            assertTrue(coordinator.start("car", "adapter", aliasLease, listOf(NamedSource("a b", neverEnding))) is StartResult.Rejected)
            assertEquals(1, aliasLease.releases)
            val openLease = FakeLease()
            val failing = coordinator(backgroundScope, FakeStore(failOpen = true))
            assertTrue(failing.start("car", "adapter", openLease, listOf(NamedSource("gps", neverEnding))) is StartResult.Rejected)
            assertEquals(1, openLease.releases)
            assertEquals(RecordingStatus.Idle, failing.status.value)
        }

    @Test
    fun olderSampleBecomesAGapAndNeverAMeasurement() =
        runTest {
            val store = FakeStore()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", FakeLease(), listOf(NamedSource("gps", emitThenHang(speed(100), speed(50), speed(200)))))
            advanceTimeBy(1)
            val rows = store.rows.map { it.telemetry }
            assertEquals(listOf(speed(100), Telemetry.Gap(Tick(50), GapReason.OUT_OF_ORDER, 1), speed(200)), rows)
            val quality = (coordinator.status.value as RecordingStatus.Recording).sources
            advanceTimeBy(5_001)
            val after = (coordinator.status.value as RecordingStatus.Recording).sources.getValue("gps")
            assertEquals(2, after.samples)
            assertEquals(1, after.gaps)
            assertEquals(Tick(200), after.watermark)
            assertEquals(SourceState.LIVE, after.state)
            assertTrue(quality.containsKey("gps"))
            coordinator.stop()
        }

    @Test
    fun fullQueueBecomesOneOrderedGapWithTheExactLossCount() =
        runTest {
            val store = FakeStore()
            val coordinator =
                launched(backgroundScope, store, {
                    val items = (1L..5L).map { speed(it) }.toTypedArray()
                    PreparedSession("car", "adapter", FakeLease(), listOf(NamedSource("imu", emitThenHang(*items))))
                }, queue = 2)
            coordinator.start()
            advanceTimeBy(1)
            val rows = store.rows.map { it.telemetry }
            assertEquals(listOf(speed(1), speed(2), Telemetry.Gap(Tick(3), GapReason.QUEUE_FULL, 3)), rows)
            coordinator.stop()
        }

    @Test
    fun statusReportsQualityElapsedTimeAndCheckpointAge() =
        runTest {
            val coordinator = coordinator(backgroundScope, FakeStore())
            coordinator.start("car", "adapter", FakeLease(), listOf(NamedSource("gps", emitThenHang(speed(10), speed(20)))))
            advanceTimeBy(5_001)
            val status = coordinator.status.value as RecordingStatus.Recording
            assertEquals(2L, status.sources.getValue("gps").samples)
            assertEquals(500_000_000L, status.elapsedNanos(Tick(1_500_000_000L)))
            assertEquals(0L, status.checkpointAgeNanos(Tick(1_000_000_000L)))
            assertFalse(status.degraded)
            coordinator.stop()
        }

    @Test
    fun shadowFusionIsStoredOnEitherOutcomeAndNeverFailsTheTrip() =
        runTest {
            val summary = FusionSummary(120.0, 10_000_000_000L, 2_000_000_000L)
            for (refuse in listOf(false, true)) {
                val store = FakeStore().also { it.failFusion = refuse }
                val coordinator =
                    launched(backgroundScope, store, {
                        PreparedSession("car", "adapter", FakeLease(), listOf(NamedSource("gps", emitThenHang(speed(10)))))
                    }, analysis = { ScriptedAnalysis(shadow = summary) })
                coordinator.start()
                advanceTimeBy(1)
                coordinator.stop()
                assertEquals(if (refuse) emptyList() else listOf("trip-1" to summary), store.fusions)
                assertEquals(listOf("trip-1" to TripOutcome.COMPLETED), store.finishes)
            }
        }

    @Test
    fun analysisEventsReachTheJournalAndGapsResetIt() =
        runTest {
            val store = FakeStore()
            val analysis = ScriptedAnalysis()
            val coordinator =
                launched(backgroundScope, store, {
                    PreparedSession(
                        "car",
                        "adapter",
                        FakeLease(),
                        listOf(NamedSource("gps", emitThenHang(speed(10), Telemetry.Gap(Tick(20), GapReason.OUT_OF_ORDER, 1)))),
                    )
                }, analysis = { analysis })
            coordinator.start()
            advanceTimeBy(1)
            assertEquals(listOf("e1"), store.events.map { it.id })
            assertEquals(1, analysis.seen.size)
            assertEquals(1, analysis.resets)
            coordinator.stop()
        }

    @Test
    fun failingAnalysisNeverStopsCapture() =
        runTest {
            val store = FakeStore()
            val coordinator =
                launched(backgroundScope, store, {
                    PreparedSession("car", "adapter", FakeLease(), listOf(NamedSource("gps", emitThenHang(speed(10), speed(20)))))
                }, analysis = { ScriptedAnalysis(fail = true) })
            coordinator.start()
            advanceTimeBy(5_001)
            val status = coordinator.status.value as RecordingStatus.Recording
            assertTrue(status.analysisFailed)
            assertEquals(2, store.rows.size)
            assertTrue(store.events.isEmpty())
            coordinator.stop()
        }

    @Test
    fun journalFailureInterruptsAndReleasesOnce() =
        runTest {
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, FakeStore(failAppend = true))
            coordinator.start("car", "adapter", lease, listOf(NamedSource("gps", emitThenHang(speed(10), speed(20)))))
            advanceTimeBy(1)
            assertEquals(RecordingStatus.Interrupted("trip-1", "journal append failed"), coordinator.status.value)
            assertEquals(1, lease.releases)
        }

    @Test
    fun stopCancelsEverySourceCollector() =
        runTest {
            var cancelled = 0
            val watched =
                flow<Telemetry> {
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled++
                    }
                }
            val coordinator = coordinator(backgroundScope, FakeStore())
            coordinator.start("car", "adapter", FakeLease(), listOf(NamedSource("gps", watched), NamedSource("imu", watched)))
            advanceTimeBy(1)
            coordinator.stop()
            advanceTimeBy(1)
            assertEquals(2, cancelled)
        }

    @Test
    fun stopThenStaleSourceSamplesWriteNothingMore() =
        runTest {
            val store = FakeStore()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.start("car", "adapter", FakeLease(), listOf(NamedSource("gps", emitThenHang(speed(10)))))
            advanceTimeBy(1)
            coordinator.stop()
            val written = store.rows.size
            advanceTimeBy(10_000)
            assertEquals(written, store.rows.size)
            assertEquals(1, store.finishes.size)
        }

    @Test
    fun relaunchClosesThePrefixButNeverResumesOrClaimsRecording() =
        runTest {
            val interrupted = InterruptedTrip("old", 1, 4, Tick(9), false)
            var recovered = 0
            val repository =
                object : TripRepository {
                    override suspend fun recover(): List<InterruptedTrip> {
                        recovered++
                        return listOf(interrupted)
                    }
                }
            val trips = SessionRecovery.reconcile(repository)
            assertEquals(listOf(interrupted), trips)
            assertEquals(SessionRecovery.Plan.AwaitUserChoice("old"), SessionRecovery.plan(trips.single().tripId, false))
            val fresh = coordinator(backgroundScope, FakeStore())
            assertEquals(RecordingStatus.Idle, fresh.status.value)
            assertEquals(1, recovered)
            assertNull((fresh.status.value as? RecordingStatus.Recording))
        }

    @Test
    fun platformInterruptEndsAsInterruptedNotCompletedAndIsIdempotent() =
        runTest {
            val store = FakeStore()
            val lease = FakeLease()
            val coordinator = coordinator(backgroundScope, store)
            coordinator.interrupt("nothing running")
            coordinator.start("car", "adapter", lease, listOf(NamedSource("gps", neverEnding)))
            coordinator.interrupt("service destroyed")
            coordinator.interrupt("service destroyed")
            coordinator.stop()
            assertEquals(listOf("trip-1" to TripOutcome.INTERRUPTED), store.finishes)
            assertEquals(RecordingStatus.Interrupted("trip-1", "service destroyed"), coordinator.status.value)
            assertEquals(1, lease.releases)
        }
}
