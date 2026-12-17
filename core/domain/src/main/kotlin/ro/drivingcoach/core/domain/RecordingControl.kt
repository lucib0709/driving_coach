package ro.drivingcoach.core.domain

import kotlinx.coroutines.flow.StateFlow

sealed interface StartResult {
    data class Started(
        val tripId: String,
    ) : StartResult

    data class Rejected(
        val reason: String,
    ) : StartResult
}

// The only surface the UI and the service layer use. Status is read-only and reports a live trip only while an owner exists.
// start is idempotent: repeated calls while a trip is live return the same trip and never add a second poller.
interface RecordingControl {
    val status: StateFlow<RecordingStatus>

    suspend fun start(): StartResult

    // Always honoured. Safe to call repeatedly or when nothing is recording.
    suspend fun stop()

    // The owner is being taken away by the platform, not by the user. Ends the trip as interrupted, never as completed.
    suspend fun interrupt(reason: String)
}

// Why a start did not produce a recording. A denial never leaves a recording state behind.
enum class LaunchDenial { NOT_READY, NOT_PARKED, BLUETOOTH_PERMISSION, PROMOTION_FAILED, REJECTED }

sealed interface LaunchState {
    data object Idle : LaunchState

    data object Starting : LaunchState

    data class Failed(
        val denial: LaunchDenial,
    ) : LaunchState
}

// Coarse phone condition for the recording screen. Null or false means unknown, never a measured good value.
data class DeviceHealth(
    val batteryPercent: Int?,
    val thermalSevere: Boolean,
) {
    init {
        require(batteryPercent == null || batteryPercent in 0..100)
    }

    val lowBattery: Boolean get() = batteryPercent != null && batteryPercent < LOW_BATTERY_PERCENT

    val degraded: Boolean get() = lowBattery || thermalSevere

    companion object {
        const val LOW_BATTERY_PERCENT = 15
        val UNKNOWN = DeviceHealth(null, false)
    }
}
