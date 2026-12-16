package ro.drivingcoach.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class CapabilitySnapshot(
    val revision: String,
    val origin: Origin,
    val verified: Set<Signal>,
)

sealed interface SessionStatus {
    data object Idle : SessionStatus

    data object Connecting : SessionStatus

    data class Ready(
        val capabilities: CapabilitySnapshot,
    ) : SessionStatus

    data class Degraded(
        val reason: MissingReason,
    ) : SessionStatus
}

interface TelemetrySource {
    val samples: Flow<Telemetry>
    val status: StateFlow<SessionStatus>

    suspend fun disconnect()
}

interface VehicleTelemetrySource : TelemetrySource {
    suspend fun connect(
        vehicleId: String,
        adapterId: String,
    ): CapabilitySnapshot
}

interface PhoneTelemetrySource : TelemetrySource {
    suspend fun start(useLocation: Boolean)
}
