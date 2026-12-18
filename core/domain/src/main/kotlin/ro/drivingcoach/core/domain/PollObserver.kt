package ro.drivingcoach.core.domain

// A passive listener for standard reads the poll loop already performs. It cannot send anything and receives no raw bytes.
fun interface PollObserver {
    fun polled(
        request: StandardRead,
        reading: Reading,
        atMillis: Long,
        latencyMillis: Long,
    )
}
