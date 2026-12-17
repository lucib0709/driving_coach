package ro.drivingcoach

import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.core.domain.TripHistory
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.text.DateFormat
import java.util.Date

@Composable
internal fun HistoryScreen(
    history: TripHistory,
    vehicles: Map<String, String>,
    modifier: Modifier,
) {
    var rows by remember { mutableStateOf<List<TripSummary>?>(null) }
    var budget by remember { mutableIntStateOf(20) }
    var refresh by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf<TripSummary?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var export by remember { mutableStateOf<TripSummary?>(null) }
    val exporter =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val summary = export
            export = null
            val document = result.data?.data
            if (document != null && summary != null) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val documentId = DocumentsContract.getDocumentId(document)
                            require(
                                document.scheme == "content" &&
                                    document.authority == "com.android.externalstorage.documents" &&
                                    documentId.startsWith("primary:"),
                            )
                            val output = requireNotNull(context.contentResolver.openOutputStream(document, "wt"))
                            output.bufferedWriter().use { writer ->
                                writer.appendLine("start_utc,outcome,observed_seconds,covered_meters,event_count")
                                writer.appendLine(
                                    listOf(
                                        java.time.Instant.ofEpochMilli(summary.startUtc),
                                        summary.outcome.name,
                                        summary.observedNanos?.div(1e9),
                                        summary.distanceMeters,
                                        summary.eventCount,
                                    ).joinToString(",") { it?.toString().orEmpty() },
                                )
                            }
                        }
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        error = true
                    }
                }
            }
        }
    LaunchedEffect(history, refresh, budget) {
        try {
            rows = history.recent(Long.MAX_VALUE, budget)
            error = false
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            error = true
        }
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.history), Modifier.padding(top = 24.dp), style = MaterialTheme.typography.headlineLarge) }
        val summaries = rows
        if (error) item { Text(stringResource(R.string.history_error)) }
        if (summaries == null) {
            if (!error) item { Text(stringResource(R.string.history_loading)) }
        } else if (summaries.isEmpty()) {
            item { Panel { Text(stringResource(R.string.no_history)) } }
        } else {
            items(summaries, key = { it.id }) { row ->
                Panel {
                    Text(DateFormat.getDateTimeInstance().format(Date(row.startUtc)), style = MaterialTheme.typography.titleMedium)
                    Text(vehicles[row.vehicleId] ?: stringResource(R.string.history_vehicle_removed))
                    val outcome = if (row.outcome == TripOutcome.COMPLETED) R.string.history_complete else R.string.history_interrupted
                    Text(stringResource(outcome))
                    row.observedNanos?.let { Text(stringResource(R.string.history_minutes, it / 60_000_000_000.0)) }
                    row.distanceMeters?.let { Text(stringResource(R.string.history_distance, it / 1000.0)) }
                    row.eventCount?.let { Text(stringResource(R.string.history_events, it)) }
                    Text(stringResource(R.string.history_unassessed))
                    if (row.rawExpired || row.quarantined) Text(stringResource(R.string.history_limited))
                    OutlinedButton(
                        onClick = {
                            export = row
                            exporter.launch(
                                Intent(Intent.ACTION_CREATE_DOCUMENT)
                                    .setType("text/csv")
                                    .addCategory(Intent.CATEGORY_OPENABLE)
                                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                                    .putExtra(Intent.EXTRA_TITLE, "trip-summary.csv"),
                            )
                        },
                    ) { Text(stringResource(R.string.history_export)) }
                    OutlinedButton(onClick = { delete = row }) { Text(stringResource(R.string.history_delete)) }
                }
            }
            if (summaries.size == budget && budget < 100) {
                item { TextButton(onClick = { budget += 20 }) { Text(stringResource(R.string.history_older)) } }
            }
        }
    }
    delete?.let { row ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text(stringResource(R.string.history_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    delete = null
                    scope.launch {
                        try {
                            if (history.delete(row.id)) refresh++ else error = true
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            error = true
                        }
                    }
                }) { Text(stringResource(R.string.history_delete)) }
            },
            dismissButton = { TextButton(onClick = { delete = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
