package ro.drivingcoach

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.application.EraseOutcome
import ro.drivingcoach.core.application.TripExport
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.core.domain.GarageVehicleView
import java.io.IOException

private enum class Kind(
    val mime: String,
    val file: String,
) {
    JSON("application/json", "driving-coach-trips.json"),
    CSV("text/csv", "driving-coach-trips.csv"),
}

// Scoped export and erase of local trip data. Exports hold no identifiers or locations; erase stops short while a trip records.
@Composable
internal fun DataSettings(
    graph: AppGraph,
    enabled: Boolean,
    vehicles: List<GarageVehicleView> = emptyList(),
    onVehiclesChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<TripExport.Preview?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf(Kind.JSON) }
    var confirmErase by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var confirmVehicle by remember { mutableStateOf<GarageVehicleView?>(null) }
    LaunchedEffect(graph, enabled) {
        // Finishes the removal of a vehicle's local fingerprint if an earlier run stopped part way. Not while a trip records.
        if (enabled) {
            try {
                graph.sweepIdentities()
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                // Best effort. The next visit tries again.
            }
        }
    }
    LaunchedEffect(graph, refresh, enabled) {
        preview =
            try {
                TripExport.preview(graph.history.all())
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
    }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
            val kind = pending
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                busy = true
                val ok =
                    try {
                        val rows = graph.history.all()
                        val text =
                            when (kind) {
                                Kind.JSON -> TripExport.json(rows, System.currentTimeMillis())
                                Kind.CSV -> TripExport.csv(rows)
                            }
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
                        }
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    } catch (_: Exception) {
                        false
                    }
                message = if (ok) R.string.data_exported else R.string.data_export_failed
                busy = false
            }
        }
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.data_title))
            Text(stringResource(R.string.data_scope))
            val shown = preview
            if (shown == null) {
                Text(stringResource(R.string.history_error))
            } else {
                Text(
                    stringResource(R.string.data_preview, shown.trips, shown.completed, shown.interrupted, shown.vehicles),
                    Modifier.testTag("data-preview"),
                )
            }
            val any = (preview?.trips ?: 0) > 0
            Kind.entries.forEach { kind ->
                OutlinedButton(
                    onClick = {
                        pending = kind
                        picker.launch(kind.file)
                    },
                    enabled = any && !busy,
                    modifier = Modifier.testTag("data-export-${kind.name.lowercase()}"),
                ) { Text(stringResource(if (kind == Kind.JSON) R.string.data_export_json else R.string.data_export_csv)) }
            }
            OutlinedButton(
                onClick = { confirmErase = true },
                enabled = enabled && !busy,
                modifier = Modifier.testTag("data-erase"),
            ) { Text(stringResource(R.string.data_erase)) }
            if (vehicles.isNotEmpty()) {
                Text(stringResource(R.string.data_vehicle_scope))
                vehicles.forEach { car ->
                    OutlinedButton(
                        onClick = { confirmVehicle = car },
                        enabled = enabled && !busy,
                        modifier = Modifier.testTag("data-erase-vehicle-${car.id.value}"),
                    ) { Text(stringResource(R.string.data_erase_vehicle, car.nickname ?: car.catalogId)) }
                }
            }
            message?.let { Text(stringResource(it), Modifier.testTag("data-message")) }
        }
    }
    confirmVehicle?.let { car ->
        AlertDialog(
            onDismissRequest = { confirmVehicle = null },
            title = { Text(stringResource(R.string.data_erase_vehicle_title, car.nickname ?: car.catalogId)) },
            text = { Text(stringResource(R.string.data_erase_vehicle_detail)) },
            confirmButton = {
                TextButton(
                    enabled = enabled && !busy,
                    onClick = {
                        confirmVehicle = null
                        scope.launch {
                            busy = true
                            message =
                                when (graph.vehicleEraser().erase(car.id)) {
                                    EraseOutcome.DONE -> R.string.data_vehicle_erased
                                    EraseOutcome.REFUSED_RECORDING -> R.string.data_erase_recording
                                    EraseOutcome.FAILED -> R.string.data_erase_failed
                                }
                            refresh++
                            onVehiclesChanged()
                            busy = false
                        }
                    },
                    modifier = Modifier.testTag("data-erase-vehicle-confirm"),
                ) { Text(stringResource(R.string.data_erase)) }
            },
            dismissButton = { TextButton(onClick = { confirmVehicle = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text(stringResource(R.string.data_erase_title)) },
            text = { Text(stringResource(R.string.data_erase_detail)) },
            confirmButton = {
                TextButton(
                    enabled = enabled && !busy,
                    onClick = {
                        confirmErase = false
                        scope.launch {
                            busy = true
                            message =
                                when (graph.eraser().eraseTrips()) {
                                    EraseOutcome.DONE -> R.string.data_erased
                                    EraseOutcome.REFUSED_RECORDING -> R.string.data_erase_recording
                                    EraseOutcome.FAILED -> R.string.data_erase_failed
                                }
                            refresh++
                            busy = false
                        }
                    },
                    modifier = Modifier.testTag("data-erase-confirm"),
                ) { Text(stringResource(R.string.data_erase)) }
            },
            dismissButton = { TextButton(onClick = { confirmErase = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
