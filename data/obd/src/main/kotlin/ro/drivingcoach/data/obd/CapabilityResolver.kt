package ro.drivingcoach.data.obd

import ro.drivingcoach.core.domain.CapabilitySnapshot
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.SignalEvidence
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import java.util.UUID

// Per connection. Rates use consecutive valid arrivals only and reset at gaps.
internal class CapabilityResolver(
    private val policy: LinkPolicy,
    private val bitmap: BitmapDiscovery,
    private val electric: Boolean,
    private val origin: Origin,
    private val firmware: String?,
) {
    private val received = mutableMapOf<Signal, ArrayDeque<Long>>()
    private val completions = ArrayDeque<Long>()
    private val values = mutableMapOf<Signal, Reading>()
    private val latency = mutableMapOf<Signal, Long>()
    private val lastValid = mutableMapOf<Signal, Tick>()
    private var previous: Map<Signal, Pair<MissingReason?, Boolean>>? = null
    private var revision = UUID.randomUUID().toString()

    private fun ArrayDeque<Long>.record(at: Long) {
        addLast(at)
        if (size > policy.rateWindow) removeFirst()
    }

    private fun ArrayDeque<Long>.hz(): Double? = if (size < 2 || last() <= first()) null else (size - 1) * 1e9 / (last() - first())

    private fun freshness(entry: PollEntry) =
        if (entry.read.signal == Signal.SPEED) policy.speedMaxGapNanos else entry.intervalMillis * policy.staleIntervals * 1000000L

    fun frame(
        protocol: String?,
        identity: IdentityEvidence,
        at: Tick,
        latest: Observation?,
    ): SetupFrame {
        val sample = latest?.telemetry as? Telemetry.Sample
        if (sample != null) {
            if (sample.reading != Reading.Missing(MissingReason.TIMEOUT)) completions.record(at.nanos)
            val signal = sample.signal
            val window = received.getOrPut(signal) { ArrayDeque() }
            val gap = freshness(policy.entries.single { it.read.signal == signal })
            latency[signal] = at.nanos - checkNotNull(latest.sent).nanos
            val reading =
                if (sample.reading is Reading.Measured && latency.getValue(signal) > gap) {
                    Reading.Missing(MissingReason.STALE)
                } else {
                    sample.reading
                }
            values[signal] = reading
            if (reading is Reading.Measured) {
                if (window.isNotEmpty() && at.nanos - window.last() > gap) window.clear()
                window.record(at.nanos)
                lastValid[signal] = at
            } else {
                window.clear()
            }
        }
        val readings = mutableMapOf<Signal, Reading>()
        val evidence = mutableMapOf<Signal, SignalEvidence>()
        for (entry in policy.entries) {
            val signal = checkNotNull(entry.read.signal)
            val last = lastValid[signal]
            val maxAge = freshness(entry)
            val unavailable =
                if (StandardSignals.applicable(
                        entry.read,
                        electric,
                    )
                ) {
                    bitmap.unavailable(entry.read)
                } else {
                    MissingReason.NOT_APPLICABLE
                }
            val value = values[signal] ?: Reading.Missing(unavailable ?: MissingReason.UNKNOWN)
            val current =
                if (value is Reading.Measured && last != null && at.nanos - last.nanos > maxAge) {
                    Reading.Missing(MissingReason.STALE)
                } else {
                    value
                }
            readings[signal] = current
            val hz = if (current is Reading.Measured) received[signal]?.hz() else null
            val responders = bitmap.responders(entry.read).mapTo(sortedSetOf()) { it?.let { key -> "ecu-$key" } ?: "anonymous" }
            val minimum = if (signal == Signal.SPEED) policy.speedMinHz else 1000.0 / entry.intervalMillis
            evidence[signal] = SignalEvidence(responders, (current as? Reading.Missing)?.reason, last, maxAge, latency[signal], hz, minimum)
        }
        val state = evidence.mapValues { (_, item) -> item.reason to item.usable(at) }
        if (previous != state) revision = UUID.randomUUID().toString()
        previous = state
        val verified = evidence.filterValues { it.reason == null }.keys.toSet()
        val snapshot = CapabilitySnapshot(revision, origin, verified, evidence, at, completions.hz(), StandardSignals.VERSION, firmware)
        val rates = evidence.mapNotNull { (signal, item) -> item.hz?.let { signal to it } }.toMap()
        val observation =
            if (sample != null) {
                latest.copy(
                    telemetry = sample.copy(reading = readings.getValue(sample.signal)),
                    quality = if (snapshot.permits(setOf(sample.signal), at)) "qualified" else "limited",
                )
            } else {
                null
            }
        return SetupFrame(snapshot, protocol, identity, readings, rates, observation)
    }
}
