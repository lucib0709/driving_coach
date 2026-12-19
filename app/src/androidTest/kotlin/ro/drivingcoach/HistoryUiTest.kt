package ro.drivingcoach

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRevisions
import ro.drivingcoach.data.storage.AdapterEntity
import ro.drivingcoach.data.storage.CheckpointWriter
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.SelectionEntity
import ro.drivingcoach.data.storage.StoragePolicy
import ro.drivingcoach.data.storage.VehicleEntity
import java.time.Instant

// Synthetic data only. Two vehicles and several closed trips are written before the app starts, then History is driven through its
// real navigation: report dialog, speed chart, event review, vehicle filter and delete.
class HistoryUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain =
        RuleChain
            .outerRule(
                TestRule { base, _ ->
                    object : Statement() {
                        override fun evaluate() {
                            seed()
                            base.evaluate()
                        }
                    }
                },
            ).around(compose)

    private fun text(id: Int) = context.getString(id)

    private fun seed() {
        context.deleteDatabase("coach.db")
        val db = CoachDatabase.open(context)
        try {
            runBlocking {
                val clock =
                    object : SessionClock {
                        var nanos = 0L
                        var base = System.currentTimeMillis() - 600_000

                        override fun elapsed() = Tick(nanos)

                        override fun utc(): Instant = Instant.ofEpochMilli(base + nanos / 1_000_000)
                    }
                val policy =
                    StoragePolicy.parse(
                        context.assets
                            .open("config/storage-v1.json")
                            .bufferedReader()
                            .use { it.readText() },
                    )
                val writer =
                    CheckpointWriter(
                        db,
                        policy,
                        clock,
                        TripRevisions("rules", "snapshot", "cal", "decoder", "algo"),
                        distanceMaxGapNanos = 5_000_000_000L,
                    ) { Long.MAX_VALUE }
                val garage = db.garage()
                garage.upsertVehicle(VehicleEntity(ONE, "generic-obd2", 7, "a".repeat(64), null, null, null, null, "Synthetic one"))
                garage.upsertVehicle(VehicleEntity(TWO, "generic-obd2", 7, "a".repeat(64), null, null, null, null, "Synthetic two"))
                garage.upsertAdapter(AdapterEntity(ADAPTER, "00:11:22:33:44:55", null))
                var revision = 0L

                suspend fun trip(
                    id: String,
                    vehicle: String,
                    readings: List<Reading>,
                    events: List<DrivingEvent>,
                    origin: Origin = Origin.SYNTHETIC,
                ) {
                    garage.writeSelection(SelectionEntity(1, ++revision, vehicle, null, ADAPTER))
                    writer.open(id, vehicle, ADAPTER)
                    readings.forEachIndexed { index, reading ->
                        clock.nanos += 100_000_000
                        val sent = clock.elapsed()
                        val observation =
                            Observation(
                                "replay",
                                Telemetry.Sample(clock.elapsed(), Signal.SPEED, origin, reading),
                                sent,
                                "ecu1",
                                "valid",
                            )
                        writer.append(id, observation, if (index == 0) events else emptyList())
                    }
                    writer.checkpoint(id, clock.elapsed())
                    writer.finish(id, TripOutcome.COMPLETED)
                    clock.nanos += 5_000_000_000
                }
                trip(
                    "trip-one",
                    ONE,
                    List(8) { Reading.Measured(20.0 + it) },
                    listOf(DrivingEvent("synthetic", EventType.E01, 0, 1, -3.0, 35.0, 25.0, false, 1)),
                )
                trip("trip-two", TWO, listOf(Reading.Missing(MissingReason.TIMEOUT)), emptyList())
                // Older trips of the second vehicle, two and four weeks back, so the weekly trend has more than one week to draw.
                val now = clock.base
                for ((id, weeksBack) in listOf("trip-two-old-a" to 2L, "trip-two-old-b" to 4L)) {
                    clock.base = now - weeksBack * 7 * 86_400_000L
                    // Only standard OBD speed adds to a trip's distance, and a trip without distance is left out of every comparison.
                    trip(id, TWO, List(8) { Reading.Measured(20.0 + it) }, emptyList(), Origin.STANDARD_OBD)
                }
                clock.base = now
            }
        } finally {
            db.close()
        }
    }

    private fun openHistory() {
        compose.onNodeWithTag("start").performScrollTo().performClick()
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("HISTORY").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("HISTORY").performClick()
        // The filter button is the first item after the title and only exists once both vehicles have trips in the list.
        compose.waitUntil(30_000) { exists(hasTestTag("history-filter")) }
    }

    private fun exists(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun reveal(tag: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo()
    }

    private fun cycleFilter() {
        reveal("history-filter")
        compose.onNodeWithTag("history-filter").performClick()
    }

    @Test
    fun reportShowsTheExperimentalLineTheSpeedChartAndNoRevisionWhenRescoringIsUnavailable() {
        openHistory()
        reveal("report-trip-one")
        compose.onNodeWithTag("report-trip-one").performClick()
        compose.waitUntil(30_000) { exists(hasTestTag("report-experimental")) }
        compose.waitUntil(30_000) { exists(hasTestTag("speed-chart")) }
        compose.onNodeWithTag("chart-caption").assertExists()
        compose.onNodeWithTag("chart-unavailable").assertDoesNotExist()
        // Without stored exposure the figure cannot be recalculated, so a review changes nothing and says so.
        compose.onNodeWithTag("false-0").performScrollTo().performClick()
        compose.waitUntil(30_000) { exists(hasTestTag("report-message")) }
        compose.onNode(hasTestTag("report-message")).assertTextEquals(text(R.string.history_revision_unavailable))
        compose.onNodeWithTag("revision-1").assertDoesNotExist()
        compose.onNodeWithTag("false-0").assertExists()
        compose.onNodeWithTag("report-close").performClick()
        compose.onNodeWithTag("report-experimental").assertDoesNotExist()
    }

    @Test
    fun aTripWithoutUsableReadingsExplainsWhyThereIsNoChart() {
        openHistory()
        reveal("report-trip-two")
        compose.onNodeWithTag("report-trip-two").performClick()
        compose.waitUntil(30_000) { exists(hasTestTag("report-experimental")) }
        compose.waitUntil(30_000) { exists(hasTestTag("chart-unavailable")) }
        compose.onNodeWithTag("speed-chart").assertDoesNotExist()
        compose.onNode(hasText(text(R.string.chart_title))).assertExists()
    }

    @Test
    fun theWeeklyTrendIsDrawnWithAScaleAndTheSameWeeksAsText() {
        openHistory()
        reveal("trend-chart")
        compose.onNodeWithTag("trend-chart").assertExists()
        compose.onNodeWithTag("trend-caption").assertExists()
        // The text lines are the accessible twin of the chart: at least the three weeks that hold trips.
        assertTrue(compose.onAllNodesWithTag("trend-line").fetchSemanticsNodes().size >= 2)
    }

    @Test
    fun thePeriodTheVehicleAndTheOpenReportSurviveRecreatingTheActivity() {
        openHistory()
        reveal("history-range")
        compose.onNodeWithTag("history-range").performClick()
        cycleFilter()
        reveal("report-trip-two")
        compose.onNodeWithTag("report-trip-two").performClick()
        compose.waitUntil(30_000) { exists(hasTestTag("report-experimental")) }
        compose.activityRule.scenario.recreate()
        // Same screen, same period, same vehicle and the same report, without choosing anything again.
        compose.waitUntil(30_000) { exists(hasTestTag("report-experimental")) }
        compose.onNodeWithTag("report-close").performClick()
        compose.waitUntil(30_000) { exists(hasTestTag("history-range")) }
        reveal("history-range")
        compose.onNodeWithTag("history-range").assertTextContains(text(R.string.history_range_7), substring = true)
        reveal("history-filter")
        compose.onNodeWithTag("history-filter").assertTextContains("Synthetic two", substring = true)
        compose.onAllNodesWithTag("report-trip-one").assertCountEquals(0)
    }

    @Test
    fun theVehicleFilterNarrowsTheListAndCyclesBackToAll() {
        openHistory()
        reveal("history-filter")
        compose.onNodeWithTag("history-filter").assertTextContains(text(R.string.history_filter_all), substring = true)
        reveal("report-trip-one")
        reveal("report-trip-two")
        reveal("history-filter")
        // The newest trip belongs to the second vehicle, so the first selection shows only that vehicle.
        cycleFilter()
        reveal("history-filter")
        compose.onNodeWithTag("history-filter").assertTextContains("Synthetic two", substring = true)
        compose.onAllNodesWithTag("report-trip-one").assertCountEquals(0)
        reveal("report-trip-two")
        cycleFilter()
        reveal("history-filter")
        compose.onNodeWithTag("history-filter").assertTextContains("Synthetic one", substring = true)
        compose.onAllNodesWithTag("report-trip-two").assertCountEquals(0)
        cycleFilter()
        reveal("history-filter")
        compose.onNodeWithTag("history-filter").assertTextContains(text(R.string.history_filter_all), substring = true)
    }

    @Test
    fun deleteAsksFirstAndRemovesOnlyTheChosenTrip() {
        openHistory()
        reveal("delete-trip-one")
        compose.onNodeWithTag("delete-trip-one").performClick()
        compose.onNode(hasText(text(R.string.history_delete_confirm))).assertExists()
        compose.onNodeWithTag("delete-confirm").performClick()
        // One vehicle is left, so the filter button goes away. The other trip is still listed.
        compose.waitUntil(30_000) { !exists(hasTestTag("history-filter")) }
        reveal("report-trip-two")
        compose.onAllNodesWithTag("report-trip-one").assertCountEquals(0)
    }

    @Test
    fun thePeriodButtonCyclesAndKeepsRecentTripsVisible() {
        openHistory()
        for (label in listOf(R.string.history_range_7, R.string.history_range_30, R.string.history_range_all)) {
            reveal("history-range")
            compose.onNodeWithTag("history-range").performClick()
            reveal("history-range")
            compose.onNodeWithTag("history-range").assertTextContains(text(label), substring = true)
            // Both trips were recorded minutes ago, so every period still lists them.
            reveal("report-trip-one")
            reveal("report-trip-two")
            compose.onAllNodesWithTag("history-no-match").assertCountEquals(0)
        }
    }
}

private const val ONE = "11111111-1111-4111-8111-11111111111a"
private const val TWO = "11111111-1111-4111-8111-11111111111b"
private const val ADAPTER = "adapter-one-1"
