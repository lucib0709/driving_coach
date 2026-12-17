package ro.drivingcoach.platform.recording

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ro.drivingcoach.core.domain.DeviceHealth
import ro.drivingcoach.core.domain.LaunchDenial
import ro.drivingcoach.core.domain.RecordingControl
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.StartResult
import ro.drivingcoach.core.domain.Tick

// Owns capture for the life of one trip. The Activity only reads status and asks for start or stop, so rotation, Home and
// lock never reach the coordinator. Not sticky: after process death nothing restarts, and the journal is reconciled at launch.
class RecordingForegroundService : Service() {
    private class Session(
        val scope: CoroutineScope,
        val startedWallMillis: Long,
        val token: String,
    ) {
        @Volatile var control: RecordingControl? = null
        var wake: WakeController? = null
        var jobs = mutableListOf<Job>()
    }

    private var session: Session? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_START -> begin(intent, startId)
            ACTION_STOP -> {
                val owner = session
                if (owner == null) {
                    stopSelf(startId)
                } else if (intent.getStringExtra(EXTRA_TOKEN) == owner.token) {
                    ServiceControl.stop()
                }
            }
            else -> if (session == null) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun begin(
        intent: Intent,
        startId: Int,
    ) {
        // startForegroundService promises a prompt promotion, so promote first and judge the request afterwards.
        val token = intent.getStringExtra(EXTRA_TOKEN)
        val valid = ServiceControl.claim(token)
        if (!valid && session != null) return
        val request = if (valid) ServiceControl.sessions() else null
        val locate = request?.withLocation
        val locationEnabled =
            locate != null &&
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                promote(token, location = true)
        val promoted = locationEnabled || promote(token, location = false)
        if (!promoted) {
            if (valid) ServiceControl.fail(LaunchDenial.PROMOTION_FAILED)
            stopSelf(startId)
            return
        }
        val config = ServiceControl.settings()
        val factory = if (locationEnabled) locate else request?.standard
        if (!valid || session != null || config == null || factory == null) {
            if (valid && (config == null || factory == null)) ServiceControl.fail(LaunchDenial.NOT_READY)
            if (session == null) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val live = Session(scope, System.currentTimeMillis(), requireNotNull(token))
        session = live
        ServiceControl.attach {
            scope.launch {
                val control = live.control
                if (control?.status?.value is RecordingStatus.Recording) control.stop() else finish(live)
            }
        }
        scope.launch {
            val control =
                try {
                    factory.create(scope)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    ServiceControl.fail(LaunchDenial.REJECTED)
                    finish(live)
                    return@launch
                }
            live.control = control
            live.jobs += launch { mirror(live, control) }
            live.jobs += launch { housekeeping(live, control, config) }
            when (control.start()) {
                is StartResult.Started -> Unit
                is StartResult.Rejected -> {
                    ServiceControl.fail(LaunchDenial.REJECTED)
                    finish(live)
                }
            }
        }
    }

    // Promotion is the only point where the platform can refuse. Nothing claims capture before it succeeds.
    private fun promote(
        token: String?,
        location: Boolean,
    ): Boolean =
        try {
            val notification = RecordingNotification.build(this, RecordingStatus.Idle, System.currentTimeMillis(), token)
            if (Build.VERSION.SDK_INT >= 29) {
                val types =
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                        (if (location) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
                startForeground(RecordingNotification.ID, notification, types)
            } else {
                startForeground(RecordingNotification.ID, notification)
            }
            true
        } catch (failure: Exception) {
            false
        }

    private suspend fun mirror(
        live: Session,
        control: RecordingControl,
    ) {
        control.status.collect { status ->
            // Idle is the coordinator's initial value. Publishing it would hide the Starting state.
            if (status != RecordingStatus.Idle) ServiceControl.publish(status)
            if (status is RecordingStatus.Recording) notify(live, status)
            if (status is RecordingStatus.Completed || status is RecordingStatus.Interrupted) finish(live)
        }
    }

    // One loop for the wake watchdog, device condition and notification refresh. It never touches capture.
    private suspend fun housekeeping(
        live: Session,
        control: RecordingControl,
        config: RecordingConfig,
    ) {
        val wake = WakeController(config.wake, PlatformWake(this), SystemClock::elapsedRealtime)
        live.wake = wake
        val healthy = {
            val status = control.status.value
            status is RecordingStatus.Recording &&
                status
                    .checkpointAgeNanos(
                        Tick(SystemClock.elapsedRealtimeNanos()),
                    )?.let { it <= config.heartbeatMaxAgeMillis * 1_000_000 } ==
                true
        }
        var nextRefresh = 0L
        while (true) {
            if (Build.VERSION.SDK_INT >= 31 &&
                control.status.value is RecordingStatus.Recording &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) {
                control.interrupt("Bluetooth permission revoked")
                return
            }
            wake.tick(healthy())
            val now = SystemClock.elapsedRealtime()
            if (now >= nextRefresh) {
                ServiceControl.publish(readDevice(this))
                (control.status.value as? RecordingStatus.Recording)?.let { notify(live, it) }
                nextRefresh = now + config.refreshMillis
            }
            delay(minOf(config.wake.tickMillis, config.refreshMillis))
        }
    }

    private fun notify(
        live: Session,
        status: RecordingStatus,
    ) {
        if (session !== live) return
        getSystemService(NotificationManager::class.java)
            .notify(RecordingNotification.ID, RecordingNotification.build(this, status, live.startedWallMillis, live.token))
    }

    // Single teardown. Idempotent, and every exit path (stop, error, rejection) ends here or in abandon.
    private fun finish(live: Session) {
        if (session !== live) return
        session = null
        live.wake?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        ServiceControl.ended("session ended")
        live.scope.cancel()
        stopSelf()
    }

    // The platform ended the service or the user removed it. Finalize the trip outside this component's lifetime.
    override fun onDestroy() {
        val live = session ?: return super.onDestroy()
        session = null
        live.wake?.stop()
        if (live.control?.status?.value !is RecordingStatus.Recording) live.scope.cancel()
        detached.launch {
            withContext(NonCancellable) {
                val control = live.control
                withTimeoutOrNull(ABANDON_MILLIS) { control?.interrupt("service destroyed") }
                control?.status?.value?.let { if (it != RecordingStatus.Idle) ServiceControl.publish(it) }
                live.scope.cancel()
                ServiceControl.ended("service destroyed")
            }
        }
        super.onDestroy()
    }

    internal companion object {
        private val detached = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private const val ABANDON_MILLIS = 5_000L
        const val ACTION_START = "ro.drivingcoach.platform.recording.START"
        const val ACTION_STOP = "ro.drivingcoach.platform.recording.STOP"
        const val EXTRA_TOKEN = "token"
    }
}

private class PlatformWake(
    context: Context,
) : WakeLockPort {
    // A static, non-identifying tag. The lock is never reference counted and always carries a timeout.
    private val lock =
        context
            .getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "drivingcoach:capture")
            .apply { setReferenceCounted(false) }

    override fun acquire(timeoutMillis: Long) = lock.acquire(timeoutMillis)

    override fun release() {
        if (lock.isHeld) lock.release()
    }
}

private fun readDevice(context: Context): DeviceHealth {
    val battery = context.getSystemService(BatteryManager::class.java)
    val percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
    val severe =
        Build.VERSION.SDK_INT >= 29 &&
            context.getSystemService(PowerManager::class.java).currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
    return DeviceHealth(percent, severe)
}
