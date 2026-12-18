package ro.drivingcoach.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.AnnotationResult
import ro.drivingcoach.core.domain.EventFeedback
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.RecordedEvents
import ro.drivingcoach.core.domain.Rescorer
import ro.drivingcoach.core.domain.ScoreRevision
import ro.drivingcoach.core.domain.SpeedTrace
import ro.drivingcoach.core.domain.TripHistory
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary

class TripExportTest {
    private fun trip(
        id: String,
        vehicle: String,
        start: Long,
        outcome: TripOutcome = TripOutcome.COMPLETED,
        rules: String = "=1.0-abc",
        fusion: FusionSummary? = null,
    ) = TripSummary(id, vehicle, start, 600_000_000_000, outcome, 4_200.5, 3, rules, false, false, fusion)

    @Test
    fun exportsNameNoTripOrVehicleIdentifierAndLabelVehiclesInOrder() {
        val rows =
            listOf(
                trip("trip-uuid-2", "vehicle-uuid-B", 2_000),
                trip("trip-uuid-1", "vehicle-uuid-A", 1_000),
                trip("trip-uuid-3", "vehicle-uuid-A", 3_000, TripOutcome.INTERRUPTED),
            )
        val json = TripExport.json(rows, 10_000)
        val csv = TripExport.csv(rows)
        listOf("uuid", "vehicle-uuid", "trip-uuid").forEach { canary ->
            assertFalse(canary in json)
            assertFalse(canary in csv)
        }
        assertTrue(json.startsWith("""{"format":"coach-trip-export","version":1,"exported_utc":"1970-01-01T00:00:10Z""""))
        assertTrue(""""location_included":false""" in json)
        assertEquals(listOf("v1", "v2", "v1"), Regex(""""vehicle":"(v\d)"""").findAll(json).map { it.groupValues[1] }.toList())
        assertTrue(""""start_utc":"1970-01-01T00:00:01Z"""" in json)
        assertTrue(""""observed_seconds":600.0""" in json)
        assertEquals(4, csv.lines().filter { it.isNotEmpty() }.size)
    }

    @Test
    fun formulaTextAndMissingValuesAreHandledSafely() {
        val csv = TripExport.csv(listOf(trip("a", "v", 1_000, rules = "=HYPERLINK(\"x\")")))
        assertTrue("'=HYPERLINK" in csv.replace("\"\"", "\""))
        val missing = TripSummary("a", "v", 1, null, TripOutcome.INTERRUPTED, null, null, "r", true, true)
        val json = TripExport.json(listOf(missing), 0)
        assertTrue(""""observed_seconds":null,"covered_meters":null,"event_count":null""" in json)
        assertTrue(""""quarantined":true""" in json)
        assertTrue(TripExport.json(emptyList(), 0).endsWith(""""trips":[]}"""))
    }

    @Test
    fun fusionCoverageIsAFractionOfObservedOverSpan() {
        val json = TripExport.json(listOf(trip("a", "v", 1, fusion = FusionSummary(1_000.0, 3_000_000_000, 1_000_000_000))), 0)
        assertTrue(""""fused_meters":1000.0,"fused_coverage":0.75""" in json)
    }

    @Test
    fun previewCountsOutcomesAndDistinctVehicles() {
        val preview = TripExport.preview(listOf(trip("1", "A", 1), trip("2", "B", 2, TripOutcome.INTERRUPTED), trip("3", "A", 3)))
        assertEquals(3, preview.trips)
        assertEquals(2, preview.completed)
        assertEquals(1, preview.interrupted)
        assertEquals(2, preview.vehicles)
    }

    private class Fake(
        var rows: Int,
        val fail: Boolean = false,
    ) : TripHistory {
        override suspend fun recent(
            beforeUtc: Long,
            limit: Int,
        ) = emptyList<TripSummary>()

        override suspend fun details(id: String): RecordedEvents? = null

        override suspend fun annotate(
            id: String,
            eventKey: String,
            choice: EventFeedback?,
            expectedRevision: Int,
            commandId: String,
            rescore: Rescorer,
        ) = AnnotationResult.NotFound

        override suspend fun revisions(id: String) = emptyList<ScoreRevision>()

        override suspend fun delete(id: String) = false

        override suspend fun speedTrace(
            id: String,
            maxSamples: Int,
        ): SpeedTrace? = null

        override suspend fun all(max: Int) = emptyList<TripSummary>()

        override suspend fun deleteAll(): Int {
            check(!fail)
            return rows.also { rows = 0 }
        }

        val perVehicle = mutableMapOf<String, Int>()

        override suspend fun deleteForVehicle(vehicleId: String): Int {
            check(!fail)
            return (perVehicle.remove(vehicleId) ?: 0).also { rows -= it }
        }
    }

    @Test
    fun eraseIsRefusedWhileRecordingAndRunsExtraStepsOnlyAfterTheTripsAreGone() =
        runBlocking {
            val history = Fake(4)
            val steps = mutableListOf<String>()
            var busy = true
            val eraser = DataEraser(history, { busy }, listOf({ steps += "drafts:${history.rows}" }))
            assertEquals(EraseOutcome.REFUSED_RECORDING, eraser.eraseTrips())
            assertEquals(4, history.rows)
            assertTrue(steps.isEmpty())
            busy = false
            assertEquals(EraseOutcome.DONE, eraser.eraseTrips())
            assertEquals(4, eraser.removed)
            assertEquals(listOf("drafts:0"), steps)
            Unit
        }

    @Test
    fun aFailureIsReportedAndSkipsTheExtraSteps() =
        runBlocking {
            val steps = mutableListOf<String>()
            val eraser = DataEraser(Fake(1, fail = true), { false }, listOf({ steps += "x" }))
            assertEquals(EraseOutcome.FAILED, eraser.eraseTrips())
            assertTrue(steps.isEmpty())
            Unit
        }

    @Test
    fun vehicleErasureRunsTripsThenGarageThenFingerprintAndRefusesWhileRecording() =
        runBlocking {
            val history = Fake(5).apply { perVehicle[CAR] = 3 }
            val steps = mutableListOf<String>()
            var busy = true
            val eraser =
                VehicleEraser(
                    history,
                    { busy },
                    { id, at -> steps += "garage:${id.value}@$at:${history.rows}" },
                    { steps += "key:${it.value}" },
                    { 42L },
                )
            assertEquals(EraseOutcome.REFUSED_RECORDING, eraser.erase(InstanceId(CAR)))
            assertTrue(steps.isEmpty())
            assertEquals(5, history.rows)
            busy = false
            assertEquals(EraseOutcome.DONE, eraser.erase(InstanceId(CAR)))
            assertEquals(3, eraser.removedTrips)
            // Trips go first, so a stop part way never leaves trips pointing at a vehicle that is gone.
            assertEquals(listOf("garage:$CAR@42:2", "key:$CAR"), steps)
            assertEquals(2, history.rows)
            Unit
        }

    @Test
    fun vehicleErasureCanBeRepeatedAfterAnInterruption() =
        runBlocking {
            val history = Fake(2).apply { perVehicle[CAR] = 2 }
            val steps = mutableListOf<String>()
            var failGarage = true
            val eraser =
                VehicleEraser(
                    history,
                    { false },
                    { _, _ ->
                        if (failGarage) error("process stopped")
                        steps += "garage"
                    },
                    { steps += "key" },
                    { 1L },
                )
            assertEquals(EraseOutcome.FAILED, eraser.erase(InstanceId(CAR)))
            assertTrue(steps.isEmpty())
            failGarage = false
            assertEquals(EraseOutcome.DONE, eraser.erase(InstanceId(CAR)))
            assertEquals(listOf("garage", "key"), steps)
            assertEquals(0, history.rows)
            Unit
        }
}

private const val CAR = "11111111-1111-4111-8111-111111111111"
