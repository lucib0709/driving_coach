package ro.drivingcoach

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import ro.drivingcoach.core.designsystem.Appearance
import ro.drivingcoach.core.designsystem.CoachTheme
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.feature.garage.GarageScreen
import ro.drivingcoach.feature.garage.GarageStore

private enum class Tab(
    @field:StringRes val title: Int,
) {
    GARAGE(R.string.garage),
    TRIP(R.string.trip),
    HISTORY(R.string.history),
    SETTINGS(R.string.settings),
}

@Composable
fun CoachApp(graph: AppGraph) {
    var journalMessage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(graph) {
        try {
            if (graph.recoverJournal().isNotEmpty()) journalMessage = R.string.journal_interrupted
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            journalMessage = R.string.journal_unavailable
        }
    }
    var intro by rememberSaveable { mutableStateOf(true) }
    var tab by rememberSaveable { mutableStateOf(Tab.GARAGE) }
    var demo by rememberSaveable { mutableStateOf(false) }
    var theme by rememberSaveable { mutableStateOf(Appearance.SYSTEM) }
    val scope = rememberCoroutineScope()
    val garage = remember(graph) { GarageStore(graph.garageService, scope) }

    CoachTheme(theme) {
        BackHandler(enabled = demo || tab != Tab.GARAGE) {
            if (demo) demo = false else tab = Tab.GARAGE
        }
        Scaffold(
            topBar = { journalMessage?.let { Text(stringResource(it), Modifier.padding(24.dp)) } },
            bottomBar = {
                if (!intro && !demo) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        Tab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = item == tab,
                                onClick = { tab = item },
                                icon = { TabIcon(item) },
                                label = { Text(stringResource(item.title)) },
                                modifier = Modifier.testTag(item.name),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            val area = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
            when {
                demo -> Demo(area) { demo = false }
                intro -> Welcome(area, { intro = false }, { demo = true })
                tab == Tab.GARAGE -> GarageScreen(garage, area)
                else ->
                    LazyColumn(area, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        item { Heading(stringResource(tab.title)) }
                        item {
                            Panel {
                                when (tab) {
                                    Tab.TRIP -> {
                                        Text(stringResource(R.string.no_recorder))
                                        OutlinedButton(onClick = { demo = true }) { Text(stringResource(R.string.demo)) }
                                    }
                                    Tab.HISTORY -> Text(stringResource(R.string.no_history))
                                    Tab.SETTINGS -> ThemePicker(theme) { theme = it }
                                    Tab.GARAGE -> Unit
                                }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun Heading(label: String) {
    Column(Modifier.padding(top = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
    }
}

@Composable
private fun Welcome(
    modifier: Modifier,
    start: () -> Unit,
    demo: () -> Unit,
) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Heading(stringResource(R.string.welcome)) }
        item {
            Panel {
                Text(stringResource(R.string.offline), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.privacy))
                Text(stringResource(R.string.preview), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Button(onClick = start, modifier = Modifier.fillMaxWidth().testTag("start")) {
                Text(stringResource(R.string.choose))
            }
        }
        item {
            OutlinedButton(onClick = demo, modifier = Modifier.fillMaxWidth().testTag("demo")) {
                Text(stringResource(R.string.demo))
            }
        }
    }
}

@Composable
private fun Demo(
    modifier: Modifier,
    close: () -> Unit,
) {
    LazyColumn(modifier.testTag("synthetic"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Heading(stringResource(R.string.synthetic)) }
        item {
            Panel {
                Text(stringResource(R.string.demo_caption))
                Text(stringResource(R.string.demo_samples), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.demo_gap))
            }
        }
        item { Button(onClick = close) { Text(stringResource(R.string.close_demo)) } }
    }
}

@Composable
private fun ThemePicker(
    theme: Appearance,
    choose: (Appearance) -> Unit,
) {
    Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
    Column(Modifier.selectableGroup()) {
        Appearance.entries.forEach { option ->
            val label =
                when (option) {
                    Appearance.SYSTEM -> R.string.system
                    Appearance.DARK -> R.string.dark
                    Appearance.LIGHT -> R.string.light
                }
            androidx.compose.foundation.layout.Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(option == theme, role = Role.RadioButton, onClick = { choose(option) })
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = option == theme, onClick = null)
                Text(stringResource(label))
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            fun line(
                x: Float,
                y: Float,
                x2: Float,
                y2: Float,
            ) = drawLine(ink, Offset(x, y), Offset(x2, y2), 2f, StrokeCap.Round)
            val center = Offset(12f, 12f)
            when (tab) {
                Tab.GARAGE -> {
                    line(3f, 9f, 12f, 3f)
                    line(12f, 3f, 21f, 9f)
                    line(4f, 9f, 4f, 21f)
                    line(20f, 9f, 20f, 21f)
                    for (y in listOf(12f, 16f, 20f)) line(8f, y, 16f, y)
                }
                Tab.TRIP -> {
                    line(4f, 21f, 8f, 3f)
                    line(20f, 21f, 16f, 3f)
                    line(12f, 5f, 12f, 9f)
                    line(12f, 14f, 12f, 19f)
                }
                Tab.HISTORY -> {
                    drawCircle(ink, 9f, center, style = Stroke(2f))
                    line(12f, 7f, 12f, 12f)
                    line(12f, 12f, 16f, 14f)
                }
                Tab.SETTINGS -> {
                    for (y in listOf(6f, 12f, 18f)) {
                        line(3f, y, 21f, y)
                        drawCircle(ink, 2.5f, Offset(if (y == 12f) 16f else 8f, y))
                    }
                }
            }
        }
    }
}
