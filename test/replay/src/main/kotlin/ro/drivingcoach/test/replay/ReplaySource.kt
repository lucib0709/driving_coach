package ro.drivingcoach.test.replay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import ro.drivingcoach.core.domain.CapabilitySnapshot
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.SessionStatus
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.VehicleTelemetrySource
import java.time.Instant

class VirtualClock : SessionClock {
    var now = Tick(0)
    var anchor: Instant = Instant.EPOCH

    override fun elapsed() = now

    override fun utc(): Instant = anchor.plusNanos(now.nanos)
}

class SyntheticIds : IdSource {
    private var sequence = 0

    override fun next() = "synthetic-${sequence++}"
}

class ReplaySource(
    private val timeline: List<Telemetry>,
    private val clock: VirtualClock,
) : VehicleTelemetrySource {
    init {
        require(timeline.filterIsInstance<Telemetry.Sample>().all { it.origin == Origin.SYNTHETIC })
    }

    private val current = MutableStateFlow<SessionStatus>(SessionStatus.Idle)
    override val status = current.asStateFlow()

    override suspend fun connect(
        vehicleId: String,
        adapterId: String,
    ): CapabilitySnapshot {
        check(current.value == SessionStatus.Idle)
        val snapshot = CapabilitySnapshot("synthetic-v1", Origin.SYNTHETIC, emptySet())
        current.value = SessionStatus.Ready(snapshot)
        return snapshot
    }

    override val samples =
        flow {
            check(current.value is SessionStatus.Ready)
            try {
                for (event in timeline) {
                    if (current.value !is SessionStatus.Ready) break
                    clock.now = maxOf(clock.now, event.at)
                    emit(event)
                }
            } finally {
                disconnect()
            }
        }

    override suspend fun disconnect() {
        current.value = SessionStatus.Idle
    }
}
