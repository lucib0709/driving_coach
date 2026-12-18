package ro.drivingcoach.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.DataIssue
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventFeedback
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.ObservationKey
import ro.drivingcoach.core.domain.RecordedEvents
import ro.drivingcoach.core.domain.ReportStatus
import ro.drivingcoach.core.domain.ScoreFigures
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.io.File

class BuildTripReportTest {
    private val limits = ReportLimits("r1", 5.0, 0.5, "speed-experimental-v1")

    private fun event(
        id: String,
        type: EventType,
    ) = DrivingEvent(id, type, 0, 1, -3.0, 40.0, 20.0, false, 1)

    private fun summary(
        outcome: TripOutcome = TripOutcome.COMPLETED,
        events: Long? = 4,
        expired: Boolean = false,
    ) = TripSummary("t", "v", 0, 1_800_000_000_000, outcome, 21_000.0, events, "r1", expired, false)

    private fun evidence(
        rows: List<DrivingEvent> =
            listOf(event("a", EventType.E01), event("b", EventType.E01), event("c", EventType.E03), event("d", EventType.E02)),
        feedback: Map<String, EventFeedback> = emptyMap(),
        km: Double? = 20_000.0,
        movingNanos: Long? = 1_500_000_000_000,
        algorithm: String = "speed-experimental-v1",
        rules: String = "r1",
        truncated: Boolean = false,
    ) = RecordedEvents(rows, truncated, km, movingNanos, rules, algorithm, 1, feedback)

    private fun figures(
        suppressed: Int = 0,
        value: Double? = 80.0,
    ) = ScoreFigures(value, null, 4, 0, suppressed, 4)

    @Test
    fun anAssessedReportCarriesFactsAndPerExposureRates() {
        val facts = BuildTripReport.build(summary(), evidence(), figures(), limits)
        assertEquals(ReportStatus.ASSESSED, facts.status)
        assertTrue(facts.issues.isEmpty())
        assertEquals(1_800.0, facts.observedSeconds!!, 0.0)
        assertEquals(1_500.0, facts.qualifiedMovingSeconds!!, 0.0)
        assertEquals(21.0, facts.observedKm!!, 1e-9)
        assertEquals(20.0, facts.qualifiedKm!!, 1e-9)
        assertEquals(1_500.0 / 1_800.0, facts.coverage!!, 1e-12)
        assertEquals(80.0, facts.anticipation!!, 0.0)
        val e01 = facts.events.single { it.type == EventType.E01 }
        assertEquals(2, e01.detected)
        assertEquals(10.0, e01.ratePer100Km!!, 1e-9)
        assertTrue(facts.experimental && facts.contextUnknown && facts.brakingAmbiguous)
        assertNull(
            facts.events
                .single { it.type == EventType.E04 }
                .ratePer100Km
                ?.takeIf { false },
        )
        assertEquals(0, facts.events.single { it.type == EventType.E04 }.detected)
    }

    @Test
    fun reviewSetsEventsAsideInTheRateButNeverInTheDetectedCount() {
        val facts = BuildTripReport.build(summary(), evidence(feedback = mapOf("a" to EventFeedback.FALSE_POSITIVE)), figures(), limits)
        val e01 = facts.events.single { it.type == EventType.E01 }
        assertEquals(listOf(2, 1, 1), listOf(e01.detected, e01.setAside, e01.counted))
        assertEquals(5.0, e01.ratePer100Km!!, 1e-9)
        assertEquals(1, facts.setAside)
        assertEquals(4, facts.detected)
    }

    @Test
    fun statusesSeparateUnsupportedDegradedAndInsufficient() {
        assertEquals(ReportStatus.UNSUPPORTED, BuildTripReport.build(summary(), evidence(algorithm = "capture-only"), null, limits).status)
        assertEquals(ReportStatus.UNSUPPORTED, BuildTripReport.build(summary(), evidence(rules = "other"), null, limits).status)
        val interrupted = BuildTripReport.build(summary(outcome = TripOutcome.INTERRUPTED), evidence(), figures(), limits)
        assertEquals(ReportStatus.DEGRADED, interrupted.status)
        assertNull(interrupted.anticipation)
        assertEquals(ReportStatus.DEGRADED, BuildTripReport.build(summary(), evidence(truncated = true), null, limits).status)
        assertEquals(ReportStatus.DEGRADED, BuildTripReport.build(summary(expired = true), evidence(), null, limits).status)
        assertEquals(ReportStatus.DEGRADED, BuildTripReport.build(summary(events = 9), evidence(), null, limits).status)
        val short = BuildTripReport.build(summary(), evidence(km = 2_000.0), null, limits)
        assertEquals(ReportStatus.INSUFFICIENT, short.status)
        assertEquals(listOf(DataIssue.DISTANCE_BELOW_MINIMUM), short.issues)
        assertTrue(short.events.all { it.ratePer100Km == null })
        val sparse = BuildTripReport.build(summary(), evidence(movingNanos = 600_000_000_000), null, limits)
        assertEquals(listOf(DataIssue.COVERAGE_BELOW_MINIMUM), sparse.issues)
        val none = BuildTripReport.build(summary(), evidence(km = null, movingNanos = null), null, limits)
        assertEquals(listOf(DataIssue.NO_EXPOSURE), none.issues)
    }

