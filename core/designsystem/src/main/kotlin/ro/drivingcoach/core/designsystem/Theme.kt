package ro.drivingcoach.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class Appearance { SYSTEM, LIGHT, DARK }

@Composable
fun CoachTheme(
    appearance: Appearance,
    content: @Composable () -> Unit,
) {
    val dark =
        when (appearance) {
            Appearance.SYSTEM -> isSystemInDarkTheme()
            Appearance.LIGHT -> false
            Appearance.DARK -> true
        }
    val colors =
        if (dark) {
            darkColorScheme(
                primary = Color(0xFF78DCC0),
                onPrimary = Color(0xFF00382D),
                primaryContainer = Color(0xFF044F42),
                onPrimaryContainer = Color(0xFFBCFAE5),
                background = Color(0xFF0F1A1A),
                surface = Color(0xFF192727),
                onSurface = Color(0xFFE5F0ED),
                onSurfaceVariant = Color(0xFFBBCBC6),
                secondaryContainer = Color(0xFF24493E),
                onSecondaryContainer = Color(0xFFB4F1D9),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF006451),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD4F5E9),
                onPrimaryContainer = Color(0xFF003C30),
                background = Color(0xFFF1F5F3),
                surface = Color.White,
                onSurface = Color(0xFF132D28),
                onSurfaceVariant = Color(0xFF485D57),
                secondaryContainer = Color(0xFFC9F2E2),
                onSecondaryContainer = Color(0xFF004D3E),
            )
        }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
