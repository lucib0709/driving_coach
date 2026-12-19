package ro.drivingcoach.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// One week on a time axis of `weeks` equal slots. `level` runs 0..1 from the zero baseline, or null when the week has trips
// but too little distance for a rate: that is drawn as a hollow marker on the baseline and never as a zero bar.
data class TrendColumn(
    val week: Int,
    val level: Float?,
)

// Bars start at zero so their height is the rate. Weeks with no trips are left blank. The description carries the same
// numbers as text because the picture alone is not accessible.
@Composable
fun TrendChart(
    weeks: Int,
    columns: List<TrendColumn>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
) {
    val ink = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outline
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val pad = 4.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        val base = size.height - pad
        drawLine(axis, Offset(pad, base), Offset(size.width - pad, base), 1.dp.toPx())
        val slot = w / weeks.coerceAtLeast(1)
        val bar = minOf(slot * 0.6f, 24.dp.toPx())
        for (column in columns) {
            val centre = pad + (column.week + 0.5f) * slot
            val level = column.level
            if (level == null) {
                drawCircle(ink, 4.dp.toPx(), Offset(centre, base - 5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
            } else {
                // A zero rate still gets a hairline so the week is visible as measured, not missing.
                val top = base - maxOf(level.coerceIn(0f, 1f) * h, 1.dp.toPx())
                drawLine(ink, Offset(centre, base), Offset(centre, top), bar, StrokeCap.Butt)
            }
        }
    }
}
