package ro.drivingcoach.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.time.LocalDate
import java.time.ZoneId

class CompareTripsTest {
    private fun trip(
        id: String,
        vehicle: String = "A",
        start: Long = 0,
        meters: Double? = 10_000.0,
        events: Long? = 2,
        rules: String = "r1",
        outcome: TripOutcome = TripOutcome.COMPLETED,
        quarantined: Boolean = false,
        source: String = "",
    ) = TripSummary(id, vehicle, start, 600_000_000_000, outcome, meters, events, rules, false, quarantined, null, source)

    @Test
    fun theRateIsTotalEventsOverTotalDistanceNotAnAverageOfTripRates() {
        // 1 event over 1 km and 9 events over 99 km: a mean of rates would give 505, the direct sum gives 10 per 100 km.
        val stats =
            CompareTrips
                .cohorts(
                    listOf(trip("a", meters = 1_000.0, events = 1), trip("b", meters = 99_000.0, events = 9)),
                    5.0,
                ).single()
        assertEquals(10.0, stats.ratePer100Km!!, 1e-9)
        assertEquals(2, stats.usedTrips)
        assertEquals(100_000.0, stats.distanceMeters, 0.0)
        assertEquals(1_200_000_000_000, stats.observedNanos)
    }

    @Test
    fun differentVehiclesAndRuleVersionsNeverCombine() {
        val rows = listOf(trip("1"), trip("2", vehicle = "B"), trip("3", rules = "r2"), trip("4"))
        val stats = CompareTrips.cohorts(rows, 1.0)
        assertEquals(3, stats.size)
        assertEquals(2, stats.first().usedTrips)
        assertEquals(setOf(Cohort("A", "r1"), Cohort("B", "r1"), Cohort("A", "r2")), stats.map { it.cohort }.toSet())
    }

    @Test
    fun incompleteQuarantinedAndUnmeasuredTripsStayOutOfTheSums() {
        val rows =
            listOf(
                trip("ok"),
                trip("cut", outcome = TripOutcome.INTERRUPTED),
                trip("bad", quarantined = true),
                trip("nodist", meters = null),
                trip("noevents", events = null),
            )
        val stats = CompareTrips.cohorts(rows, 1.0).single()
        assertEquals(5, stats.trips)
        assertEquals(1, stats.usedTrips)
        assertEquals(10_000.0, stats.distanceMeters, 0.0)
        assertEquals(2L, stats.events)
    }

    @Test
    fun tooLittleDistanceGivesNoRateAndEmptyHistoryGivesNothing() {
        assertNull(CompareTrips.cohorts(listOf(trip("a", meters = 1_000.0)), 5.0).single().ratePer100Km)
        assertNotNull(CompareTrips.cohorts(listOf(trip("a", meters = 5_000.0)), 5.0).single().ratePer100Km)
        assertNull(CompareTrips.cohorts(listOf(trip("a", meters = 0.0, events = 0)), 0.0).single().ratePer100Km)
        assertTrue(CompareTrips.cohorts(emptyList(), 5.0).isEmpty())
    }

    @Test
    fun filtersReturnOnlyRequestedRowsAndKeepTiedTimestamps() {
        val rows = listOf(trip("1", start = 100), trip("2", "B", start = 100), trip("3", start = 200), trip("4", start = 300))
        assertEquals(listOf("1", "3", "4"), CompareTrips.filter(rows, HistoryFilter(vehicleId = "A")).map { it.id })
        assertEquals(listOf("1", "2", "3"), CompareTrips.filter(rows, HistoryFilter(fromUtc = 100, untilUtc = 300)).map { it.id })
        assertEquals(listOf("3"), CompareTrips.filter(rows, HistoryFilter("A", 150, 300)).map { it.id })
        assertEquals(rows, CompareTrips.filter(rows, HistoryFilter()))
        assertTrue(CompareTrips.filter(emptyList(), HistoryFilter("A")).isEmpty())
    }

