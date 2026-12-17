package ro.drivingcoach

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.feature.trip.TripActions
import ro.drivingcoach.feature.trip.TripScreen
import ro.drivingcoach.feature.trip.TripUiState
import ro.drivingcoach.platform.recording.ServiceControl
import ro.drivingcoach.platform.recording.SessionFactory

// Permission launchers and settings intents belong to the app. The screen and the service never see them.
@Composable
fun TripHost(
    modifier: Modifier,
    graph: AppGraph,
    selection: GarageSelection?,
    factory: SessionFactory?,
    vehicle: String?,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun bluetooth() = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)

    fun notifications() = Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)
    var bluetoothGranted by remember { mutableStateOf(bluetooth()) }
    var notificationsGranted by remember { mutableStateOf(notifications()) }
    val askBluetooth =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bluetoothGranted = bluetooth() }
    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsGranted = notifications() }
    // Settings changes happen outside the app, so re-read grants whenever the screen returns.
    DisposableEffect(lifecycle) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    bluetoothGranted = bluetooth()
                    notificationsGranted = notifications()
                }
            }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val status by ServiceControl.status.collectAsState()
    val launch by ServiceControl.launch.collectAsState()
    val device by ServiceControl.device.collectAsState()
    var resume by remember(selection) { mutableStateOf<SessionFactory?>(null) }
    LaunchedEffect(graph, selection, status is RecordingStatus.Idle) {
        resume = null
        if (selection != null && status is RecordingStatus.Idle) {
            try {
                resume = graph.resumable(selection)?.let { graph.recording(selection, it) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                // Starting a fresh trip is still subject to the storage checks.
            }
        }
    }
    val actions =
        remember(context, factory, resume) {
            TripActions(
                start = { parked -> ServiceControl.start(context, parked, factory) },
                resume =
                    resume?.let { next ->
                        { parked ->
                            ServiceControl.start(context, parked, next)
                            Unit
                        }
                    },
                stop = { ServiceControl.stop() },
                dismiss = { ServiceControl.acknowledge() },
                allowBluetooth = { if (Build.VERSION.SDK_INT >= 31) askBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                allowNotifications = { if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                openSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
                    )
                },
            )
        }
    TripScreen(
        TripUiState(
            ServiceControl.configured && (factory != null || ServiceControl.ready),
            status,
            launch,
            device,
            bluetoothGranted,
            notificationsGranted,
            vehicle,
        ),
        actions,
        SystemClock::elapsedRealtimeNanos,
        modifier,
    )
}
