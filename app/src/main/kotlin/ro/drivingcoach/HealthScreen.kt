package ro.drivingcoach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.core.domain.CapabilityReport
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Signal
import java.text.DateFormat
import java.util.Date

@Composable
internal fun HealthScreen(
    graph: AppGraph,
    vehicle: InstanceId,
    modifier: Modifier,
    back: () -> Unit,
) {
    var report by remember(vehicle) { mutableStateOf<CapabilityReport?>(null) }
    var loading by remember(vehicle) { mutableStateOf(true) }
    LaunchedEffect(graph, vehicle) {
        try {
            report = graph.health(vehicle)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            report = null
        } finally {
            loading = false
        }
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                stringResource(R.string.vehicle_health_title),
                Modifier.padding(top = 24.dp),
                style = MaterialTheme.typography.headlineLarge,
            )
        }
        val snapshot = report
        if (snapshot == null) {
            item { Panel { Text(stringResource(if (loading) R.string.history_loading else R.string.vehicle_health_unknown)) } }
        } else {
            item {
                Panel {
                    Text(
                        stringResource(
                            R.string.vehicle_health_last,
                            DateFormat.getDateTimeInstance().format(Date(snapshot.capturedUtcMillis)),
                        ),
                    )
                    snapshot.protocol?.let { Text(stringResource(R.string.vehicle_health_protocol, it)) }
                    Text(stringResource(R.string.vehicle_health_context))
                }
            }
            items(snapshot.signals.filter { it.signal in healthSignals }) { row ->
                val label =
                    when (row.signal) {
                        Signal.RPM -> R.string.health_rpm
                        Signal.COOLANT -> R.string.health_coolant
                        Signal.OIL_TEMP -> R.string.health_oil
                        Signal.LOAD -> R.string.health_load
                        else -> R.string.health_voltage
                    }
                val status =
                    when (row.reason) {
                        MissingReason.NOT_APPLICABLE -> R.string.health_na
                        MissingReason.UNSUPPORTED -> R.string.health_unsupported
                        MissingReason.STALE -> R.string.health_stale
                        null -> if (row.qualified) R.string.health_measured else R.string.health_low_rate
                        else -> R.string.vehicle_health_unknown
                    }
                itemPanel(label, status, row.observedHz)
            }
        }
        item { OutlinedButton(onClick = back) { Text(stringResource(android.R.string.cancel)) } }
    }
}

@Composable
private fun itemPanel(
    label: Int,
    status: Int,
    rate: Double?,
) {
    Panel {
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(status))
        rate?.let { Text(stringResource(R.string.health_rate, it)) }
    }
}

private val healthSignals = setOf(Signal.RPM, Signal.COOLANT, Signal.OIL_TEMP, Signal.LOAD, Signal.ECU_VOLTAGE)
