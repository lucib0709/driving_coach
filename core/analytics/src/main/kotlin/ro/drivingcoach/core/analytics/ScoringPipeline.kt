package ro.drivingcoach.core.analytics

import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.QualityLimits
import ro.drivingcoach.core.domain.ScoreWeights

enum class AnnotationKind { NECESSARY, FALSE_POSITIVE }

// Append-only audit entries. Undo is a new entry, so earlier decisions remain visible.
data class Annotation(
    val eventId: String,
    val kind: AnnotationKind,
    val revoked: Boolean,
)

class AnnotationLedger(
    entries: List<Annotation> = emptyList(),
) {
    private val entries = entries.toMutableList()

    fun annotate(
        eventId: String,
        kind: AnnotationKind,
    ) {
        entries += Annotation(eventId, kind, revoked = false)
    }

    // Undo marks the latest active annotation of this event revoked, keeping the original entry.
    fun undo(eventId: String) {
        val active = entries.indexOfLast { it.eventId == eventId && !it.revoked }
        require(active >= 0) { "no active annotation for $eventId" }
        val original = entries[active]
        entries += Annotation(eventId, original.kind, revoked = true)
    }

    fun active(): Map<String, AnnotationKind> {
        val byEvent = LinkedHashMap<String, AnnotationKind>()
        for (entry in entries) {
            if (entry.revoked) byEvent.remove(entry.eventId) else byEvent[entry.eventId] = entry.kind
        }
        return byEvent
    }

    fun snapshot(): List<Annotation> = entries.toList()
}

data class Excluded(
    val eventId: String,
    val reason: AnnotationKind,
)

data class Suppressed(
    val eventId: String,
    val by: String,
)

data class ScoringResult(
    val report: ScoreReport,
    val included: List<DrivingEvent>,
    val excluded: List<Excluded>,
    val suppressed: List<Suppressed>,
)

// Order is fixed: exclusions first, then E03/E05 overlap resolution, then scoring. Raw events are never modified.
object ScoringPipeline {
    fun run(
        events: List<DrivingEvent>,
        exposure: Exposure,
        weights: ScoreWeights,
        limits: QualityLimits,
        annotations: AnnotationLedger,
    ): ScoringResult {
        val active = annotations.active()
        val excluded = events.filter { it.id in active }.map { Excluded(it.id, active.getValue(it.id)) }
        val remaining = events.filter { it.id !in active }
        val (kept, suppressed) = resolveOverlaps(remaining, weights)
        val report = DrivingScoreCalculator.score(kept, exposure, weights, limits)
        return ScoringResult(report, kept, excluded, suppressed)
    }

    // Higher weight wins, then earlier onset, then lexical ID. Only intersecting lower-priority occurrences are suppressed.
    // Intervals are half-open, so touching intervals do not intersect.
    private fun resolveOverlaps(
        events: List<DrivingEvent>,
        weights: ScoreWeights,
    ): Pair<List<DrivingEvent>, List<Suppressed>> {
        fun weight(event: DrivingEvent): Double = weights.anticipation[event.type] ?: weights.smoothness[event.type] ?: 0.0
        val overlapping = events.filter { it.type == EventType.E03 || it.type == EventType.E05 }
        val ordered =
            overlapping.sortedWith(
                compareByDescending<DrivingEvent> { weight(it) }
                    .thenBy { it.startNanos }
                    .thenBy { it.id },
            )
        val keptOverlap = mutableListOf<DrivingEvent>()
        val suppressed = mutableListOf<Suppressed>()
        for (event in ordered) {
            val winner = keptOverlap.firstOrNull { intersects(it, event) }
            if (winner == null) keptOverlap += event else suppressed += Suppressed(event.id, winner.id)
        }
        val kept = events.filter { it.type != EventType.E03 && it.type != EventType.E05 } + keptOverlap
        return kept.sortedWith(compareBy({ it.startNanos }, { it.id })) to suppressed.sortedBy { it.eventId }
    }

    private fun intersects(
        a: DrivingEvent,
        b: DrivingEvent,
    ): Boolean = a.startNanos < b.endNanos && b.startNanos < a.endNanos
}
