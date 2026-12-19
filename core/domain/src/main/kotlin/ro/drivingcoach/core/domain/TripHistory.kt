package ro.drivingcoach.core.domain

data class TripSummary(
    val id: String,
    val vehicleId: String,
    val startUtc: Long,
    val observedNanos: Long?,
    val outcome: TripOutcome,
    val distanceMeters: Double?,
    val eventCount: Long?,
    val rules: String,
    val rawExpired: Boolean,
    val quarantined: Boolean,
    val fusion: FusionSummary? = null,
    // What produced the figures besides the rules: decoder, scoring algorithm, vehicle profile snapshot and distance source.
    // Trips with a different source are never added together. Empty means unknown and only matches other unknown trips.
    val source: String = "",
)

// One speed reading in km/h at a continuous time. Breaks are instants where continuity is not known: a reported gap,
// a new recording segment, or readings that could not be read back. A sample at or after a break starts a new run.
data class SpeedSample(
    val atNanos: Long,
    val kmh: Double,
)

data class SpeedTrace(
    val samples: List<SpeedSample>,
    val breaks: List<Long>,
    // True when some readings were missing or unreadable, or the sample limit was reached.
    val incomplete: Boolean,
)

enum class EventFeedback { NECESSARY, FALSE_POSITIVE }

// What a score looked like at one point. Raw counts never change; excluded and suppressed show what was left out.
data class ScoreFigures(
    val anticipation: Double?,
    // Why there is no anticipation value, in the pinned rules' words. Null when a value exists.
    val unassessedReason: String?,
    val included: Int,
    val excluded: Int,
    val suppressed: Int,
    val raw: Int,
)

// One immutable audit entry. The reason is the fixed choice itself (a null choice is an undo), never free text.
data class ScoreRevision(
    val tripId: String,
    val revision: Int,
    val supersedes: Int?,
    val commandId: String,
    val eventKey: String,
    val choice: EventFeedback?,
    val atMillis: Long,
    val rules: String,
    val before: ScoreFigures,
    val after: ScoreFigures,
)

// Recomputes figures from stored evidence and the pinned rules. Returns null when that is not possible (other rule version,
// capture-only algorithm, truncated evidence), in which case history must not change.
fun interface Rescorer {
    fun figures(
        evidence: RecordedEvents,
        feedback: Map<String, EventFeedback>,
    ): ScoreFigures?
}

sealed interface AnnotationResult {
    data class Applied(
        val revision: Int,
    ) : AnnotationResult

    // The same command arrived again. Nothing was written.
    data class Duplicate(
        val revision: Int,
    ) : AnnotationResult

    // The event already had this choice.
    data class Unchanged(
        val revision: Int,
    ) : AnnotationResult

    // Another edit landed first. Reload before trying again.
    data class Conflict(
        val current: Int,
    ) : AnnotationResult

    data object Unavailable : AnnotationResult

    data object NotFound : AnnotationResult
}

data class RecordedEvents(
    val rows: List<DrivingEvent>,
    val limitReached: Boolean,
    val eligibleDistanceMeters: Double?,
    val eligibleMovingNanos: Long?,
    val rules: String,
    val algorithm: String,
    val segments: Long,
    val feedback: Map<String, EventFeedback>,
    // Number of score revisions already appended for this trip. A new annotation must name it to be accepted.
    val revision: Int = 0,
)

interface TripHistory {
    suspend fun recent(
        beforeUtc: Long,
        limit: Int,
    ): List<TripSummary>

    suspend fun details(id: String): RecordedEvents?

    // Vehicle speed readings kept for this trip, oldest first. Null when the detailed readings are gone or never existed.
    suspend fun speedTrace(
        id: String,
        maxSamples: Int = 50_000,
    ): SpeedTrace?

    // Appends one annotation and its audit entry together, or changes nothing. See AnnotationResult.
    suspend fun annotate(
        id: String,
        eventKey: String,
        choice: EventFeedback?,
        expectedRevision: Int,
        commandId: String,
        rescore: Rescorer,
    ): AnnotationResult

    // Oldest first. Revision 1 carries the original figures as its "before".
    suspend fun revisions(id: String): List<ScoreRevision>

    suspend fun delete(id: String): Boolean

    // Every closed trip, newest first, up to a fixed cap. Used for export previews and exports.
    suspend fun all(max: Int = 5_000): List<TripSummary>

    // Removes every closed trip with its chunks, events, feedback and fusion figures. A trip still recording is left alone.
    suspend fun deleteAll(): Int

    // Removes every closed trip recorded for one vehicle, with the same evidence as deleteAll. Other vehicles' trips stay.
    suspend fun deleteForVehicle(vehicleId: String): Int
}
