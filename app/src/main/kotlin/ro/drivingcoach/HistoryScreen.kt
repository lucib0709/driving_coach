package ro.drivingcoach

import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import ro.drivingcoach.core.application.BuildTripReport
import ro.drivingcoach.core.application.CompareTrips
import ro.drivingcoach.core.application.EvidenceSeries
import ro.drivingcoach.core.application.HistoryFilter
import ro.drivingcoach.core.application.SelectTips
import ro.drivingcoach.core.application.TrendShape
import ro.drivingcoach.core.designsystem.ChartBar
import ro.drivingcoach.core.designsystem.EvidenceChart
import ro.drivingcoach.core.designsystem.Panel
import ro.drivingcoach.core.designsystem.TrendChart
import ro.drivingcoach.core.designsystem.TrendColumn
import ro.drivingcoach.core.domain.AnnotationResult
import ro.drivingcoach.core.domain.EventFeedback
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.ObservationKey
import ro.drivingcoach.core.domain.RecordedEvents
import ro.drivingcoach.core.domain.ReportObservation
import ro.drivingcoach.core.domain.RuleSet
import ro.drivingcoach.core.domain.ScoreFigures
import ro.drivingcoach.core.domain.ScoreRevision
import ro.drivingcoach.core.domain.SpeedTrace
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

