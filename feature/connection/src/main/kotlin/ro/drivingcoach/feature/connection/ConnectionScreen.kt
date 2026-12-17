package ro.drivingcoach.feature.connection

import android.os.SystemClock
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
import kotlinx.coroutines.delay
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
import ro.drivingcoach.core.domain.Tick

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
    var at by remember(frame) { mutableStateOf(Tick(SystemClock.elapsedRealtimeNanos())) }
    LaunchedEffect(frame, ended) {
        if (ended) return@LaunchedEffect
        val deadlines =
            frame.snapshot.evidence.values.mapNotNull { item ->
                item.lastValid?.nanos?.plus(item.freshnessNanos)
            }
        for (deadline in deadlines.distinct().sorted()) {
            val remaining = deadline - SystemClock.elapsedRealtimeNanos()
            if (remaining >= 0) delay(remaining / 1000000 + 1)
            at = Tick(SystemClock.elapsedRealtimeNanos())
        }
    }
    val ready = !ended && frame.protocol != null && frame.snapshot.permits(setOf(Signal.SPEED), at)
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
    frame.snapshot.throughputHz?.let { Text(stringResource(R.string.throughput, it)) }
    for ((signal, reported) in frame.readings) {
        val evidence = frame.snapshot.evidence[signal]
        val expired = !ended && evidence?.lastValid?.let { at.nanos - it.nanos > evidence.freshnessNanos } == true
        val reading = if (reported is Reading.Measured && expired) Reading.Missing(MissingReason.STALE) else reported
        val label =
            when (signal) {
                Signal.SPEED -> R.string.speed
                Signal.RPM -> R.string.rpm
                Signal.COOLANT -> R.string.coolant
                Signal.LOAD -> R.string.load
                Signal.PEDAL_D -> R.string.pedal_d
                Signal.PEDAL_E -> R.string.pedal_e
                Signal.PEDAL_F -> R.string.pedal_f
                Signal.THROTTLE -> R.string.throttle
                Signal.MAF -> R.string.maf
                Signal.MAP -> R.string.map
                Signal.FUEL_RATE -> R.string.fuel_rate
                Signal.INTAKE_TEMP -> R.string.intake_temp
                Signal.ECU_VOLTAGE -> R.string.ecu_voltage
                Signal.OIL_TEMP -> R.string.oil_temp
                Signal.SHORT_TRIM_B1 -> R.string.short_trim_b1
                Signal.LONG_TRIM_B1 -> R.string.long_trim_b1
                Signal.FUEL_LEVEL -> R.string.fuel_level
                Signal.LONGITUDINAL_ACCELERATION -> continue
            }
        val value =
            when (reading) {
                is Reading.Measured -> stringResource(R.string.value, reading.value, signal.unit)
                is Reading.Missing -> stringResource(reasonLabel(reading.reason))
            }
        val rate = frame.ratesHz[signal]?.takeUnless { expired }?.let { stringResource(R.string.hz, it) } ?: "—"
        Column {
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
            Text("$value   ·   $rate")
            evidence?.latencyNanos?.let { Text(stringResource(R.string.latency, it / 1000000), style = MaterialTheme.typography.bodySmall) }
            if (reading is Reading.Measured && evidence?.usable(at) != true) {
                Text(stringResource(R.string.low_rate), style = MaterialTheme.typography.bodySmall)
            }
        }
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

private fun reasonLabel(reason: MissingReason) =
    when (reason) {
        MissingReason.UNSUPPORTED -> R.string.unsupported
        MissingReason.INVALID -> R.string.invalid
        MissingReason.STALE -> R.string.stale
        MissingReason.TIMEOUT -> R.string.timeout
        MissingReason.TEMPORARY -> R.string.temporary
        MissingReason.NOT_APPLICABLE -> R.string.not_applicable
        MissingReason.UNKNOWN -> R.string.pending
        MissingReason.AMBIGUOUS -> R.string.ambiguous
    }
