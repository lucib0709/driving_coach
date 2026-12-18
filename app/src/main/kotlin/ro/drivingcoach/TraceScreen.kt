package ro.drivingcoach

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.application.DraftExporter
import ro.drivingcoach.core.application.DraftLabel
import ro.drivingcoach.core.application.TraceSummary
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Developer Mode only. Capture is off by default, keeps only vehicle-speed readings and timing, and is lost when the app closes.
@Composable
fun TracePanel(graph: AppGraph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var capturing by remember(graph) { mutableStateOf(graph.traceCapture()) }
    var frames by remember(graph) { mutableStateOf(graph.trace.snapshot().size) }
    var dropped by remember(graph) { mutableStateOf(graph.trace.dropped) }
    var saved by remember(graph) { mutableStateOf(graph.traceFiles.names()) }
    var message by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    var label by remember { mutableStateOf<DraftLabel?>(null) }
    var viewing by remember { mutableStateOf<Pair<String, TraceSummary?>?>(null) }

    fun refresh() {
        frames = graph.trace.snapshot().size
        dropped = graph.trace.dropped
        saved = graph.traceFiles.names()
    }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val name = pending
            pending = null
            if (uri == null || name == null) return@rememberLauncherForActivityResult
            scope.launch {
                val ok =
                    withContext(Dispatchers.IO) {
                        val text = graph.traceFiles.read(name) ?: return@withContext false
                        try {
                            context.contentResolver.openOutputStream(uri, "w")?.use { it.write(text.toByteArray()) } != null
                        } catch (_: IOException) {
                            false
                        } catch (_: SecurityException) {
                            false
                        }
                    }
                message = if (ok) R.string.trace_exported else R.string.trace_export_failed
            }
        }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.trace_title))
        Text(stringResource(R.string.trace_detail))
        Text(stringResource(R.string.trace_capture))
        Switch(
            checked = capturing,
            onCheckedChange = {
                capturing = it
                graph.setTraceCapture(it)
            },
            modifier = Modifier.testTag("trace-capture"),
        )
        Text(stringResource(R.string.trace_counts, frames, dropped), Modifier.testTag("trace-counts"))
        OutlinedButton(
            onClick = { refresh() },
            modifier = Modifier.testTag("trace-refresh"),
        ) { Text(stringResource(R.string.trace_refresh)) }
        OutlinedButton(
            onClick = {
                val next = label?.ordinal?.plus(1) ?: 0
                label = DraftLabel.entries.getOrNull(next)
            },
            modifier = Modifier.testTag("trace-label"),
        ) {
            Text(
                stringResource(
                    R.string.trace_label,
                    label?.let { stringResource(labelName(it)) } ?: stringResource(R.string.trace_label_none),
                ),
            )
        }
        OutlinedButton(
            onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
                message =
                    when (graph.traceFiles.save(graph.trace.snapshot(), stamp, label)) {
                        TraceFiles.Saved.OK -> R.string.trace_saved
                        TraceFiles.Saved.EMPTY -> R.string.trace_empty
                        TraceFiles.Saved.TOO_LARGE -> R.string.trace_too_large
                        TraceFiles.Saved.FAILED -> R.string.trace_failed
                    }
                refresh()
            },
            modifier = Modifier.testTag("trace-save"),
        ) { Text(stringResource(R.string.trace_save)) }
        OutlinedButton(
            onClick = {
                graph.trace.clear()
                refresh()
            },
            modifier = Modifier.testTag("trace-clear"),
        ) { Text(stringResource(R.string.trace_clear)) }
        message?.let { Text(stringResource(it), Modifier.testTag("trace-message")) }
        if (saved.isNotEmpty()) Text(stringResource(R.string.trace_saved_files))
        saved.forEach { name ->
            Text(name)
            OutlinedButton(
                onClick = {
                    val text = graph.traceFiles.read(name)
                    viewing = name to text?.let { DraftExporter.parse(it) }?.let { DraftExporter.summary(it) }
                },
                modifier = Modifier.testTag("trace-view-$name"),
            ) { Text(stringResource(R.string.trace_view)) }
            viewing?.takeIf { it.first == name }?.let { (_, summary) ->
                if (summary == null) {
                    Text(stringResource(R.string.trace_unreadable), Modifier.testTag("trace-summary"))
                } else {
                    Text(summaryText(summary), Modifier.testTag("trace-summary"))
                }
            }
            OutlinedButton(
                onClick = {
                    pending = name
                    picker.launch(name)
                },
                modifier = Modifier.testTag("trace-export-$name"),
            ) { Text(stringResource(R.string.trace_export)) }
            OutlinedButton(
                onClick = {
                    graph.traceFiles.delete(name)
                    refresh()
                },
                modifier = Modifier.testTag("trace-delete-$name"),
            ) { Text(stringResource(R.string.trace_delete)) }
        }
        if (saved.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    graph.traceFiles.deleteAll()
                    refresh()
                },
                modifier = Modifier.testTag("trace-delete-all"),
            ) { Text(stringResource(R.string.trace_delete_all)) }
        }
    }
}

private fun labelName(label: DraftLabel) =
    when (label) {
        DraftLabel.ROAD_DRIVE -> R.string.trace_label_road
        DraftLabel.PARKED -> R.string.trace_label_parked
        DraftLabel.ADAPTER_CHECK -> R.string.trace_label_adapter
        DraftLabel.OTHER -> R.string.trace_label_other
    }

@Composable
private fun summaryText(summary: TraceSummary): String {
    val speed =
        if (summary.speedMean == null) {
            stringResource(R.string.trace_no_speed)
        } else {
            stringResource(R.string.trace_speed, summary.speedMin ?: 0.0, summary.speedMean ?: 0.0, summary.speedMax ?: 0.0)
        }
    return stringResource(
        R.string.trace_summary,
        summary.frames,
        summary.durationMillis / 1000.0,
        summary.ok,
        summary.noData,
        summary.timeouts,
        summary.malformed,
        summary.notReplayable,
    ) + " " + speed
}
