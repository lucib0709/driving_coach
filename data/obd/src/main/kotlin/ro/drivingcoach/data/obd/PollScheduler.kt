package ro.drivingcoach.data.obd

import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead

data class PollEntry(
    val read: StandardRead,
    val intervalMillis: Long,
    val priority: Int,
) {
    init {
        require(intervalMillis >= 250) { "poll interval below the adapter floor" }
        require(StandardSignals.signalOf(read) != null) { "not a sampled signal" }
    }
}

// What happened to one request. Each category has its own effect on rotation.
sealed interface PollOutcome {
    data object Sample : PollOutcome

    // Only definitive non-support leaves rotation immediately.
    data object Unsupported : PollOutcome

    data object Temporary : PollOutcome

    data object Timeout : PollOutcome

    data object Invalid : PollOutcome

    // Bus error or adapter fault. Every poll stops until the owner restarts the session.
    data object BusAnomaly : PollOutcome
}

sealed interface SignalState {
    data object Scheduled : SignalState

    data object Unsupported : SignalState

    data class Unavailable(
        val reason: MissingReason,
    ) : SignalState
}

// Single in-flight scheduler with bounded retries. It never decides authority. It only chooses among already approved reads.
class PollScheduler(
    entries: List<PollEntry>,
    private val failureLimit: Int = 3,
) {
    init {
        require(failureLimit in 1..10)
        require(entries.map { it.read }.toSet().size == entries.size) { "duplicate poll entry" }
    }

    private val entries = entries.sortedWith(compareBy({ it.priority }, { it.read.name }))
    private val nextDue = mutableMapOf<StandardRead, Long>()
    private val consecutiveFailures = mutableMapOf<StandardRead, Int>()
    private val states = mutableMapOf<StandardRead, SignalState>().apply { entries.forEach { put(it.read, SignalState.Scheduled) } }
    private var started = 0L
    private var costMillis = 0L
    private var halted = false
    private var inFlight: StandardRead? = null

    fun stateOf(read: StandardRead): SignalState = states.getValue(read)

    val isHalted: Boolean get() = halted

    // Returns the single due read with the highest priority, or null when nothing is due.
    fun next(nowMillis: Long): StandardRead? {
        if (halted || inFlight != null) return null
        val active = entries.filter { states[it.read] == SignalState.Scheduled }
        val due =
            active
                .filter { nowMillis >= (nextDue[it.read] ?: 0L) }
                .minWithOrNull(compareBy<PollEntry>({ it.priority }, { nextDue[it.read] ?: 0L })) ?: return null
        // Reserve headroom for higher-priority reads as latency increases. Never overlap or
        // catch up with a burst. On very slow links leave room for other signals between reads.
        if (active.any {
                val remaining = (nextDue[it.read] ?: 0L) - nowMillis
                it.priority < due.priority && costMillis * 2 < it.intervalMillis && remaining in 1 until costMillis
            }
        ) {
            return null
        }
        started = nowMillis
        inFlight = due.read
        return due.read
    }

    fun complete(
        read: StandardRead,
        outcome: PollOutcome,
        nowMillis: Long,
    ) {
        check(inFlight == read) { "completion for a request that is not in flight" }
        inFlight = null
        val entry = entries.first { it.read == read }
        val cost = (nowMillis - started).coerceAtLeast(0)
        costMillis = if (costMillis == 0L) cost else (costMillis * 3 + cost) / 4
        when (outcome) {
            PollOutcome.Sample -> {
                consecutiveFailures[read] = 0
                nextDue[read] =
                    if (costMillis * 2 >= entry.intervalMillis) {
                        nowMillis + entry.intervalMillis
                    } else {
                        started + entry.intervalMillis
                    }
            }
            PollOutcome.Unsupported -> states[read] = SignalState.Unsupported
            PollOutcome.Timeout, PollOutcome.Invalid, PollOutcome.Temporary -> {
                val failures = (consecutiveFailures[read] ?: 0) + 1
                consecutiveFailures[read] = failures
                if (failures >= failureLimit) {
                    val reason =
                        when (outcome) {
                            PollOutcome.Timeout -> MissingReason.TIMEOUT
                            PollOutcome.Temporary -> MissingReason.TEMPORARY
                            else -> MissingReason.INVALID
                        }
                    states[read] = SignalState.Unavailable(reason)
                } else {
                    nextDue[read] = nowMillis + entry.intervalMillis * (1L shl (failures - 1))
                }
            }
            PollOutcome.BusAnomaly -> halted = true
        }
    }

    fun waitMillis(
        nowMillis: Long,
        ceiling: Long,
    ): Long =
        entries
            .asSequence()
            .filter { states[it.read] == SignalState.Scheduled }
            .mapNotNull { nextDue[it.read] }
            .map { it - nowMillis }
            .filter { it > 0 }
            .minOrNull()
            ?.coerceAtMost(ceiling) ?: ceiling

    fun scheduledSignals(): Set<Signal> =
        entries.filter { states[it.read] == SignalState.Scheduled }.mapNotNull { StandardSignals.signalOf(it.read) }.toSet()
}
