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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import ro.drivingcoach.core.application.ConnectVehicle
import ro.drivingcoach.core.designsystem.Appearance
import ro.drivingcoach.core.designsystem.CoachTheme
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LaunchState
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.displayVehicles
import ro.drivingcoach.feature.garage.GarageScreen
import ro.drivingcoach.feature.garage.GarageStore
import ro.drivingcoach.platform.recording.ServiceControl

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
    val recording by ServiceControl.status.collectAsState()
    val launching by ServiceControl.launch.collectAsState()
    val serviceBusy = recording is RecordingStatus.Recording || launching == LaunchState.Starting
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
    var showCodes by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(serviceBusy) { if (serviceBusy) demo = false }
    var theme by remember(graph) { mutableStateOf(graph.appearance()) }
    var health by remember { mutableStateOf<InstanceId?>(null) }
    var developer by remember(graph) { mutableStateOf(graph.developerMode()) }
    var events by remember(graph) { mutableStateOf(graph.experimentalEvents()) }
    var fusion by remember(graph) { mutableStateOf(graph.fusionShadow()) }
    var diagnostics by remember(graph) { mutableStateOf(graph.parkedDiagnostics()) }
    val scope = rememberCoroutineScope()
    val garage = remember(graph) { GarageStore(graph.garageService, scope) }

    var connecting by remember { mutableStateOf<Pair<GarageSelection, String>?>(null) }
    val selected = connecting
    val closeConnection = {
        connecting = null
        garage.reload()
    }
    CoachTheme(theme) {
        BackHandler(enabled = selected != null || demo || health != null || tab != Tab.GARAGE) {
            if (selected != null) {
                closeConnection()
            } else if (health != null) {
                health = null
            } else if (demo) {
                demo = false
            } else {
                tab = Tab.GARAGE
            }
        }
        Scaffold(
            topBar = { journalMessage?.let { Text(stringResource(it), Modifier.padding(24.dp)) } },
            bottomBar = {
                if (!intro && !demo && health == null && selected == null) {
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
                selected != null -> PermissionHost(graph.connection, selected.first, selected.second, area, closeConnection)
                demo ->
                    Demo(
                        area,
                        graph.connection,
                        codes = if (showCodes) remember(graph) { runCatching { graph.syntheticStoredCodes() }.getOrNull() } else null,
                    ) {
                        showCodes = false
                        demo = false
                    }
                health != null -> HealthScreen(graph, requireNotNull(health), area) { health = null }
                intro ->
                    Welcome(area, { intro = false }, {
                        showCodes = false
                        demo = true
                    })
                tab == Tab.GARAGE ->
                    GarageScreen(garage, area) {
                        val current = garage.state.value.garage ?: return@GarageScreen
                        val car = current.vehicles.singleOrNull { it.id == current.selection.vehicleId } ?: return@GarageScreen
                        if (garage.adapterSetupReady()) connecting = current.selection to (car.nickname ?: car.catalogId)
                    }
                tab == Tab.TRIP -> {
                    val snapshot by garage.state.collectAsState()
                    val current = snapshot.garage?.selection
                    val car = snapshot.garage?.vehicles?.singleOrNull { it.id == current?.vehicleId }
                    val factory =
                        remember(graph, current) {
                            current?.takeIf { it.vehicleId != null && it.adapterId != null }?.let { graph.recording(it) }
                        }
                    TripHost(area, graph, current, factory, car?.let { it.nickname ?: it.catalogId })
                }
                tab == Tab.HISTORY -> {
                    val snapshot by garage.state.collectAsState()
                    val cars =
                        snapshot.garage
                            ?.vehicles
                            .orEmpty()
                            .associate { it.id.value to (it.nickname ?: it.catalogId) }
                    HistoryScreen(graph, cars, area)
                }
                else ->
                    LazyColumn(area, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        item { Heading(stringResource(tab.title)) }
                        item {
                            Panel {
                                ThemePicker(theme) { choice ->
                                    theme = choice
                                    graph.setAppearance(choice)
                                }
                            }
                        }
                        item {
                            Panel {
                                Text(stringResource(R.string.experimental_events))
                                Text(stringResource(R.string.experimental_events_detail))
                                Switch(
                                    checked = events,
                                    onCheckedChange = {
                                        events = it
                                        graph.setExperimentalEvents(it)
                                    },
                                )
                            }
                        }
                        item { RetentionSettings(graph, enabled = !serviceBusy) }
                        item {
                            val snapshot by garage.state.collectAsState()
                            DataSettings(
                                graph,
                                enabled = !serviceBusy,
                                vehicles = snapshot.garage?.displayVehicles().orEmpty(),
                                onVehiclesChanged = garage::reload,
                            )
                        }
                        item {
                            val snapshot by garage.state.collectAsState()
                            snapshot.garage?.selection?.vehicleId?.let { id ->
                                OutlinedButton(onClick = { health = id }) { Text(stringResource(R.string.vehicle_health_title)) }
                            }
                        }
                        item {
                            Panel {
                                Text(stringResource(R.string.developer_mode))
                                Text(stringResource(R.string.developer_mode_scope))
                                Switch(
                                    checked = developer,
                                    onCheckedChange = {
                                        developer = it
                                        graph.setDeveloperMode(it)
                                    },
                                )
                                if (developer) {
                                    Text(stringResource(R.string.fusion_shadow))
                                    Text(stringResource(R.string.fusion_shadow_detail))
                                    Switch(
                                        checked = fusion,
                                        onCheckedChange = {
                                            fusion = it
                                            graph.setFusionShadow(it)
                                        },
                                        enabled = !serviceBusy,
                                    )
                                    Text(stringResource(R.string.parked_diagnostics))
                                    Switch(
                                        checked = diagnostics,
                                        onCheckedChange = {
                                            diagnostics = it
                                            graph.setParkedDiagnostics(it)
                                        },
                                        enabled = !serviceBusy,
                                    )
                                    val readiness = if (diagnostics) graph.diagnosticsReadiness() else DiagnosticsReadiness.OFF
                                    Text(
                                        stringResource(
                                            when (readiness) {
                                                DiagnosticsReadiness.OFF -> R.string.parked_diagnostics_off
                                                DiagnosticsReadiness.UNCALIBRATED -> R.string.parked_diagnostics_uncalibrated
                                                DiagnosticsReadiness.NO_PROBE_PATH -> R.string.parked_diagnostics_no_path
                                            },
                                        ),
                                    )
                                    TracePanel(graph)
                                    OutlinedButton(
                                        onClick = {
                                            showCodes = true
                                            demo = true
                                        },
                                        enabled = !serviceBusy,
                                    ) { Text(stringResource(R.string.diagnostic_replay)) }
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
    connection: ConnectVehicle,
    codes: List<String>? = null,
    close: () -> Unit,
) {
    var values by remember { mutableStateOf(emptyList<String>()) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(connection) {
        try {
            connection.demo().collect { frame ->
                val speed = frame.readings[Signal.SPEED] as? Reading.Measured
                values = values + (speed?.value?.toInt()?.toString() ?: "—")
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            failed = true
        }
    }
    LazyColumn(modifier.testTag("synthetic"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Heading(stringResource(R.string.synthetic)) }
        item {
            Panel {
                Text(stringResource(R.string.demo_caption))
                if (failed) Text(stringResource(R.string.demo_error))
                if (values.isNotEmpty()) {
                    Text(
                        stringResource(R.string.demo_samples, values.joinToString(" → ")),
                        modifier = Modifier.testTag("demo-readings"),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Text(stringResource(R.string.demo_gap))
                if (!codes.isNullOrEmpty()) {
                    Text(stringResource(R.string.demo_codes, codes.joinToString(", ")))
                }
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
