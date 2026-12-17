package ro.drivingcoach.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

enum class StatusTone { NORMAL, WARNING }

// Stateless. Large, high-contrast and glanceable. It announces changes politely and never uses color as the only signal.
@Composable
fun StatusBanner(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.NORMAL,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) =
        when (tone) {
            StatusTone.NORMAL -> colors.primaryContainer to colors.onPrimaryContainer
            StatusTone.WARNING -> colors.secondaryContainer to colors.onSecondaryContainer
        }
    Surface(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