@Composable
internal fun HistoryScreen(
    graph: AppGraph,
    vehicles: Map<String, String>,
    modifier: Modifier,
) {
    val history = graph.history
    val rules = remember(graph) { runCatching { graph.rules() }.getOrNull() }
    // What the reader chose survives a rotation or a process restart: the open report (by id), the period, the vehicle and the page.
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    var feedbackVersion by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<Int?>(null) }
    var revisions by remember { mutableStateOf<List<ScoreRevision>>(emptyList()) }
    var trace by remember { mutableStateOf<SpeedTrace?>(null) }
    var evidence by remember { mutableStateOf<RecordedEvents?>(null) }
    var rows by remember { mutableStateOf<List<TripSummary>?>(null) }
    val details = detailsId?.let { id -> rows?.firstOrNull { it.id == id } }
    var periodIndex by rememberSaveable { mutableIntStateOf(0) }
    val period = Period.entries[periodIndex.coerceIn(0, Period.entries.lastIndex)]
    var budget by rememberSaveable { mutableIntStateOf(20) }
    var refresh by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf<TripSummary?>(null) }
    var vehicleFilter by rememberSaveable { mutableStateOf<String?>(null) }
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
    LaunchedEffect(history, details, feedbackVersion) {
        evidence = null
        revisions = emptyList()
        trace = null
        details?.let { row ->
            try {
                evidence = history.details(row.id)
                revisions = history.revisions(row.id)
                trace = history.speedTrace(row.id)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                error = true
            }
        }
    }
    LaunchedEffect(history, refresh) {
        try {
            // Every closed trip up to the history cap, so filters and comparisons see the whole period and not just one page.
            rows = history.all()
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
            val known = summaries.map { it.vehicleId }.distinct()
            val activeFilter = vehicleFilter?.takeIf { it in known }
            val zone = ZoneId.systemDefault()
            val visible =
                CompareTrips.filter(
                    summaries,
                    period.days?.let { HistoryFilter.lastDays(it, LocalDate.now(zone), zone, activeFilter) }
                        ?: HistoryFilter(vehicleId = activeFilter),
                )
            item {
                OutlinedButton(
                    onClick = { periodIndex = (period.ordinal + 1) % Period.entries.size },
                    modifier = Modifier.testTag("history-range"),
                ) { Text(stringResource(R.string.history_range, stringResource(period.label))) }
            }
            if (visible.isEmpty()) item { Panel { Text(stringResource(R.string.history_no_match), Modifier.testTag("history-no-match")) } }
            if (known.size > 1) {
                item {
                    OutlinedButton(
                        onClick = {
                            val next = known.indexOf(activeFilter) + 1
                            vehicleFilter = known.getOrNull(next)
                        },
                        modifier = Modifier.testTag("history-filter"),
                    ) {
                        val label = activeFilter?.let { vehicles[it] ?: stringResource(R.string.history_vehicle_removed) }
                        Text(stringResource(R.string.history_filter, label ?: stringResource(R.string.history_filter_all)))
                    }
                }
            }
            val comparable = comparableDistance(visible)
            if (comparable != null) {
                val (vehicle, count, kilometers) = comparable
                item {
                    Panel {
                        Text(
                            stringResource(
                                R.string.history_recent_distance,
                                vehicles[vehicle] ?: stringResource(R.string.history_vehicle_removed),
                                kilometers,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(stringResource(R.string.history_recent_count, count))
                    }
                }
            }
            rules?.let { active ->
                val cohorts = CompareTrips.cohorts(visible, active.quality.scoreMinEligibleKm)
                if (cohorts.isNotEmpty()) {
                    item {
                        Panel {
                            Text(stringResource(R.string.history_cohort_title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.history_cohort_note))
                            cohorts.forEach { stats ->
                                val name = vehicles[stats.cohort.vehicleId] ?: stringResource(R.string.history_vehicle_removed)
                                // When one vehicle and rule version split into several sources, a short code tells the groups apart.
                                val split =
                                    cohorts.count {
                                        it.cohort.vehicleId == stats.cohort.vehicleId && it.cohort.rules == stats.cohort.rules
                                    } >
                                        1
                                val line =
                                    stringResource(
                                        R.string.history_cohort_line,
                                        name,
                                        stats.cohort.rules.take(24),
                                        stats.usedTrips,
                                        stats.distanceMeters / 1000.0,
                                    ) +
                                        if (split) {
                                            " " +
                                                stringResource(
                                                    R.string.history_cohort_source,
                                                    Integer.toHexString(stats.cohort.source.hashCode()),
                                                )
                                        } else {
                                            ""
                                        }
                                Text(line, Modifier.testTag("cohort-line"))
                                val rate = stats.ratePer100Km
                                Text(
                                    if (rate != null) {
                                        stringResource(R.string.history_cohort_rate, rate)
                                    } else {
                                        stringResource(R.string.history_cohort_short, stats.minimumKm)
                                    },
                                )
                            }
                            // The weekly trend follows the first cohort only, so trips of different vehicles or rules are never mixed.
                            val lead = cohorts.first()
                            val trend = CompareTrips.trend(visible, lead.cohort, zone, lead.minimumKm, TREND_WEEKS)
                            if (trend.size > 1) {
                                Text(stringResource(R.string.history_trend_title), style = MaterialTheme.typography.titleSmall)
                                TrendShape.layout(trend)?.let { layout ->
                                    val top = maxOf(layout.maxRate, 1.0)
                                    val withheld = layout.slots.count { it.rate == null }
                                    TrendChart(
                                        layout.weeks,
                                        layout.slots.map { TrendColumn(it.week, it.rate?.let { rate -> (rate / top).toFloat() }) },
                                        stringResource(
                                            R.string.history_trend_chart,
                                            layout.slots.size,
                                            layout.weeks,
                                            layout.maxRate,
                                            withheld,
                                        ),
                                        Modifier.testTag("trend-chart"),
                                    )
                                    Text(stringResource(R.string.history_trend_axis, top), Modifier.testTag("trend-caption"))
                                }
                                trend.forEach { point ->
                                    val weekRate = point.ratePer100Km
                                    Text(
                                        if (weekRate != null) {
                                            stringResource(
                                                R.string.history_trend_rate,
                                                point.weekStart.toString(),
                                                point.trips,
                                                point.distanceMeters / 1000.0,
                                                weekRate,
                                            )
                                        } else {
                                            stringResource(
                                                R.string.history_trend_short,
                                                point.weekStart.toString(),
                                                point.trips,
                                                point.distanceMeters / 1000.0,
                                            )
                                        },
                                        Modifier.testTag("trend-line"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            items(visible.take(budget), key = { it.id }) { row ->
                Panel {
                    Text(DateFormat.getDateTimeInstance().format(Date(row.startUtc)), style = MaterialTheme.typography.titleMedium)
                    Text(vehicles[row.vehicleId] ?: stringResource(R.string.history_vehicle_removed))
                    val outcome = if (row.outcome == TripOutcome.COMPLETED) R.string.history_complete else R.string.history_interrupted
                    Text(stringResource(outcome))
                    row.observedNanos?.let { Text(stringResource(R.string.history_minutes, it / 60_000_000_000.0)) }
                    row.distanceMeters?.let { Text(stringResource(R.string.history_distance, it / 1000.0)) }
                    row.eventCount?.let { Text(stringResource(R.string.history_events, it)) }
                    row.fusion?.let {
                        val span = it.observedNanos + it.unknownNanos
                        val coverage = if (span == 0L) 0.0 else it.observedNanos * 100.0 / span
                        Text(stringResource(R.string.history_fusion, it.distanceMeters / 1000.0, coverage))
                    }
                    OutlinedButton(onClick = { detailsId = row.id }, modifier = Modifier.testTag("report-${row.id}")) {
                        Text(stringResource(R.string.history_report))
                    }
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
                    OutlinedButton(onClick = { delete = row }, modifier = Modifier.testTag("delete-${row.id}")) {
                        Text(stringResource(R.string.history_delete))
                    }
                }
            }
            if (visible.size > budget) {
                item { TextButton(onClick = { budget += 20 }) { Text(stringResource(R.string.history_older)) } }
            }
        }
    }
    details?.let { row ->
        val report = evidence
        AlertDialog(
            onDismissRequest = { detailsId = null },
            title = { Text(stringResource(R.string.history_report)) },
            text = {
                ReportEvidence(row, report, rules, !editing, feedbackError, revisions, trace) { eventKey, choice ->
                    editing = true
                    scope.launch {
                        try {
                            val current = report ?: return@launch
                            val outcome =
                                history.annotate(
                                    row.id,
                                    eventKey,
                                    choice,
                                    current.revision,
                                    java.util.UUID
                                        .randomUUID()
                                        .toString(),
                                    ScoreRescoring.rescorer(rules, row),
                                )
                            feedbackError =
                                when (outcome) {
                                    is AnnotationResult.Applied, is AnnotationResult.Duplicate, is AnnotationResult.Unchanged -> null
                                    is AnnotationResult.Conflict -> R.string.history_report_changed
                                    AnnotationResult.Unavailable -> R.string.history_revision_unavailable
                                    AnnotationResult.NotFound -> R.string.history_error
                                }
                            feedbackVersion++
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (_: Exception) {
                            feedbackError = R.string.history_error
                        } finally {
                            editing = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsId = null }, modifier = Modifier.testTag("report-close")) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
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
                }, modifier = Modifier.testTag("delete-confirm")) { Text(stringResource(R.string.history_delete)) }
            },
            dismissButton = { TextButton(onClick = { delete = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

private enum class Period(
    val days: Int?,
    @field:androidx.annotation.StringRes val label: Int,
) {
    ALL(null, R.string.history_range_all),
    LAST_7(7, R.string.history_range_7),
    LAST_30(30, R.string.history_range_30),
}

private data class RecentDistance(
    val vehicle: String,
    val count: Int,
    val kilometers: Double,
)

private fun comparableDistance(summaries: List<TripSummary>): RecentDistance? {
    val reference = summaries.firstOrNull { it.outcome == TripOutcome.COMPLETED && it.distanceMeters != null } ?: return null
    val known =
        summaries.filter {
            it.vehicleId == reference.vehicleId &&
                it.rules == reference.rules &&
                it.outcome == TripOutcome.COMPLETED &&
                it.distanceMeters != null
        }
    return RecentDistance(reference.vehicleId, known.size, known.sumOf { checkNotNull(it.distanceMeters) } / 1000)
}

@Composable
private fun ReportEvidence(
    summary: TripSummary,
    evidence: RecordedEvents?,
    rules: RuleSet?,
    editable: Boolean,
    failed: Int?,
    revisions: List<ScoreRevision>,
    trace: SpeedTrace?,
    onFeedback: (String, EventFeedback?) -> Unit,
) {
    var eventsShown by remember(summary.id) { mutableIntStateOf(20) }
    val figures = if (evidence == null) null else ScoreRescoring.figures(rules, summary, evidence, evidence.feedback)
    val exposure = if (evidence == null) null else ScoreRescoring.exposure(summary, evidence)
    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        failed?.let { Text(stringResource(it), Modifier.testTag("report-message")) }
        if (evidence != null && rules != null) {
            val facts = BuildTripReport.build(summary, evidence, figures, ScoreRescoring.limits(rules))
            Text(stringResource(R.string.report_experimental), Modifier.testTag("report-experimental"))
            val minutes = (facts.observedSeconds ?: 0.0) / 60.0
            Text(stringResource(R.string.report_overview, minutes, facts.observedKm ?: 0.0, facts.qualifiedKm ?: 0.0))
            SelectTips.select(facts).forEach { Text(observationText(it), Modifier.testTag("report-${it.key.name.lowercase()}")) }
        }
        val anticipation = figures?.anticipation
        if (anticipation != null) {
            Text(stringResource(R.string.history_anticipation_score, anticipation))
        } else {
            Text(stringResource(R.string.history_anticipation_missing))
        }
        Text(stringResource(R.string.history_unassessed))
        exposure?.let { Text(stringResource(R.string.history_lower_coverage, it.movingTimeCoverage * 100)) }
        SpeedChart(summary, trace, rules)
        figures?.let { Text(stringResource(R.string.history_counts, it.raw, it.excluded, it.suppressed)) }
        if (revisions.isNotEmpty()) {
            Text(stringResource(R.string.history_revisions_title), style = MaterialTheme.typography.titleSmall)
            revisions.forEach { revision ->
                val action =
                    when (revision.choice) {
                        EventFeedback.NECESSARY -> R.string.feedback_necessary
                        EventFeedback.FALSE_POSITIVE -> R.string.feedback_false
                        null -> R.string.feedback_undo
                    }
                Text(
                    stringResource(
                        R.string.history_revision_line,
                        revision.revision,
                        stringResource(action),
                        scoreText(revision.before),
                        scoreText(revision.after),
                    ),
                    Modifier.testTag("revision-${revision.revision}"),
                )
            }
        }
        val events =
            evidence
                ?.rows
                .orEmpty()
                .groupingBy { it.type }
                .eachCount()
        events.entries.sortedBy { it.key }.forEach { (type, count) ->
            Text(stringResource(R.string.history_event_line, stringResource(eventLabel(type)), count))
        }
        evidence?.rows?.take(eventsShown)?.forEachIndexed { index, event ->
            val choice = evidence.feedback[event.id]
            Text(stringResource(R.string.history_event_line, stringResource(eventLabel(event.type)), index + 1))
            if (choice != null) {
                Text(stringResource(if (choice == EventFeedback.NECESSARY) R.string.feedback_necessary else R.string.feedback_false))
                TextButton(enabled = editable, onClick = { onFeedback(event.id, null) }) { Text(stringResource(R.string.feedback_undo)) }
            } else {
                TextButton(
                    enabled = editable,
                    onClick = { onFeedback(event.id, EventFeedback.NECESSARY) },
                    modifier = Modifier.testTag("necessary-$index"),
                ) {
                    Text(stringResource(R.string.feedback_necessary))
                }
                TextButton(
                    enabled = editable,
                    onClick = { onFeedback(event.id, EventFeedback.FALSE_POSITIVE) },
                    modifier = Modifier.testTag("false-$index"),
                ) {
                    Text(stringResource(R.string.feedback_false))
                }
            }
        }
        if ((evidence?.rows?.size ?: 0) > eventsShown) {
            TextButton(onClick = { eventsShown += 20 }) { Text(stringResource(R.string.feedback_more)) }
        }
    }
}

private fun eventLabel(type: EventType): Int =
    when (type) {
        EventType.E01 -> R.string.history_e01
        EventType.E02 -> R.string.history_e02
        EventType.E03 -> R.string.history_e03
        EventType.E04 -> R.string.history_e04
        EventType.E05 -> R.string.history_e05
        EventType.E10 -> R.string.history_e10
    }

@Composable
private fun scoreText(figures: ScoreFigures): String =
    figures.anticipation?.let { stringResource(R.string.history_score_value, it) } ?: stringResource(R.string.history_score_none)

@Composable
private fun observationText(observation: ReportObservation): String {
    val value = observation.value ?: 0.0
    return when (observation.key) {
        ObservationKey.MOST_COMMON_EVENT ->
            stringResource(
                R.string.report_most_common_event,
                stringResource(eventLabel(observation.type ?: EventType.E01)),
                observation.count ?: 0,
                value,
            )
        ObservationKey.NO_EVENTS_DETECTED -> stringResource(R.string.report_no_events_detected)
        ObservationKey.SET_ASIDE_BY_REVIEW -> stringResource(R.string.report_set_aside_by_review, observation.count ?: 0)
        ObservationKey.OVERLAP_COUNTED_ONCE -> stringResource(R.string.report_overlap_counted_once, observation.count ?: 0)
        ObservationKey.BRAKING_CONTEXT -> stringResource(R.string.report_braking_context)
        ObservationKey.PARTIAL_COVERAGE -> stringResource(R.string.report_partial_coverage, value)
        ObservationKey.DATA_UNSUPPORTED -> stringResource(R.string.report_data_unsupported)
        ObservationKey.DATA_DEGRADED -> stringResource(R.string.report_data_degraded)
        ObservationKey.DATA_NO_EXPOSURE -> stringResource(R.string.report_data_no_exposure)
        ObservationKey.DATA_DISTANCE -> stringResource(R.string.report_data_distance, value)
        ObservationKey.DATA_COVERAGE -> stringResource(R.string.report_data_coverage, value)
    }
}

@Composable
private fun SpeedChart(
    summary: TripSummary,
    trace: SpeedTrace?,
    rules: RuleSet?,
) {
    Text(stringResource(R.string.chart_title), style = MaterialTheme.typography.titleSmall)
    val series =
        if (trace == null || rules == null) {
            null
        } else {
            EvidenceSeries.speed(trace, MAX_COLUMNS, (rules.quality.speedMaxGapSeconds * 1e9).toLong())
        }
    if (series == null) {
        Text(
            stringResource(if (summary.rawExpired) R.string.chart_expired else R.string.chart_unavailable),
            Modifier.testTag("chart-unavailable"),
        )
        return
    }
    val top = maxOf(series.max, 1.0)
    val span = (series.endNanos - series.startNanos).coerceAtLeast(1).toFloat()
    val bars =
        series.runs.map { run ->
            run.map {
                ChartBar(
                    ((it.fromNanos + it.toNanos) / 2 - series.startNanos) / span,
                    (it.min / top).toFloat(),
                    (it.max / top).toFloat(),
                )
            }
        }
    val seconds = (series.endNanos - series.startNanos) / 1e9
    val description =
        stringResource(R.string.chart_description, seconds / 60.0, series.min, series.max, series.gapCount) +
            if (series.incomplete) " " + stringResource(R.string.chart_incomplete) else ""
    EvidenceChart(bars, description, Modifier.testTag("speed-chart"))
    Text(stringResource(R.string.chart_axis, series.max), Modifier.testTag("chart-caption"))
}

private const val MAX_COLUMNS = 240
private const val TREND_WEEKS = 8
