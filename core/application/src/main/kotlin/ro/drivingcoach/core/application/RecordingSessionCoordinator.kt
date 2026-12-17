package ro.drivingcoach.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.InterruptedTrip
import ro.drivingcoach.core.domain.MountState
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.RecordingControl
import ro.drivingcoach.core.domain.RecordingLinkUpdate
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.SourceQuality
import ro.drivingcoach.core.domain.SourceState
import ro.drivingcoach.core.domain.StartResult
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRepository
import ro.drivingcoach.core.domain.TripStore

// Lease owned by the arbiter. The coordinator never reconstructs it from storage.
interface OwnedLease {
    fun isCurrent(): Boolean

    suspend fun release()
}

class NamedSource private constructor(
    val observations: Flow<Observation>,
    val name: String,
    val required: Boolean,
    val link: Flow<RecordingLinkUpdate>? = null,
) {
    constructor(name: String, samples: Flow<Telemetry>) : this(samples.map { Observation(name, it) }, name, false)

    companion object {
        fun vehicleLink(updates: Flow<RecordingLinkUpdate>) =
            NamedSource(kotlinx.coroutines.flow.emptyFlow(), "obd", required = true, link = updates)

        fun observed(
            name: String,
            observations: Flow<Observation>,
            required: Boolean = false,
        ) = NamedSource(observations, name, required)
    }
}

// Optional per-session analysis. Fusion and detectors arrive with 006/007. Until then nothing is attached.
// Implementations must not block. A failure disables analysis for the trip and never stops capture.
interface SessionAnalysis {
    fun accept(observation: Observation): List<DrivingEvent>

    val mountState: MountState? get() = null

    fun traceQuality(observation: Observation): String? = null

    fun usedForAnalysis(observation: Observation): Boolean = false

    fun finish(): List<DrivingEvent> = emptyList()

    // Shadow exposure for the trip, when the optional fusion path is on.
    fun fusion(): FusionSummary? = null

    // Called after any gap or source loss, so no episode spans invalid data.
    fun reset()

    object None : SessionAnalysis {
        override fun accept(observation: Observation): List<DrivingEvent> = emptyList()

        override fun reset() = Unit
    }
}

class PreparedSession(
    val vehicleId: String,
    val adapterId: String,
    val lease: OwnedLease,
    val sources: List<NamedSource>,
)

// Supplies a session only after a visible user start passed the parked, permission and arbiter checks.
// A null result means nothing was claimed. The coordinator never calls this without being asked to start.
fun interface SessionLauncher {
    suspend fun prepare(): PreparedSession?
}

