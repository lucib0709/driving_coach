package ro.drivingcoach.platform.recording

import ro.drivingcoach.core.domain.LaunchDenial

// D04 launch checks that must pass before the service is asked to promote itself.
// POST_NOTIFICATIONS is deliberately absent: its denial hides the notification but never blocks capture.
object LaunchChecks {
    fun evaluate(
        sdk: Int,
        ready: Boolean,
        parked: Boolean,
        bluetoothGranted: Boolean,
    ): LaunchDenial? =
        when {
            !ready -> LaunchDenial.NOT_READY
            !parked -> LaunchDenial.NOT_PARKED
            // connectedDevice needs a granted Bluetooth permission on 34+, and the adapter needs it from 31.
            sdk >= 31 && !bluetoothGranted -> LaunchDenial.BLUETOOTH_PERMISSION
            else -> null
        }
}