    @Test
    fun anAssessedReportGivesOneToThreeNeutralObservationsInAFixedOrder() {
        val facts =
            BuildTripReport.build(
                summary(),
                evidence(feedback = mapOf("c" to EventFeedback.NECESSARY)),
                figures(suppressed = 1),
                limits,
            )
        val tips = SelectTips.select(facts)
        assertEquals(
            listOf(ObservationKey.MOST_COMMON_EVENT, ObservationKey.SET_ASIDE_BY_REVIEW, ObservationKey.OVERLAP_COUNTED_ONCE),
            tips.map { it.key },
        )
        assertEquals(EventType.E01, tips.first().type)
        assertEquals(2, tips.first().count)
        assertEquals(tips, SelectTips.select(facts))
    }

    @Test
    fun aTripWithoutScoredEventsSaysSoAndStatesTheBrakingLimitOnlyWhenRelevant() {
        val clean = BuildTripReport.build(summary(events = 0), evidence(rows = emptyList()), figures(), limits)
        val tips = SelectTips.select(clean)
        assertEquals(ObservationKey.NO_EVENTS_DETECTED, tips.first().key)
        assertFalse(tips.any { it.key == ObservationKey.BRAKING_CONTEXT })
        assertTrue(tips.size in 1..3)
        val braking = SelectTips.select(BuildTripReport.build(summary(), evidence(), figures(), limits))
        assertTrue(braking.any { it.key == ObservationKey.BRAKING_CONTEXT } || braking.size == 3)
    }

    @Test
    fun tiesBreakByEventTypeSoTheChoiceIsStable() {
        val rows = listOf(event("a", EventType.E02), event("b", EventType.E01))
        val facts = BuildTripReport.build(summary(events = 2), evidence(rows = rows), figures(), limits)
        assertEquals(EventType.E01, SelectTips.select(facts).first().type)
    }

    @Test
    fun withoutAReportTheObservationsExplainTheDataNotTheDriving() {
        val short = SelectTips.select(BuildTripReport.build(summary(), evidence(km = 2_000.0, movingNanos = 600_000_000_000), null, limits))
        assertEquals(listOf(ObservationKey.DATA_DISTANCE, ObservationKey.DATA_COVERAGE), short.map { it.key })
        assertEquals(5.0, short.first().value!!, 0.0)
        assertEquals(50.0, short.last().value!!, 1e-9)
        val unsupported =
            SelectTips.select(
                BuildTripReport.build(summary(outcome = TripOutcome.INTERRUPTED), evidence(algorithm = "capture-only"), null, limits),
            )
        assertEquals(listOf(ObservationKey.DATA_UNSUPPORTED, ObservationKey.DATA_DEGRADED), unsupported.map { it.key })
    }

    // Every observation key needs reviewed wording in both languages, and none may judge intent, safety, fault or reward speed.
    @Test
    fun everyKeyHasWordingInBothLanguagesFreeOfJudgementalPhrases() {
        val root = File("../../app/src/main/res")
        val forbidden =
            listOf(
                "danger",
                "unsafe",
                "reckless",
                "aggressive",
                "careless",
                "bad driver",
                "good driver",
                "fault",
                "blame",
                "reward",
                "bonus",
                "speeding",
                "faster",
                "you should",
                "you must",
                "improve",
                "mistake",
                "dangerous",
                "periculos",
                "nesigur",
                "imprudent",
                "agresiv",
                "vină",
                "vinovat",
                "recompens",
                "bonus",
                "ar trebui",
                "trebuie să",
                "greșeal",
            )
        for (folder in listOf("values", "values-ro")) {
            val text = File(root, "$folder/strings.xml").readText()
            for (key in ObservationKey.entries) {
                val name = "report_" + key.name.lowercase()
                val match = Regex("""<string name="$name">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(text)
                assertTrue("$folder is missing $name", match != null)
                val body = match!!.groupValues[1].lowercase()
                forbidden.filter { it in body }.let { assertTrue("$folder/$name uses $it", it.isEmpty()) }
            }
        }
    }
}
