package ro.drivingcoach.platform.recording

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import ro.drivingcoach.core.domain.DeviceHealth
import ro.drivingcoach.core.domain.LaunchDenial
import ro.drivingcoach.core.domain.LaunchState
import ro.drivingcoach.core.domain.RecordingControl
import ro.drivingcoach.core.domain.RecordingStatus
import java.util.UUID

// Built by the composition root. The service owns the scope it receives and nothing outlives it.
fun interface SessionFactory {
    suspend fun create(scope: CoroutineScope): RecordingControl
}

internal data class StartRequest(
    val standard: SessionFactory,
    val withLocation: SessionFactory?,
)

// The only door between the UI and the service. The UI reads state and requests start or stop. It never touches capture.
// Status reports a live trip only while a service session exists, and it falls back to Interrupted if that owner vanishes.
object ServiceControl {
    private val lock = Any()
    private val state = MutableStateFlow<RecordingStatus>(RecordingStatus.Idle)
    private val launching = MutableStateFlow<LaunchState>(LaunchState.Idle)
    private val health = MutableStateFlow(DeviceHealth.UNKNOWN)

    private var factory: SessionFactory? = null
    private var config: RecordingConfig? = null
    private var requestedFactory: StartRequest? = null
    private var token: String? = null
    private var stopper: (() -> Unit)? = null

    val status: StateFlow<RecordingStatus> = state
    val launch: StateFlow<LaunchState> = launching
    val device: StateFlow<DeviceHealth> = health

    // Null factory means live recording is not available in this build. Starting is then refused before any promotion.
    fun install(
        sessions: SessionFactory?,
        settings: RecordingConfig?,
    ) = synchronized(lock) {
        factory = sessions
        config = settings
    }

    val configured: Boolean get() = synchronized(lock) { config != null }

    val ready: Boolean get() = synchronized(lock) { factory != null && config != null }

    // Called from a visible, resumed screen after the user confirmed the car is parked. Repeated calls while a start or a
    // trip is in progress return the current state and never send a second intent.
    fun start(
        context: Context,
        parked: Boolean,
        sessions: SessionFactory? = null,
        withLocation: SessionFactory? = null,
    ): LaunchState =
        synchronized(lock) {
            if (launching.value == LaunchState.Starting || state.value is RecordingStatus.Recording) return launching.value
            val granted =
                Build.VERSION.SDK_INT < 31 ||
                    context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            val requested = sessions ?: factory
            val denial = LaunchChecks.evaluate(Build.VERSION.SDK_INT, requested != null && config != null, parked, granted)
            if (denial != null) return LaunchState.Failed(denial).also { launching.value = it }
            val fresh = UUID.randomUUID().toString()
            requestedFactory = StartRequest(requireNotNull(requested), withLocation)
            token = fresh
            state.value = RecordingStatus.Idle
            launching.value = LaunchState.Starting
            try {
                val intent =
                    Intent(context.applicationContext, RecordingForegroundService::class.java)
                        .setAction(RecordingForegroundService.ACTION_START)
                        .putExtra(RecordingForegroundService.EXTRA_TOKEN, fresh)
                context.applicationContext.startForegroundService(intent)
            } catch (failure: Exception) {
                token = null
                requestedFactory = null
                launching.value = LaunchState.Failed(LaunchDenial.PROMOTION_FAILED)
            }
            launching.value
        }

    // Always honoured. Safe with nothing running.
    fun stop() {
        val request = synchronized(lock) { stopper }
        request?.invoke()
    }

    // Clears a finished trip summary or a failed start once the user has seen it.
    fun acknowledge() =
        synchronized(lock) {
            if (state.value !is RecordingStatus.Recording && launching.value != LaunchState.Starting) {
                state.value = RecordingStatus.Idle
                launching.value = LaunchState.Idle
            }
        }

    internal fun settings(): RecordingConfig? = synchronized(lock) { config }

    internal fun sessions(): StartRequest? =
        synchronized(lock) {
            requestedFactory.also { requestedFactory = null }
        }

    // A start intent is honoured once, and only if this process issued it.
    internal fun claim(candidate: String?): Boolean =
        synchronized(lock) {
            (candidate != null && candidate == token).also { if (it) token = null }
        }

    internal fun attach(request: () -> Unit) = synchronized(lock) { stopper = request }

    internal fun publish(status: RecordingStatus) =
        synchronized(lock) {
            state.value = status
            if (status is RecordingStatus.Recording) launching.value = LaunchState.Idle
        }

    internal fun publish(device: DeviceHealth) {
        health.value = device
    }

    internal fun fail(denial: LaunchDenial) =
        synchronized(lock) {
            token = null
            requestedFactory = null
            state.value = RecordingStatus.Idle
            launching.value = LaunchState.Failed(denial)
        }

    // The owner is gone. A trip that was still shown as recording is no longer being captured.
    internal fun ended(reason: String) =
        synchronized(lock) {
            stopper = null
            token = null
            requestedFactory = null
            val current = state.value
            if (current is RecordingStatus.Recording) state.value = RecordingStatus.Interrupted(current.tripId, reason)
            if (launching.value == LaunchState.Starting) launching.value = LaunchState.Failed(LaunchDenial.REJECTED)
        }
}
