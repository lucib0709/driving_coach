package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.TripHistory
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripSummary
import java.time.Instant

// A cell that a spreadsheet could read as a formula gets a leading apostrophe, and quotes are doubled.
object CsvCell {
    fun of(raw: String): String {
        val guarded = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r") "'$raw" else raw
        return if (guarded.any { it in ",\"\n\r" }) "\"" + guarded.replace("\"", "\"\"") + "\"" else guarded
    }
}

// Default export of local trips. Trip and vehicle identifiers, driver names, locations and raw motion are never written.
// Vehicles appear only as "v1", "v2" in order of first appearance so exports can be grouped without naming a car.
object TripExport {
    const val FORMAT = "coach-trip-export"
    const val VERSION = 1

    class Preview(
        val trips: Int,
        val completed: Int,
        val interrupted: Int,
        val vehicles: Int,
    )

    fun preview(rows: List<TripSummary>) =
        Preview(
            rows.size,
            rows.count { it.outcome == TripOutcome.COMPLETED },
            rows.count { it.outcome == TripOutcome.INTERRUPTED },
            rows.map { it.vehicleId }.distinct().size,
        )

    private class Row(
        val start: String,
        val vehicle: String,
        val outcome: String,
        val seconds: Double?,
        val meters: Double?,
        val events: Long?,
        val rules: String,
        val rawExpired: Boolean,
        val quarantined: Boolean,
        val fusedMeters: Double?,
        val fusedCoverage: Double?,
    )

    private fun rows(summaries: List<TripSummary>): List<Row> {
        val labels = LinkedHashMap<String, String>()
        return summaries.sortedWith(compareBy<TripSummary> { it.startUtc }.thenBy { it.id }).map {
            val label = labels.getOrPut(it.vehicleId) { "v${labels.size + 1}" }
            val fusion = it.fusion
            val span = fusion?.let { f -> f.observedNanos + f.unknownNanos }
            Row(
                Instant.ofEpochMilli(it.startUtc).toString(),
                label,
                it.outcome.name,
                it.observedNanos?.let { nanos -> nanos / 1e9 }?.finite(),
                it.distanceMeters?.finite(),
                it.eventCount,
                it.rules,
                it.rawExpired,
                it.quarantined,
                fusion?.distanceMeters?.finite(),
                if (fusion == null || span == null || span == 0L) null else fusion.observedNanos.toDouble() / span,
            )
        }
    }

    private fun Double.finite(): Double? = takeIf { it.isFinite() }

    fun json(
        summaries: List<TripSummary>,
        exportedAtUtc: Long,
    ): String {
        val body =
            rows(summaries).joinToString(",") {
                listOf(
                    "\"start_utc\":\"${it.start}\"",
                    "\"vehicle\":\"${it.vehicle}\"",
                    "\"outcome\":\"${it.outcome}\"",
                    "\"observed_seconds\":${num(it.seconds)}",
                    "\"covered_meters\":${num(it.meters)}",
                    "\"event_count\":${it.events ?: "null"}",
                    "\"rules\":\"${escape(it.rules)}\"",
                    "\"raw_expired\":${it.rawExpired}",
                    "\"quarantined\":${it.quarantined}",
                    "\"fused_meters\":${num(it.fusedMeters)}",
                    "\"fused_coverage\":${num(it.fusedCoverage)}",
                ).joinToString(",", "{", "}")
            }
        val stamp = Instant.ofEpochMilli(exportedAtUtc)
        val units = """"units":{"time":"seconds","distance":"meters"}"""
        return """{"format":"$FORMAT","version":$VERSION,"exported_utc":"$stamp",$units,"location_included":false,"trips":[$body]}"""
    }

    fun csv(summaries: List<TripSummary>): String =
        buildString {
            appendLine(
                "start_utc,vehicle,outcome,observed_seconds,covered_meters,event_count,rules,raw_expired,quarantined,fused_meters,fused_coverage",
            )
            for (row in rows(summaries)) {
                appendLine(
                    listOf(
                        row.start,
                        row.vehicle,
                        row.outcome,
                        row.seconds?.toString().orEmpty(),
                        row.meters?.toString().orEmpty(),
                        row.events?.toString().orEmpty(),
                        row.rules,
                        row.rawExpired.toString(),
                        row.quarantined.toString(),
                        row.fusedMeters?.toString().orEmpty(),
                        row.fusedCoverage?.toString().orEmpty(),
                    ).joinToString(",") { CsvCell.of(it) },
                )
            }
        }

    private fun num(value: Double?) = value?.toString() ?: "null"

    private fun escape(text: String) = text.filter { it.code in 0x20..0x7E && it != '"' && it != '\\' }
}

enum class EraseOutcome { DONE, REFUSED_RECORDING, FAILED }

// Erases local trip data only while nothing is recording. Extra steps (saved drafts, caches) run after the trips are gone.
// Removes one vehicle: its closed trips first, then the garage entry (which clears a matching selection and its capability
// records), then the local identity fingerprint. Each step is idempotent, so running it again after an interruption finishes the job.
// A trip that is not yet closed is never touched, and nothing runs while any trip records. Adapters and drivers belong to the
// person, not the car, and stay.
class VehicleEraser(
    private val history: TripHistory,
    private val recording: () -> Boolean,
    private val removeVehicle: suspend (InstanceId, Long) -> Unit,
    private val forgetIdentity: suspend (InstanceId) -> Unit,
    private val now: () -> Long,
) {
    var removedTrips = 0
        private set

    suspend fun erase(vehicle: InstanceId): EraseOutcome {
        if (recording()) return EraseOutcome.REFUSED_RECORDING
        return try {
            removedTrips = history.deleteForVehicle(vehicle.value)
            removeVehicle(vehicle, now())
            forgetIdentity(vehicle)
            EraseOutcome.DONE
        } catch (failure: kotlinx.coroutines.CancellationException) {
            throw failure
        } catch (_: Exception) {
            EraseOutcome.FAILED
        }
    }
}

class DataEraser(
    private val history: TripHistory,
    private val recording: () -> Boolean,
    private val alsoErase: List<suspend () -> Unit> = emptyList(),
) {
    var removed = 0
        private set

    suspend fun eraseTrips(): EraseOutcome {
        if (recording()) return EraseOutcome.REFUSED_RECORDING
        return try {
            removed = history.deleteAll()
            alsoErase.forEach { it() }
            EraseOutcome.DONE
        } catch (failure: kotlinx.coroutines.CancellationException) {
            throw failure
        } catch (_: Exception) {
            EraseOutcome.FAILED
        }
    }
}