    @Test
    fun localDayBoundariesFollowTheZoneAcrossDaylightSavingChanges() {
        val zone = ZoneId.of("Europe/Bucharest")
        // 2026-03-29 has 23 hours in Bucharest (clocks go forward at 03:00). 2026-10-25 has 25 hours.
        val spring = HistoryFilter.localDays(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 3, 29), zone)
        assertEquals(23 * 3_600_000L, spring.untilUtc!! - spring.fromUtc!!)
        val autumn = HistoryFilter.localDays(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 25), zone)
        assertEquals(25 * 3_600_000L, autumn.untilUtc!! - autumn.fromUtc!!)
        val span = HistoryFilter.localDays(LocalDate.of(2026, 3, 28), LocalDate.of(2026, 3, 30), zone)
        assertEquals((24 + 23 + 24) * 3_600_000L, span.untilUtc!! - span.fromUtc!!)
        // The last instant of the day belongs to it and the next instant does not.
        val rows = listOf(trip("in", start = spring.untilUtc!! - 1), trip("out", start = spring.untilUtc!!))
        assertEquals(listOf("in"), CompareTrips.filter(rows, spring).map { it.id })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aReversedDateRangeIsRejected() {
        HistoryFilter.localDays(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 1), ZoneId.of("UTC"))
    }

    @Test
    fun lastDaysCoversTodayAndTheDaysBeforeItAndKeepsTheVehicleFilter() {
        val zone = ZoneId.of("Europe/Bucharest")
        val today = LocalDate.of(2026, 3, 30)
        val week = HistoryFilter.lastDays(7, today, zone, "B")
        // 2026-03-24 to 2026-03-30, with the 23-hour day on the 29th inside the span.
        assertEquals(HistoryFilter.localDays(LocalDate.of(2026, 3, 24), today, zone, "B"), week)
        assertEquals((6 * 24 + 23) * 3_600_000L, week.untilUtc!! - week.fromUtc!!)
        assertEquals(HistoryFilter.localDays(today, today, zone), HistoryFilter.lastDays(1, today, zone))
        val rows = listOf(trip("old", vehicle = "B", start = week.fromUtc!! - 1), trip("edge", vehicle = "B", start = week.fromUtc!!))
        assertEquals(listOf("edge"), CompareTrips.filter(rows, week).map { it.id })
    }

    @Test(expected = IllegalArgumentException::class)
    fun lastDaysNeedsAtLeastOneDay() {
        HistoryFilter.lastDays(0, LocalDate.of(2026, 1, 1), ZoneId.of("UTC"))
    }

    @Test
    fun thousandsOfRecordsMatchADirectSumAndStayFast() {
        val rows =
            (0 until 5_000).map {
                trip(
                    "t$it",
                    vehicle = if (it % 2 == 0) "A" else "B",
                    start = (it / 3) * 1_000L,
                    meters = 1_000.0 + it % 7 * 100,
                    events = (it % 5).toLong(),
                )
            }
        val started = System.nanoTime()
        val stats = CompareTrips.cohorts(rows, 5.0)
        val filtered = CompareTrips.filter(rows, HistoryFilter("A", 100_000, 900_000))
        val millis = (System.nanoTime() - started) / 1_000_000
        assertEquals(2, stats.size)
        for (cohort in stats) {
            val own = rows.filter { it.vehicleId == cohort.cohort.vehicleId }
            assertEquals(own.sumOf { it.distanceMeters!! }, cohort.distanceMeters, 1e-6)
            assertEquals(own.sumOf { it.eventCount!! }, cohort.events)
            assertEquals(own.sumOf { it.eventCount!! } * 100_000.0 / own.sumOf { it.distanceMeters!! }, cohort.ratePer100Km!!, 1e-9)
        }
        assertTrue(filtered.all { it.vehicleId == "A" && it.startUtc in 100_000 until 900_000 })
        assertTrue("took $millis ms", millis < 2_000)
    }

    @Test
    fun aDeletedTripLeavesTheOthersTotalsExactlyAsADirectSumWithoutIt() {
        val all =
            listOf(
                trip("a", meters = 4_000.0, events = 1),
                trip("b", meters = 6_000.0, events = 4),
                trip("c", meters = 10_000.0, events = 0),
            )
        val without = CompareTrips.cohorts(all.filter { it.id != "b" }, 5.0).single()
        assertEquals(14_000.0, without.distanceMeters, 0.0)
        assertEquals(1L, without.events)
        assertEquals(1 * 100_000.0 / 14_000.0, without.ratePer100Km!!, 1e-9)
    }

    @Test
    fun weeklyTrendUsesOneCohortAndWeekTotalsNotAveragesOfTripRates() {
        val zone = ZoneId.of("Europe/Bucharest")

        fun at(
            day: LocalDate,
            hour: Int = 12,
        ) = day
            .atTime(hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        val rows =
            listOf(
                // Week of 2026-03-23: 1 event over 1 km and 9 over 99 km give 10 per 100 km, not a mean of rates.
                trip("a", start = at(LocalDate.of(2026, 3, 23)), meters = 1_000.0, events = 1),
                trip("b", start = at(LocalDate.of(2026, 3, 29), 23), meters = 99_000.0, events = 9),
                // Sunday night local time still belongs to the week that began on Monday the 23rd, and Monday 00:30 to the next.
                trip("c", start = at(LocalDate.of(2026, 3, 30)) - 11 * 3_600_000L, meters = 2_000.0, events = 1),
                trip("other-vehicle", vehicle = "B", start = at(LocalDate.of(2026, 3, 24)), meters = 50_000.0, events = 50),
                trip("other-rules", rules = "r2", start = at(LocalDate.of(2026, 3, 24)), meters = 50_000.0, events = 50),
                trip(
                    "interrupted",
                    outcome = TripOutcome.INTERRUPTED,
                    start = at(LocalDate.of(2026, 3, 24)),
                    meters = 50_000.0,
                    events = 50,
                ),
            )
        val trend = CompareTrips.trend(rows, Cohort("A", "r1"), zone, 5.0, 8)
        assertEquals(listOf(LocalDate.of(2026, 3, 23), LocalDate.of(2026, 3, 30)), trend.map { it.weekStart })
        assertEquals(10.0, trend[0].ratePer100Km!!, 1e-9)
        assertEquals(2, trend[0].trips)
        // 2 km is under the minimum, so the second week has totals but no rate.
        assertEquals(1, trend[1].trips)
        assertNull(trend[1].ratePer100Km)
        assertEquals(2_000.0, trend[1].distanceMeters, 0.0)
        assertEquals(listOf(LocalDate.of(2026, 3, 30)), CompareTrips.trend(rows, Cohort("A", "r1"), zone, 5.0, 1).map { it.weekStart })
        assertTrue(CompareTrips.trend(emptyList(), Cohort("A", "r1"), zone, 5.0, 8).isEmpty())
    }

    @Test
    fun trendLayoutKeepsEmptyWeeksBlankAndWithheldRatesApart() {
        fun point(
            week: LocalDate,
            rate: Double?,
        ) = TrendPoint(week, 1, 10_000.0, 1, rate)
        assertNull(TrendShape.layout(emptyList()))
        val start = LocalDate.of(2026, 3, 2)
        val layout =
            TrendShape.layout(
                listOf(point(start.plusWeeks(3), null), point(start, 4.0), point(start.plusWeeks(1), 12.5)),
            )!!
        // Input order does not matter. Week 2 has no trips, so it has no slot and the axis still spans four weeks.
        assertEquals(4, layout.weeks)
        assertEquals(listOf(0, 1, 3), layout.slots.map { it.week })
        assertEquals(listOf(4.0, 12.5, null), layout.slots.map { it.rate })
        assertEquals(12.5, layout.maxRate, 0.0)
        // All rates withheld: the scale is zero and nothing is drawn as a bar.
        assertEquals(0.0, TrendShape.layout(listOf(point(start, null)))!!.maxRate, 0.0)
        assertEquals(1, TrendShape.layout(listOf(point(start, null)))!!.weeks)
    }

    @Test
    fun tripsFromDifferentSourcesNeverShareACohortOrATrendEvenWithTheSameVehicleAndRules() {
        val zone = ZoneId.of("UTC")
        val rows =
            listOf(
                trip("a", meters = 10_000.0, events = 1, source = "decoder:1|algorithm:1"),
                trip("b", meters = 10_000.0, events = 1, source = "decoder:1|algorithm:1"),
                trip("c", meters = 10_000.0, events = 9, source = "decoder:2|algorithm:1"),
                trip("unknown", meters = 10_000.0, events = 5),
            )
        val stats = CompareTrips.cohorts(rows, 5.0)
        assertEquals(3, stats.size)
        val first = stats.single { it.cohort.source == "decoder:1|algorithm:1" }
        assertEquals(2, first.usedTrips)
        assertEquals(10.0, first.ratePer100Km!!, 1e-9)
        assertEquals(90.0, stats.single { it.cohort.source == "decoder:2|algorithm:1" }.ratePer100Km!!, 1e-9)
        // Trips with no recorded source only meet each other.
        assertEquals(1, stats.single { it.cohort.source.isEmpty() }.usedTrips)
        val trend = CompareTrips.trend(rows, first.cohort, zone, 5.0, 8)
        assertEquals(2, trend.single().trips)
        assertEquals(10.0, trend.single().ratePer100Km!!, 1e-9)
    }
}
