package ro.drivingcoach.platform.recording

interface WakeLockPort {
    // Always timed. The platform releases the lock by itself when the timeout passes.
    fun acquire(timeoutMillis: Long)

    fun release()
}

// Watchdog for the optional partial lock. It renews only for a healthy owner with a fresh capture heartbeat, so a stalled
// or orphaned session loses the lock within one timeout. Every exit path ends in stop().
class WakeController(
    private val policy: WakePolicy,
    private val port: WakeLockPort,
    private val now: () -> Long,
) {
    var held = false
        private set

    // Set once the platform refuses the lock, for example when the permission is not declared. No further attempts.
    var unavailable = false
        private set

    private var acquiredAt = 0L

    fun start(healthy: Boolean) = tick(healthy)

    fun tick(healthy: Boolean) {
        if (!policy.enabled || unavailable) return
        val elapsed = now() - acquiredAt
        if (held && elapsed >= policy.timeoutMillis) {
            // The platform already dropped it. Release defensively and treat the lock as gone.
            held = false
            runCatching { port.release() }
        }
        if (!healthy) return
        if (!held || elapsed >= policy.renewAfterMillis) acquire()
    }

    private fun acquire() {
        try {
            port.acquire(policy.timeoutMillis)
            acquiredAt = now()
            held = true
        } catch (failure: SecurityException) {
            unavailable = true
            held = false
        }
    }

    fun stop() {
        if (held) runCatching { port.release() }
        held = false
    }
}
