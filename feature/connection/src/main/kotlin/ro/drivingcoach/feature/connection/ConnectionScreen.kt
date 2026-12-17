package ro.drivingcoach.feature.connection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ro.drivingcoach.core.application.ConnectVehicle
import ro.drivingcoach.core.application.ConnectionState
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.PairedAdapter
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal

@Composable
fun ConnectionScreen(
    service: ConnectVehicle,
    selection: GarageSelection,
    vehicle: String,
    scope: CoroutineScope,
    granted: Boolean,
    denied: Boolean,
    modifier: Modifier,
    request: () -> Unit,
    settings: () -> Unit,
    close: () -> Unit,
) {
    var devices by remember { mutableStateOf(emptyList<PairedAdapter>()) }
    var state by remember { mutableStateOf<ConnectionState?>(null) }
    var choice by remember { mutableStateOf<PairedAdapter?>(null) }
    var parked by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    LaunchedEffect(granted) {
        if (granted) {
            try {
                devices = service.paired()
                if (devices.isEmpty()) state = ConnectionState.Failed(LinkFailure.MISSING)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                state =
                    ConnectionState.Failed(
                        when (failure) {
                            is LinkException -> failure.reason
                            is SecurityException -> LinkFailure.PERMISSION
                            else -> LinkFailure.DISCONNECTED
                        },
                    )
            }
        }
    }
    Column(
        modifier.testTag("connection").verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.title), style = MaterialTheme.typography.headlineMedium)
        Text(vehicle, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.instructions))
        val current = state
        val selected = choice
        when {
            !granted -> {
                Text(stringResource(R.string.permission))
                if (!denied) {
                    Button(
                        onClick = request,
                        modifier = Modifier.testTag("request-access"),
                    ) { Text(stringResource(R.string.allow)) }
                }
            }
            current is ConnectionState.Failed -> Text(stringResource(message(current.reason)), color = MaterialTheme.colorScheme.error)
            current is ConnectionState.Ended -> {
                Text(stringResource(R.string.ended))
                Report(current.frame, ended = true)
            }
            current is ConnectionState.Connected -> Report(current.frame, ended = false)
            current is ConnectionState.Connecting -> Text(stringResource(R.string.connecting))
            else -> {
                for (device in devices) {
                    OutlinedButton(
                        onClick = {
                            choice = device
                            parked = false
                            consent = false
                        },
                        enabled = device.supported,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (device.supported) device.label else stringResource(R.string.unavailable, device.label))
                    }
                }
                if (selected != null) {
                    Text(selected.label, style = MaterialTheme.typography.titleMedium)
                    Confirmation(parked, R.string.parked) { parked = it }
                    Confirmation(consent, R.string.consent) { consent = it }
                    Button(enabled = parked, modifier = Modifier.testTag("connect"), onClick = {
                        if (state == null) {
                            state = ConnectionState.Connecting
                            scope.launch {
                                service.connect(selection, selected, parked, consent).collect { state = it }
                            }
                        }
                    }) { Text(stringResource(R.string.connect)) }
                }
            }
        }
        if (current == null || current is ConnectionState.Failed) {
            OutlinedButton(onClick = settings) { Text(stringResource(if (denied) R.string.permissions else R.string.settings)) }
        }
        OutlinedButton(onClick = close, modifier = Modifier.testTag("close-connection")) { Text(stringResource(R.string.close)) }
    }
}

@Composable
private fun Confirmation(
    checked: Boolean,
    label: Int,
    onCheck: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = onCheck)
        Text(stringResource(label))
    }
}

@Composable
private fun Report(
    frame: SetupFrame,
    ended: Boolean,
) {
    val ready =
        !ended && frame.protocol != null && Signal.SPEED in frame.snapshot.verified && frame.readings.values.none { it is Reading.Missing }
    Text(stringResource(if (ready) R.string.ready else R.string.limited), style = MaterialTheme.typography.titleLarge)
    Text(
        stringResource(
            when (frame.identity) {
                IdentityEvidence.MANUAL -> R.string.manual
                IdentityEvidence.UNAVAILABLE -> R.string.unknown
                IdentityEvidence.ENROLLED -> R.string.enrolled
                IdentityEvidence.MATCH -> R.string.match
                IdentityEvidence.MISMATCH -> R.string.wrong
            },
        ),
    )
    Text(stringResource(R.string.protocol, frame.protocol ?: "—"))
    for ((signal, reading) in frame.readings) {
        val label =
            when (signal) {
                Signal.SPEED -> R.string.speed
                Signal.RPM -> R.string.rpm
                Signal.COOLANT -> R.string.coolant
                Signal.LOAD -> R.string.load
                Signal.LONGITUDINAL_ACCELERATION -> continue
            }
        val value =
            when (reading) {
                is Reading.Measured -> stringResource(R.string.value, reading.value, signal.unit)
                is Reading.Missing ->
                    stringResource(
                        if (reading.reason ==
                            MissingReason.UNSUPPORTED
                        ) {
                            R.string.unsupported
                        } else {
                            R.string.invalid
                        },
                    )
            }
        val rate = frame.ratesHz[signal]?.let { stringResource(R.string.hz, it) } ?: "—"
        Text("${stringResource(label)}   $value   ·   $rate")
    }
    Text(stringResource(R.string.preview))
}

private fun message(reason: LinkFailure) =
    when (reason) {
        LinkFailure.PERMISSION -> R.string.permission
        LinkFailure.DISABLED -> R.string.disabled
        LinkFailure.NO_RADIO -> R.string.no_radio
        LinkFailure.MISSING -> R.string.missing
        LinkFailure.UNSUPPORTED -> R.string.instructions
        LinkFailure.TIMEOUT -> R.string.timeout
        LinkFailure.DISCONNECTED -> R.string.disconnected
        LinkFailure.BUSY -> R.string.busy
        LinkFailure.WRONG_CAR -> R.string.wrong
        LinkFailure.SELECTION -> R.string.selection
        LinkFailure.PROTOCOL -> R.string.bad_protocol
    }
