package ro.drivingcoach.core.domain

// The recording source emits these in order, without dropping connection boundaries.
sealed interface RecordingLinkUpdate {
    data class Sample(
        val observation: Observation,
    ) : RecordingLinkUpdate

    data object Reconnecting : RecordingLinkUpdate

    data class Reattached(
        val capabilityRevision: String,
    ) : RecordingLinkUpdate
}
