package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// Rows are kept when every set field matches. Dates are half-open UTC ranges: from is inclusive, until is exclusive.
data class HistoryFilter(
    val vehicleId: String? = null,
    val fromUtc: Long? = null,
    val untilUtc: Long? = null,
) {
    companion object {
        // Local calendar days translated to UTC instants with the zone's rules, so a day that is 23 or 25 hours long is exact.
        fun localDays(
            first: LocalDate,
            last: LocalDate,
            zone: ZoneId,
            vehicleId: String? = null,
        ): HistoryFilter {
            require(!last.isBefore(first))
            return HistoryFilter(
                vehicleId,
                first.atStartOfDay(zone).toInstant().toEpochMilli(),
                last
                    .plusDays(1)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli(),
            )
        }

        // The last n local calendar days up to and including today, so "last 7 days" is today and the six days before it.
        fun lastDays(
            days: Int,
            today: LocalDate,
            zone: ZoneId,
            vehicleId: String? = null,
        ): HistoryFilter {
            require(days >= 1)
            return localDays(today.minusDays(days - 1L), today, zone, vehicleId)
        }
    }
}

// One group of trips that may be added together: same vehicle, rule version and source. Nothing else is mixed in.
// Demo readings are never recorded, so they cannot reach a cohort at all.
data class Cohort(
    val vehicleId: String,
    val rules: String,
    val source: String = "",
)

data class CohortStats(
    val cohort: Cohort,
    val trips: Int,
    // Completed, unquarantined trips with a measured distance and event count. Only these enter the sums.
    val usedTrips: Int,
    val distanceMeters: Double,
    val observedNanos: Long,
    val events: Long,
    // Events per 100 km as total events over total distance, never an average of per-trip rates. Null when distance is too short.
    val ratePer100Km: Double?,
    val minimumKm: Double,
)

object CompareTrips {
    fun filter(
        rows: List<TripSummary>,
        filter: HistoryFilter,
    ): List<TripSummary> =
        rows.filter {
            (filter.vehicleId == null || it.vehicleId == filter.vehicleId) &&
                (filter.fromUtc == null || it.startUtc >= filter.fromUtc) &&
                (filter.untilUtc == null || it.startUtc < filter.untilUtc)
        }

    fun cohorts(
        rows: List<TripSummary>,
        minimumKm: Double,
    ): List<CohortStats> {
        require(minimumKm.isFinite() && minimumKm >= 0)
        return rows
            .groupBy { Cohort(it.vehicleId, it.rules, it.source) }
            .map { (cohort, members) ->
                val used = members.filter(::isUsable)
                val meters = used.sumOf { checkNotNull(it.distanceMeters) }
                val events = used.sumOf { checkNotNull(it.eventCount) }
                CohortStats(
                    cohort,
                    members.size,
                    used.size,
                    meters,
                    used.sumOf { it.observedNanos ?: 0L },
                    events,
                    if (used.isNotEmpty() && meters / 1000.0 >= minimumKm && meters > 0) events * 100_000.0 / meters else null,
                    minimumKm,
                )
            }.sortedWith(
                compareByDescending<CohortStats> {
                    it.usedTrips
                }.thenBy { it.cohort.vehicleId }.thenBy { it.cohort.rules }.thenBy { it.cohort.source },
            )
    }

    // Completed, unquarantined trips with a measured distance and event count are the only ones that enter any sum.
    private fun isUsable(trip: TripSummary): Boolean =
        trip.outcome == TripOutcome.COMPLETED &&
            !trip.quarantined &&
            trip.distanceMeters?.let { it.isFinite() && it >= 0 } == true &&
            trip.eventCount != null

    // Calendar weeks (Monday first, in the given zone) for one cohort only, oldest first, newest `weeks` that have trips.
    // Each week's rate is that week's total events over its total distance and is withheld below the minimum distance.
    fun trend(
        rows: List<TripSummary>,
        cohort: Cohort,
        zone: ZoneId,
        minimumKm: Double,
        weeks: Int,
    ): List<TrendPoint> {
        require(minimumKm.isFinite() && minimumKm >= 0 && weeks >= 1)
        return rows
            .filter { it.vehicleId == cohort.vehicleId && it.rules == cohort.rules && it.source == cohort.source && isUsable(it) }
            .groupBy {
                Instant
                    .ofEpochMilli(it.startUtc)
                    .atZone(zone)
                    .toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            }.map { (week, members) ->
                val meters = members.sumOf { checkNotNull(it.distanceMeters) }
                val events = members.sumOf { checkNotNull(it.eventCount) }
                TrendPoint(
                    week,
                    members.size,
                    meters,
                    events,
                    if (meters / 1000.0 >= minimumKm &&
                        meters > 0
                    ) {
                        events * 100_000.0 / meters
                    } else {
                        null
                    },
                )
            }.sortedBy { it.weekStart }
            .takeLast(weeks)
    }
}

data class TrendPoint(
    val weekStart: LocalDate,
    val trips: Int,
    val distanceMeters: Double,
    val events: Long,
    val ratePer100Km: Double?,
)

// Where each week sits on a time axis. Weeks without comparable trips stay blank so a gap is not drawn as a lower rate.
data class TrendSlot(
    val week: Int,
    val rate: Double?,
)

data class TrendLayout(
    val weeks: Int,
    val maxRate: Double,
    val slots: List<TrendSlot>,
)

object TrendShape {
    fun layout(points: List<TrendPoint>): TrendLayout? {
        if (points.isEmpty()) return null
        val sorted = points.sortedBy { it.weekStart }
        val first = sorted.first().weekStart
        val slots =
            sorted.map { point ->
                TrendSlot(ChronoUnit.WEEKS.between(first, point.weekStart).toInt(), point.ratePer100Km)
            }
        return TrendLayout(slots.last().week + 1, slots.mapNotNull { it.rate }.maxOrNull() ?: 0.0, slots)
    }
}