// Single owner of one trip. Start, stop and failure handling are serialized, so repeated UI attach or stop is idempotent.
class RecordingSessionCoordinator(
    private val store: TripStore,
    private val clock: SessionClock,
    private val ids: IdSource,
    private val scope: CoroutineScope,
    private val checkpointIntervalMillis: Long = store.checkpointIntervalMillis,
    private val launcher: SessionLauncher? = null,
    private val analysis: () -> SessionAnalysis = { SessionAnalysis.None },
    private val sourceQueue: Int = SOURCE_QUEUE,
) : RecordingControl {
    init {
        require(checkpointIntervalMillis in 1_000..5_000)
        require(sourceQueue in 1..4_096)
    }

    private val lock = Mutex()
    private val state = MutableStateFlow<RecordingStatus>(RecordingStatus.Idle)
    override val status: StateFlow<RecordingStatus> = state

    private var active: Active? = null

    // Samples a full queue refused. Written by the producer and taken by the consumer.
    private class Loss {
        private var count = 0L
        private var at = 0L

        @Synchronized fun add(
            tick: Long,
            weight: Long,
        ) {
            if (count == 0L) at = tick
            count = Math.addExact(count, weight)
        }

        @Synchronized fun pending(): Boolean = count > 0

        @Synchronized fun take(): Telemetry.Gap? =
            if (count == 0L) {
                null
            } else {
                Telemetry
                    .Gap(
                        Tick(at),
                        GapReason.QUEUE_FULL,
                        count,
                    ).also { count = 0 }
            }
    }

    // Mutated only while holding the lock.
    private class Tally {
        var live = true
        var reconnecting = false
        var samples = 0L
        var gaps = 0L
        var dropped = 0L
        var watermark: Tick? = null

        fun quality(): SourceQuality {
            val state =
                when {
                    live -> SourceState.LIVE
                    reconnecting -> SourceState.RECONNECTING
                    else -> SourceState.LOST
                }
            return SourceQuality(state, samples, gaps, dropped, watermark)
        }
    }

    private class Active(
        val tripId: String,
        val lease: OwnedLease,
        val startedAt: Tick,
        val tallies: Map<String, Tally>,
        val jobs: MutableList<Job>,
        var analysis: SessionAnalysis,
        var analysisFailed: Boolean = false,
        var lastCheckpoint: Tick? = null,
        var segmentOrigin: Tick? = null,
    ) {
        val live: Int get() = tallies.values.count { it.live }
    }

    // Starts from a prepared session. Idempotent while a trip is live.
    override suspend fun start(): StartResult =
        lock.withLock {
            active?.let { return@withLock StartResult.Started(it.tripId) }
            val source = launcher ?: return@withLock StartResult.Rejected("no session launcher")
            val prepared =
                try {
                    source.prepare()
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    null
                } ?: return@withLock StartResult.Rejected("session is not ready")
            startLocked(prepared.vehicleId, prepared.adapterId, prepared.lease, prepared.sources)
        }

    suspend fun start(
        vehicleId: String,
        adapterId: String,
        lease: OwnedLease,
        sources: List<NamedSource>,
    ): StartResult =
        lock.withLock {
            active?.let { return@withLock StartResult.Started(it.tripId) }
            startLocked(vehicleId, adapterId, lease, sources)
        }

    // The caller holds the lock and has seen no active trip. Every rejection releases the lease it was handed.
    private suspend fun startLocked(
        vehicleId: String,
        adapterId: String,
        lease: OwnedLease,
        sources: List<NamedSource>,
    ): StartResult {
        suspend fun reject(reason: String): StartResult {
            lease.release()
            return StartResult.Rejected(reason)
        }
        if (!lease.isCurrent()) return StartResult.Rejected("lease is not current")
        if (sources.isEmpty()) return reject("no sources")
        if (sources.distinctBy { it.name }.size != sources.size || sources.any { !it.name.matches(ALIAS) }) {
            return reject("invalid source aliases")
        }
        val tripId = ids.next()
        // Once the journal transaction starts, cancellation must either leave no row or finalize that row.
        var opened = false
        try {
            withContext(NonCancellable) {
                store.open(tripId, vehicleId, adapterId)
                opened = true
            }
            currentCoroutineContext().ensureActive()
            scope.coroutineContext.ensureActive()
        } catch (failure: CancellationException) {
            withContext(NonCancellable) {
                try {
                    if (opened) runCatching { store.finish(tripId, TripOutcome.INTERRUPTED) }
                } finally {
                    lease.release()
                }
            }
            throw failure
        } catch (failure: Exception) {
            return reject("trip could not be opened")
        }
        val session =
            Active(tripId, lease, clock.elapsed(), sources.associate { it.name to Tally() }, mutableListOf(), analysis())
        active = session
        sources.forEach { source ->
            session.jobs += scope.launch { collect(session, source) }
        }
        session.jobs += scope.launch { checkpoints(session) }
        state.value = recording(session)
        return StartResult.Started(tripId)
    }

    override suspend fun stop() {
        val finished = lock.withLock { active } ?: return
        lock.withLock {
            val interrupted = finished.tallies.values.any { it.reconnecting }
            finishLocked(finished, if (interrupted) TripOutcome.INTERRUPTED else TripOutcome.COMPLETED, "stopped by user")
        }
    }

    override suspend fun interrupt(reason: String) {
        val finished = lock.withLock { active } ?: return
        finish(finished, TripOutcome.INTERRUPTED, reason)
    }

    // The producer never suspends on the journal. While a loss is pending it drops instead of queueing, so no sample can
    // overtake its own gap. The consumer journals one ordered gap with the exact count as soon as the queue drains.
    private suspend fun collect(
        session: Active,
        source: NamedSource,
    ) {
        val link = source.link
        if (link == null) {
            collectSamples(session, source)
        } else {
            try {
                link.collect { update ->
                    when (update) {
                        is RecordingLinkUpdate.Sample -> accept(session, source.name, update.observation)
                        RecordingLinkUpdate.Reconnecting, is RecordingLinkUpdate.Reattached -> updateLink(session, source.name, update)
                    }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                // A failed or unverifiable connection terminates the required source.
            }
        }
        lock.withLock {
            if (active !== session) return@withLock
            val tally = session.tallies.getValue(source.name)
            val alreadyLost = !tally.live
            tally.live = false
            tally.reconnecting = false
            session.analysis.resetSafely(session)
            val at = clock.elapsed()
            try {
                if (!alreadyLost) {
                    store.append(session.tripId, Observation(source.name, Telemetry.Gap(at, GapReason.DISCONNECTED, 0)))
                }
                store.checkpoint(session.tripId, at)
                session.lastCheckpoint = at
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                finishLocked(session, TripOutcome.INTERRUPTED, "checkpoint write failed")
                return@withLock
            }
            if (source.required || (session.live == 0 && session.tallies.values.none { it.reconnecting })) {
                finishLocked(session, TripOutcome.INTERRUPTED, if (source.required) "required source lost" else "all sources lost")
            } else {
                state.value = recording(session)
            }
        }
    }

    private suspend fun collectSamples(
        session: Active,
        source: NamedSource,
    ) {
        val queue = Channel<Observation>(sourceQueue)
        val loss = Loss()
        try {
            coroutineScope {
                launch {
                    while (true) {
                        val next =
                            queue.tryReceive().getOrNull() ?: run {
                                loss.take()?.let { accept(session, source.name, Observation(source.name, it)) }
                                queue.receiveCatching().getOrNull()
                            } ?: break
                        accept(session, source.name, next)
                    }
                    loss.take()?.let { accept(session, source.name, Observation(source.name, it)) }
                }
                try {
                    source.observations.collect { item ->
                        if (loss.pending() || queue.trySend(item).isFailure) {
                            val telemetry = item.telemetry
                            loss.add(telemetry.at.nanos, (telemetry as? Telemetry.Gap)?.dropped?.coerceAtLeast(1L) ?: 1L)
                        }
                    }
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    // Source loss is visible and degraded. It is not silent, and the trip continues on other sources.
                }
                queue.close()
            }
        } finally {
            queue.cancel()
        }
    }

    private suspend fun updateLink(
        session: Active,
        name: String,
        update: RecordingLinkUpdate,
    ) = lock.withLock {
        if (active !== session) return@withLock
        val tally = session.tallies.getValue(name)
        val at = clock.elapsed()
        session.analysis.resetSafely(session)
        try {
            when (update) {
                RecordingLinkUpdate.Reconnecting -> {
                    check(tally.live)
                    tally.live = false
                    tally.reconnecting = true
                    tally.gaps++
                    store.append(session.tripId, Observation(name, Telemetry.Gap(at, GapReason.DISCONNECTED, 0)))
                    store.checkpoint(session.tripId, at)
                }
                is RecordingLinkUpdate.Reattached -> {
                    check(tally.reconnecting)
                    store.startReconnectedSegment(session.tripId, update.capabilityRevision, at)
                    session.segmentOrigin = at
                    tally.watermark = null
                    tally.live = true
                    tally.reconnecting = false
                }
                is RecordingLinkUpdate.Sample -> error("sample is not a connection boundary")
            }
            session.lastCheckpoint = at
            state.value = recording(session)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            finishLocked(session, TripOutcome.INTERRUPTED, "connection boundary could not be saved")
        }
    }

    private suspend fun accept(
        session: Active,
        name: String,
        observation: Observation,
    ) {
        val item = observation.telemetry
        lock.withLock {
            if (active !== session) return
            if (!session.lease.isCurrent()) {
                finishLocked(session, TripOutcome.INTERRUPTED, "lease expired")
                return
            }
            val tally = session.tallies.getValue(name)
            // The watermark is the newest accepted sample. Anything older is journaled as a gap, never as a measurement.
            val mark = tally.watermark
            val recorded =
                if (item is Telemetry.Sample &&
                    (mark?.let { item.at < it } == true || session.segmentOrigin?.let { item.at < it } == true)
                ) {
                    Telemetry.Gap(maxOf(item.at, session.segmentOrigin ?: item.at), GapReason.OUT_OF_ORDER, 1)
                } else {
                    item
                }
            val entry = if (recorded === item) observation.copy(source = name) else Observation(name, recorded)
            val events: List<DrivingEvent>
            when (recorded) {
                is Telemetry.Sample -> {
                    tally.samples++
                    tally.watermark = recorded.at
                    events = session.analysis.acceptSafely(session, entry)
                }
                is Telemetry.Gap -> {
                    tally.gaps++
                    tally.dropped = Math.addExact(tally.dropped, recorded.dropped)
                    session.analysis.resetSafely(session)
                    events = emptyList()
                }
            }
            try {
                val proven = entry.quality == "qualified" && runCatching { session.analysis.usedForAnalysis(entry) }.getOrDefault(false)
                val diagnostics = runCatching { session.analysis.traceQuality(entry) }.getOrNull()
                val quality = if (proven) "analysis-eligible" else diagnostics ?: entry.quality
                store.append(session.tripId, entry.copy(quality = quality), events)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                finishLocked(session, TripOutcome.INTERRUPTED, "journal append failed")
            }
        }
    }

    private fun SessionAnalysis.acceptSafely(
        session: Active,
        observation: Observation,
    ): List<DrivingEvent> =
        try {
            accept(observation)
        } catch (failure: Exception) {
            disableAnalysis(session)
            emptyList()
        }

    private fun SessionAnalysis.resetSafely(session: Active) {
        try {
            reset()
        } catch (failure: Exception) {
            disableAnalysis(session)
        }
    }

    private fun disableAnalysis(session: Active) {
        session.analysis = SessionAnalysis.None
        session.analysisFailed = true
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
                        state.value = recording(session)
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
            val closing =
                if (outcome ==
                    TripOutcome.COMPLETED
                ) {
                    runCatching { session.analysis.finish() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            if (closing.isNotEmpty()) store.appendClosingEvents(session.tripId, closing)
            runCatching { session.analysis.fusion() }.getOrNull()?.let { summary ->
                try {
                    store.recordFusion(session.tripId, summary)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    // The shadow figure is optional. Losing it must not fail the trip.
                }
            }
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

    private fun recording(session: Active): RecordingStatus.Recording =
        RecordingStatus.Recording(
            tripId = session.tripId,
            liveSources =
                session.tallies
                    .filterValues { it.live }
                    .keys
                    .toSet(),
            lastCheckpoint = session.lastCheckpoint,
            degraded = session.live < session.tallies.size,
            sources = session.tallies.mapValues { it.value.quality() },
            startedAt = session.startedAt,
            analysisFailed = session.analysisFailed,
            mountState = session.analysis.mountState,
        )

    companion object {
        const val SOURCE_QUEUE = 256
        private val ALIAS = Regex("[a-zA-Z0-9_-]{1,32}")
    }
}

// Relaunch never resumes a trip by itself. The committed prefix is closed as interrupted, and a resume needs an explicit user action.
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

    // Run once at launch, before any capture. It verifies and closes interrupted prefixes and never starts a coordinator.
    suspend fun reconcile(repository: TripRepository): List<InterruptedTrip> = repository.recover()
}
