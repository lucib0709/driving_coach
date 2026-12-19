package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.time.LocalDate
import java.time.ZoneId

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

// One group of trips that may be added together: same vehicle and same rule version. Nothing else is mixed in.
data class Cohort(
    val vehicleId: String,
    val rules: String,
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
            .groupBy { Cohort(it.vehicleId, it.rules) }
            .map { (cohort, members) ->
                val used =
                    members.filter {
                        it.outcome == TripOutcome.COMPLETED &&
                            !it.quarantined &&
                            it.distanceMeters?.let { d -> d.isFinite() && d >= 0 } == true &&
                            it.eventCount != null
                    }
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
            }.sortedWith(compareByDescending<CohortStats> { it.usedTrips }.thenBy { it.cohort.vehicleId }.thenBy { it.cohort.rules })
    }
}
