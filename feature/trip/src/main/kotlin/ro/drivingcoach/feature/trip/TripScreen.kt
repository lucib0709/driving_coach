package ro.drivingcoach.feature.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.core.designsystem.StatusBanner
import ro.drivingcoach.core.designsystem.StatusTone
import ro.drivingcoach.core.domain.DeviceHealth
import ro.drivingcoach.core.domain.LaunchDenial
import ro.drivingcoach.core.domain.LaunchState
import ro.drivingcoach.core.domain.MountState
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.SourceState
import ro.drivingcoach.core.domain.Tick

// Read-only view of the service plus three requests: start, stop and dismiss. It never touches capture directly.
data class TripUiState(
    val ready: Boolean,
    val status: RecordingStatus,
    val launch: LaunchState,
    val device: DeviceHealth,
    val bluetoothGranted: Boolean,
    val notificationsGranted: Boolean,
    val vehicle: String? = null,
)

class TripActions(
    val start: (Boolean) -> Unit,
    val stop: () -> Unit,
    val dismiss: () -> Unit,
    val allowBluetooth: () -> Unit,
    val allowNotifications: () -> Unit,
    val openSettings: () -> Unit,
    val resume: ((Boolean) -> Unit)? = null,
)

@Composable
fun TripScreen(
    state: TripUiState,
    actions: TripActions,
    nanos: () -> Long,
    modifier: Modifier = Modifier,
    checkpointLateNanos: Long = LATE_CHECKPOINT_NANOS,
    setupOptions: (@Composable () -> Unit)? = null,
) {
    val recording = state.status as? RecordingStatus.Recording
    var now by remember { mutableLongStateOf(nanos()) }
    LaunchedEffect(recording != null) {
        if (recording == null) return@LaunchedEffect
        while (true) {
            now = nanos()
            delay(1_000)
        }
    }
    // Held across rotation. Confirmation applies to this start only and clears once a trip is under way.
    var parked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.launch, recording) {
        if (state.launch == LaunchState.Starting || recording != null) parked = false
    }
    LazyColumn(modifier.testTag("trip"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text(
                stringResource(R.string.title),
                Modifier.padding(top = 24.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineLarge,
            )
        }
        when (val status = state.status) {
            is RecordingStatus.Recording -> recordingItems(state, status, Tick(now), actions, checkpointLateNanos)
            is RecordingStatus.Completed -> finishedItems(R.string.completed, null, actions)
            is RecordingStatus.Interrupted -> finishedItems(R.string.interrupted, StatusTone.WARNING, actions)
            RecordingStatus.Idle -> {
                if (state.ready && state.launch != LaunchState.Starting) setupOptions?.let { item { it() } }
                idleItems(state, actions, parked) { parked = it }
            }
        }
        if (!state.notificationsGranted && state.status !is RecordingStatus.Completed) {
            item {
                Panel(Modifier.testTag("trip-notifications")) {
                    Text(stringResource(R.string.notifications_off))
                    OutlinedButton(actions.allowNotifications, Modifier.testTag("trip-allow-notifications")) {
                        Text(stringResource(R.string.allow_notifications))
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.idleItems(
    state: TripUiState,
    actions: TripActions,
    parked: Boolean,
    setParked: (Boolean) -> Unit,
) {
    if (!state.ready) {
        item { Panel(Modifier.testTag("trip-unavailable")) { Text(stringResource(R.string.unavailable)) } }
        return
    }
    val starting = state.launch == LaunchState.Starting
    item {
        Panel {
            state.vehicle?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            Text(stringResource(R.string.idle_intro))
            Text(stringResource(R.string.mount_instructions))
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("trip-parked")
                    .toggleable(parked, enabled = !starting, role = Role.Checkbox, onValueChange = setParked),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked = parked, onCheckedChange = null)
                Text(stringResource(R.string.parked), Modifier.padding(top = 12.dp))
            }
        }
    }
    item {
        Button({ actions.start(parked) }, Modifier.fillMaxWidth().testTag("trip-start"), enabled = !starting) {
            Text(stringResource(if (starting) R.string.starting else R.string.start))
        }
    }
    actions.resume?.let { resume ->
        item {
            OutlinedButton({ resume(parked) }, Modifier.fillMaxWidth(), enabled = parked && !starting) {
                Text(stringResource(R.string.resume_interrupted))
            }
        }
    }
    val failure = (state.launch as? LaunchState.Failed)?.denial
    if (failure != null) {
        item {
            Panel(Modifier.testTag("trip-failure")) {
                val message =
                    when (failure) {
                        LaunchDenial.NOT_PARKED -> R.string.need_parked
                        LaunchDenial.BLUETOOTH_PERMISSION -> R.string.need_bluetooth
                        LaunchDenial.PROMOTION_FAILED -> R.string.promotion_failed
                        LaunchDenial.NOT_READY, LaunchDenial.REJECTED -> R.string.not_started
                    }
                Text(stringResource(message))
                if (failure == LaunchDenial.BLUETOOTH_PERMISSION) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(actions.allowBluetooth, Modifier.testTag("trip-allow-bluetooth")) {
                            Text(stringResource(R.string.allow_bluetooth))
                        }
                        OutlinedButton(actions.openSettings) { Text(stringResource(R.string.app_settings)) }
                    }
                }
            }
        }
    }
}

// While recording, only glanceable status and Stop are interactive. Details are read-only text.
private fun androidx.compose.foundation.lazy.LazyListScope.recordingItems(
    state: TripUiState,
    status: RecordingStatus.Recording,
    now: Tick,
    actions: TripActions,
    lateNanos: Long,
) {
    item {
        StatusBanner(
            stringResource(R.string.recording),
            status.elapsedNanos(now)?.let { stringResource(R.string.elapsed, elapsed(it)) },
            Modifier.testTag("trip-status"),
        )
    }
    item {
        Panel(Modifier.testTag("trip-health")) {
            val total = status.sources.size.coerceAtLeast(status.liveSources.size)
            Text(stringResource(R.string.sources, status.liveSources.size, total), style = MaterialTheme.typography.titleMedium)
            for ((name, quality) in status.sources) {
                val label =
                    stringResource(
                        when (quality.state) {
                            SourceState.LIVE -> R.string.source_live
                            SourceState.LOST -> R.string.source_lost
                            SourceState.RECONNECTING -> R.string.source_reconnecting
                        },
                    )
                Text(stringResource(R.string.source_line, name, label, quality.samples, quality.gaps))
            }
            status.mountState?.let { mount ->
                val label =
                    when (mount) {
                        MountState.PARKED_WINDOW -> R.string.mount_waiting
                        MountState.STRAIGHT_MOVEMENT -> R.string.mount_aligning
                        MountState.ESTIMATED -> R.string.mount_estimate
                        MountState.INVALIDATED -> R.string.mount_interrupted
                    }
                Text(stringResource(label))
            }
            if (status.degraded) Text(stringResource(R.string.degraded))
            if (state.device.lowBattery) Text(stringResource(R.string.device_battery))
            if (state.device.thermalSevere) Text(stringResource(R.string.device_thermal))
            if ((status.checkpointAgeNanos(now) ?: 0L) > lateNanos) Text(stringResource(R.string.checkpoint_late))
        }
    }
    item {
        Button(actions.stop, Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).testTag("trip-stop")) {
            Text(stringResource(R.string.stop))
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.finishedItems(
    message: Int,
    tone: StatusTone?,
    actions: TripActions,
) {
    item { StatusBanner(stringResource(message), null, Modifier.testTag("trip-summary"), tone ?: StatusTone.NORMAL) }
    item { Panel { Text(stringResource(R.string.drain_hint), Modifier.testTag("trip-drain")) } }
    item { Button(actions.dismiss, Modifier.fillMaxWidth().testTag("trip-dismiss")) { Text(stringResource(R.string.dismiss)) } }
}

internal fun elapsed(nanos: Long): String {
    val seconds = nanos / 1_000_000_000L
    val hours = seconds / 3600
    val rest = seconds % 3600
    return if (hours > 0) "%d:%02d:%02d".format(hours, rest / 60, rest % 60) else "%02d:%02d".format(rest / 60, rest % 60)
}

const val LATE_CHECKPOINT_NANOS = 15_000_000_000L
