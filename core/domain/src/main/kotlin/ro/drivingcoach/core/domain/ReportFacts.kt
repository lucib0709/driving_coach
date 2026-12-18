package ro.drivingcoach.core.domain

enum class ReportStatus { ASSESSED, INSUFFICIENT, UNSUPPORTED, DEGRADED }

// Why a report cannot be complete. Order is fixed so every listing is deterministic.
enum class DataIssue {
    UNSUPPORTED_ALGORITHM,
    RULES_NOT_PINNED,
    INTERRUPTED,
    RAW_EXPIRED,
    EVIDENCE_TRUNCATED,
    EVENT_COUNT_MISMATCH,
    NO_EXPOSURE,
    DISTANCE_BELOW_MINIMUM,
    COVERAGE_BELOW_MINIMUM,
}

data class EventFact(
    val type: EventType,
    // Every qualified event kept in the record. Never reduced by review.
    val detected: Int,
    val setAside: Int,
    // Detected minus set aside, before overlap resolution.
    val counted: Int,
    // Counted events per 100 km of qualified distance. Null when the exposure is not usable or the type is never scored.
    val ratePer100Km: Double?,
)

// Facts only. No wording, no judgement. The experimental flag and the unknown context are always stated.
data class ReportFacts(
    val status: ReportStatus,
    val issues: List<DataIssue>,
    val observedSeconds: Double?,
    val qualifiedMovingSeconds: Double?,
    val observedKm: Double?,
    val qualifiedKm: Double?,
    val coverage: Double?,
    val anticipation: Double?,
    val events: List<EventFact>,
    val detected: Int,
    val setAside: Int,
    val overlapping: Int,
    val brakingAmbiguous: Boolean,
    val experimental: Boolean = true,
    val contextUnknown: Boolean = true,
    val minimumKm: Double,
    val minimumCoverage: Double,
)

enum class ObservationKey {
    MOST_COMMON_EVENT,
    NO_EVENTS_DETECTED,
    SET_ASIDE_BY_REVIEW,
    OVERLAP_COUNTED_ONCE,
    BRAKING_CONTEXT,
    PARTIAL_COVERAGE,
    DATA_UNSUPPORTED,
    DATA_DEGRADED,
    DATA_NO_EXPOSURE,
    DATA_DISTANCE,
    DATA_COVERAGE,
}

// A message key plus the numbers it needs. Localized text lives in resources, never here.
data class ReportObservation(
    val key: ObservationKey,
    val type: EventType? = null,
    val count: Int? = null,
    val value: Double? = null,
)
