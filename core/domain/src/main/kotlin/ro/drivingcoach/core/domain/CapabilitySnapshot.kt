package ro.drivingcoach.core.domain

// Null reason means a valid measurement. Advertised support alone never satisfies a feature gate.
data class SignalEvidence(
    val responders: Set<String>,
    val reason: MissingReason?,
    val lastValid: Tick?,
    val freshnessNanos: Long,
    val latencyNanos: Long?,
    val hz: Double?,
    val minimumHz: Double,
) {
    fun usable(now: Tick): Boolean {
        val tick = lastValid ?: return false
        return reason == null &&
            responders.size == 1 &&
            minimumHz.isFinite() &&
            minimumHz > 0 &&
            now.nanos - tick.nanos in 0..freshnessNanos &&
            latencyNanos != null &&
            latencyNanos in 0..freshnessNanos &&
            hz != null &&
            hz.isFinite() &&
            hz >= minimumHz
    }
}

data class CapabilitySnapshot(
    val revision: String,
    val origin: Origin,
    val verified: Set<Signal>,
    val evidence: Map<Signal, SignalEvidence> = emptyMap(),
    val observedAt: Tick? = null,
    val throughputHz: Double? = null,
    val decoder: String? = null,
    val firmwareDigest: String? = null,
) {
    fun permits(
        required: Set<Signal>,
        now: Tick,
    ): Boolean =
        required.isNotEmpty() &&
            required.all { it in verified && evidence[it]?.usable(now) == true }
}

interface CapabilityHistory {
    suspend fun record(
        selection: GarageSelection,
        vehicle: VehicleInstance,
        frame: SetupFrame,
        utcMillis: Long,
    )
}

data class CapabilityReport(
    val capturedUtcMillis: Long,
    val protocol: String?,
    val deliveredHz: Double?,
    val signals: List<CapabilityReportSignal>,
)

data class CapabilityReportSignal(
    val signal: Signal,
    val reason: MissingReason?,
    val qualified: Boolean,
    val observedHz: Double?,
    val latencyNanos: Long?,
)
