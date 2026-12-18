package ro.drivingcoach.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// One column of a min/max chart. x runs 0..1 left to right and low/high run 0..1 bottom to top.
data class ChartBar(
    val x: Float,
    val low: Float,
    val high: Float,
)

// Draws each run on its own, so a break in the data stays a visible blank. The text description is the accessible version
// of the picture and must carry its range, duration and gaps.
@Composable
fun EvidenceChart(
    runs: List<List<ChartBar>>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
) {
    val ink = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outline
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val pad = 4.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad

        fun point(
            x: Float,
            y: Float,
        ) = Offset(pad + x.coerceIn(0f, 1f) * w, pad + (1f - y.coerceIn(0f, 1f)) * h)
        drawLine(axis, Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad), 1.dp.toPx())
        for (run in runs) {
            var last: Offset? = null
            for (bar in run) {
                val top = point(bar.x, bar.high)
                val bottom = point(bar.x, bar.low)
                // A single reading has no height, so give the column a minimum so it stays visible.
                val adjustedBottom = if (bottom.y - top.y < 2.dp.toPx()) Offset(bottom.x, top.y + 2.dp.toPx()) else bottom
                drawLine(ink, top, adjustedBottom, 2.dp.toPx(), StrokeCap.Round)
                val middle = Offset(top.x, (top.y + bottom.y) / 2)
                last?.let { drawLine(ink, it, middle, 1.dp.toPx()) }
                last = middle
            }
        }
    }
}
