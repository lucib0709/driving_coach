package ro.drivingcoach

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ro.drivingcoach.core.designsystem.Panel

@Composable
internal fun RetentionSettings(
    graph: AppGraph,
    enabled: Boolean,
) {
    var days by remember(graph) { mutableIntStateOf(graph.retentionDays()) }
    var selection by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Panel {
        Text(stringResource(R.string.privacy_retention, days))
        Text(stringResource(R.string.privacy_scope))
        listOf(7, 30, 90).forEach { option ->
            TextButton(onClick = { selection = option }, enabled = option != days && enabled && !saving) {
                Text(stringResource(R.string.privacy_days, option))
            }
        }
        if (failed) Text(stringResource(R.string.history_error))
    }
    selection?.let { option ->
        AlertDialog(
            onDismissRequest = { selection = null },
            title = { Text(stringResource(R.string.privacy_change, option)) },
            text = { Text(stringResource(R.string.privacy_expiry)) },
            confirmButton = {
                TextButton(enabled = enabled && !saving, onClick = {
                    selection = null
                    saving = true
                    scope.launch {
                        try {
                            graph.setRetentionDays(option)
                            days = option
                            failed = false
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            failed = true
                        } finally {
                            saving = false
                        }
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { selection = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}
