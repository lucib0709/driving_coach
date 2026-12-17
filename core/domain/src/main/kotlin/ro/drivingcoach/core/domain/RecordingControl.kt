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
}
