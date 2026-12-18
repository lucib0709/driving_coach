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
}
