package ro.drivingcoach

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.LaunchState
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
    var precise by remember { mutableStateOf(granted(Manifest.permission.ACCESS_FINE_LOCATION)) }
    var location by remember(selection) { mutableStateOf(false) }
    var reconnect by remember(selection) { mutableStateOf(false) }
    var notificationsGranted by remember { mutableStateOf(notifications()) }
    val askBluetooth =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bluetoothGranted = bluetooth() }
    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsGranted = notifications() }
    val askLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            precise = granted(Manifest.permission.ACCESS_FINE_LOCATION)
            location = precise
        }
    // Settings changes happen outside the app, so re-read grants whenever the screen returns.
    DisposableEffect(lifecycle) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    bluetoothGranted = bluetooth()
                    notificationsGranted = notifications()
                    precise = granted(Manifest.permission.ACCESS_FINE_LOCATION)
                    if (!precise) location = false
                }
            }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val status by ServiceControl.status.collectAsState()
    val launch by ServiceControl.launch.collectAsState()
    val device by ServiceControl.device.collectAsState()
    var resume by remember(selection) { mutableStateOf<String?>(null) }
    LaunchedEffect(graph, selection, status is RecordingStatus.Idle) {
        resume = null
        if (selection != null && status is RecordingStatus.Idle) {
            try {
                resume = graph.resumable(selection)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                // Starting a fresh trip is still subject to the storage checks.
            }
        }
    }
    val actions =
        remember(context, factory, resume, location, precise, reconnect, selection) {
            TripActions(
                start = { parked ->
                    val located =
                        selection?.takeIf { factory != null && location && precise }?.let {
                            graph.recording(it, location = true, reconnect = reconnect)
                        }
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        val standard = if (reconnect && selection != null) graph.recording(selection, reconnect = true) else factory
                        ServiceControl.start(context, parked, standard, located)
                    }
                },
                resume =
                    resume?.let { next ->
                        { parked ->
                            if (selection != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                val located =
                                    if (location &&
                                        precise
                                    ) {
                                        graph.recording(selection, next, location = true, reconnect = reconnect)
                                    } else {
                                        null
                                    }
                                ServiceControl.start(context, parked, graph.recording(selection, next, reconnect = reconnect), located)
                            }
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
    LaunchedEffect(launch) {
        if (launch == LaunchState.Starting) {
            location = false
            reconnect = false
        }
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
        setupOptions = {
            if (factory != null) {
                Column {
                    Row {
                        Checkbox(checked = location && precise, onCheckedChange = { enabled ->
                            if (enabled && !precise) {
                                askLocation.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                )
                            } else {
                                location = enabled
                            }
                        })
                        Text(stringResource(R.string.trip_location))
                    }
                    Text(stringResource(R.string.trip_location_detail))
                    Row {
                        Checkbox(checked = reconnect, onCheckedChange = { reconnect = it })
                        Text(stringResource(R.string.trip_reconnect))
                    }
                    Text(stringResource(R.string.trip_reconnect_detail))
                }
            }
        },
    )
}
