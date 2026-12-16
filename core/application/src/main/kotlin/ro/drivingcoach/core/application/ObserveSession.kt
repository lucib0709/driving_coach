package ro.drivingcoach.core.application

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.TelemetrySource
import ro.drivingcoach.core.domain.Tick

class ObserveSession(
    private val source: TelemetrySource,
) {
    val status = source.status

    fun ordered(): Flow<Telemetry> =
        flow {
            var last: Tick? = null
            source.samples.collect { event ->
                val previous = last
                if (previous != null && event.at < previous) {
                    emit(Telemetry.Gap(previous, GapReason.OUT_OF_ORDER, 1))
                } else {
                    last = event.at
                    emit(event)
                }
            }
        }
}

// Single-consumer bridge for callbacks that cannot suspend. Drain the gap even if input stops.
class SampleQueue(
    private val capacity: Int,
    private val clock: SessionClock,
) {
    init {
        require(capacity > 0)
    }

    private val pending = ArrayDeque<Telemetry.Sample>()
    private var dropped = 0L

    @Synchronized
    fun offer(sample: Telemetry.Sample) {
        if (pending.size == capacity || dropped > 0) {
            dropped++
        } else {
            pending.addLast(sample)
        }
    }

    @Synchronized
    fun poll(): Telemetry? {
        pending.removeFirstOrNull()?.let { return it }
        if (dropped == 0L) return null
        val gap = Telemetry.Gap(clock.elapsed(), GapReason.QUEUE_FULL, dropped)
        dropped = 0
        return gap
    }
}
