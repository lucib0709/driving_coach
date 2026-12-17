package ro.drivingcoach.core.application

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripStore
import java.time.Instant

// Synthetic scripts for the coordinator tests. No real adapter, phone sensor or vehicle data is involved.
internal class FakeStore(
    private val failCheckpointAt: Int = Int.MAX_VALUE,
    private val failOpen: Boolean = false,
    private val failAppend: Boolean = false,
) : TripStore {
    override val checkpointIntervalMillis = 5_000L

    val opens = mutableListOf<String>()
    val checkpoints = mutableListOf<String>()
    val reattached = mutableListOf<Pair<String, String>>()
    val fusions = mutableListOf<Pair<String, FusionSummary>>()
    var failFusion = false
    val finishes = mutableListOf<Pair<String, TripOutcome>>()
    val rows = mutableListOf<Observation>()
    val events = mutableListOf<DrivingEvent>()
    private var writes = 0

    override suspend fun open(
        tripId: String,
        vehicleId: String,
        adapterId: String,
    ) {
        if (failOpen) throw IllegalStateException("storage unavailable")
        opens += tripId
    }

    override fun append(
        tripId: String,
        observation: Observation,
        events: List<DrivingEvent>,
    ) {
        if (failAppend) throw IllegalStateException("journal closed")
        rows += observation
        this.events += events
    }

    override suspend fun checkpoint(
        tripId: String,
        at: Tick,
    ) {
        writes++
        if (writes >= failCheckpointAt) throw IllegalStateException("disk full")
        checkpoints += tripId
    }

    override suspend fun startReconnectedSegment(
        tripId: String,
        capabilityRevision: String,
        at: Tick,
    ) {
        reattached += tripId to capabilityRevision
    }

    override suspend fun recordFusion(
        tripId: String,
        summary: FusionSummary,
    ) {
        check(!failFusion) { "store refused" }
        fusions += tripId to summary
    }

    override suspend fun finish(
        tripId: String,
        outcome: TripOutcome,
    ) {
        finishes += tripId to outcome
    }
}

internal class FakeLease(
    var current: Boolean = true,
) : OwnedLease {
    var releases = 0

    override fun isCurrent(): Boolean = current

    override suspend fun release() {
        releases++
        current = false
    }
}

internal class FixedClock : SessionClock {
    override fun elapsed(): Tick = Tick(1_000_000_000L)

    override fun utc(): Instant = Instant.EPOCH
}

internal fun ids(): () -> String {
    var n = 0
    return { "trip-${++n}" }
}

internal val neverEnding: Flow<Telemetry> = flow { awaitCancellation() }
internal val ends: Flow<Telemetry> = flow { }

internal fun speed(
    at: Long,
    value: Double = 50.0,
): Telemetry.Sample = Telemetry.Sample(Tick(at), Signal.SPEED, Origin.SYNTHETIC, Reading.Measured(value))

// Emits the given items without suspending, then waits. Models a source that is alive but quiet.
internal fun emitThenHang(vararg items: Telemetry): Flow<Telemetry> =
    flow {
        items.forEach { emit(it) }
        awaitCancellation()
    }

internal fun event(id: String): DrivingEvent = DrivingEvent(id, EventType.E01, 0, 1, 1.0, 50.0, 40.0, false, 1)

internal class ScriptedAnalysis(
    private val fail: Boolean = false,
    private val shadow: FusionSummary? = null,
) : SessionAnalysis {
    override fun fusion(): FusionSummary? = shadow

    val seen = mutableListOf<Observation>()
    var resets = 0

    override fun accept(observation: Observation): List<DrivingEvent> {
        if (fail) throw IllegalStateException("detector failure")
        seen += observation
        return listOf(event("e${seen.size}"))
    }

    override fun reset() {
        resets++
    }
}
