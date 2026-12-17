package ro.drivingcoach.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripStore

// Lease owned by the arbiter. The coordinator never reconstructs it from storage.
interface OwnedLease {
    fun isCurrent(): Boolean

    suspend fun release()
}

class NamedSource(
    val name: String,
    val samples: Flow<Telemetry>,
)

sealed interface StartResult {
    data class Started(
        val tripId: String,
    ) : StartResult

    data class Rejected(
        val reason: String,
    ) : StartResult
}

// Single owner of one trip. Start, stop and failure handling are serialized, so repeated UI attach or stop is idempotent.
class RecordingSessionCoordinator(
    private val store: TripStore,
    private val clock: SessionClock,
    private val ids: IdSource,
    private val scope: CoroutineScope,
    private val checkpointIntervalMillis: Long = store.checkpointIntervalMillis,
) {
    init {
        require(checkpointIntervalMillis in 1_000..5_000)
    }

    private val lock = Mutex()
    private val state = MutableStateFlow<RecordingStatus>(RecordingStatus.Idle)
    val status: StateFlow<RecordingStatus> = state

    private var active: Active? = null

    private class Active(
        val tripId: String,
        val lease: OwnedLease,
        val sourceCount: Int,
        val jobs: MutableList<Job>,
        val live: MutableSet<String>,
        var lastCheckpoint: Tick?,
    )

    suspend fun start(
        vehicleId: String,
        adapterId: String,
        lease: OwnedLease,
        sources: List<NamedSource>,
    ): StartResult =
        lock.withLock {
            active?.let { return@withLock StartResult.Started(it.tripId) }
            if (!lease.isCurrent()) return@withLock StartResult.Rejected("lease is not current")
            if (sources.isEmpty()) return@withLock StartResult.Rejected("no sources")
            if (sources.distinctBy { it.name }.size != sources.size || sources.any { !it.name.matches(Regex("[a-zA-Z0-9_-]{1,32}")) }) {
                return@withLock StartResult.Rejected("invalid source aliases")
            }
            val tripId = ids.next()
            try {
                store.open(tripId, vehicleId, adapterId)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                lease.release()
                return@withLock StartResult.Rejected("trip could not be opened")
            }
            val session = Active(tripId, lease, sources.size, mutableListOf(), sources.mapTo(mutableSetOf()) { it.name }, null)
            active = session
            sources.forEach { source ->
                session.jobs += scope.launch { collect(session, source) }
            }
            session.jobs += scope.launch { checkpoints(session) }
            state.value = RecordingStatus.Recording(tripId, session.live.toSet(), null, degraded = false)
            StartResult.Started(tripId)
        }

    suspend fun stop() {
        val finished = lock.withLock { active } ?: return
        finish(finished, TripOutcome.COMPLETED, "stopped by user")
    }

    private suspend fun collect(
        session: Active,
        source: NamedSource,
    ) {
        try {
            source.samples.collect observation@{ sample ->
                lock.withLock {
                    if (active !== session) return@observation
                    if (!session.lease.isCurrent()) {
                        finishLocked(session, TripOutcome.INTERRUPTED, "lease expired")
                    } else {
                        try {
                            store.append(session.tripId, Observation(source.name, sample))
                        } catch (failure: Exception) {
                            finishLocked(session, TripOutcome.INTERRUPTED, "journal append failed")
                        }
                    }
                }
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            // Source loss is visible and degraded. It is not silent, and the trip continues on other sources.
        }
        lock.withLock {
            if (active !== session) return@withLock
            session.live.remove(source.name)
            val at = clock.elapsed()
            try {
                store.append(session.tripId, Observation(source.name, Telemetry.Gap(at, GapReason.DISCONNECTED, 0)))
                store.checkpoint(session.tripId, at)
                session.lastCheckpoint = at
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                finishLocked(session, TripOutcome.INTERRUPTED, "checkpoint write failed")
                return@withLock
            }
            if (session.live.isEmpty()) {
                finishLocked(session, TripOutcome.INTERRUPTED, "all sources lost")
            } else {
                state.value = recording(session, degraded = true)
            }
        }
    }

    private suspend fun checkpoints(session: Active) {
        while (true) {
            delay(checkpointIntervalMillis)
            val failed =
                lock.withLock {
                    if (active !== session) return
                    try {
                        if (!session.lease.isCurrent()) {
                            finishLocked(session, TripOutcome.INTERRUPTED, "lease expired")
                            return
                        }
                        val at = clock.elapsed()
                        store.checkpoint(session.tripId, at)
                        session.lastCheckpoint = at
                        state.value = recording(session, degraded = session.live.size < session.sourceCount)
                        null
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        // A writer failure ends capture immediately so no state claims progress that was not written.
                        finishLocked(session, TripOutcome.INTERRUPTED, "checkpoint write failed")
                        failure
                    }
                }
            if (failed != null) return
        }
    }

    private suspend fun finish(
        session: Active,
        outcome: TripOutcome,
        reason: String,
    ) {
        lock.withLock {
            if (active !== session) return
            finishLocked(session, outcome, reason)
        }
    }

    // Caller holds the lock. Writes exactly once and releases the lease while still able to suspend.
    // Children are cancelled last, because one of them may be the coroutine running this code.
    private suspend fun finishLocked(
        session: Active,
        outcome: TripOutcome,
        reason: String,
    ) {
        if (active !== session) return
        active = null
        try {
            store.finish(session.tripId, outcome)
            state.value =
                when (outcome) {
                    TripOutcome.COMPLETED -> RecordingStatus.Completed(session.tripId)
                    TripOutcome.INTERRUPTED -> RecordingStatus.Interrupted(session.tripId, reason)
                }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            state.value = RecordingStatus.Interrupted(session.tripId, "trip could not be finalized")
        } finally {
            session.lease.release()
            session.jobs.forEach { it.cancel() }
        }
    }

    private fun recording(
        session: Active,
        degraded: Boolean,
    ): RecordingStatus.Recording = RecordingStatus.Recording(session.tripId, session.live.toSet(), session.lastCheckpoint, degraded)
}

// Relaunch never resumes a trip by itself. Recovery of the committed prefix requires an explicit user action.
object SessionRecovery {
    sealed interface Plan {
        data object NothingToRecover : Plan

        data class AwaitUserChoice(
            val tripId: String,
        ) : Plan

        data class RecoverPrefix(
            val tripId: String,
        ) : Plan
    }

    fun plan(
        unfinishedTripId: String?,
        userChoseRecovery: Boolean,
    ): Plan =
        when {
            unfinishedTripId == null -> Plan.NothingToRecover
            userChoseRecovery -> Plan.RecoverPrefix(unfinishedTripId)
            else -> Plan.AwaitUserChoice(unfinishedTripId)
        }
}
