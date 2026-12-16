package ro.drivingcoach.core.domain

enum class EventType { E01, E02, E03, E04, E05, E10 }

data class QualityLimits(
    val imuMinHz: Double,
    val imuMaxGapSeconds: Double,
    val speedMinHz: Double,
    val speedMaxGapSeconds: Double,
    val scoreMinEligibleKm: Double,
    val scoreMinMovingTimeCoverage: Double,
)

data class ScoreWeights(
    val distanceNormalizationKm: Double,
    val penaltyMultiplier: Double,
    val smoothness: Map<EventType, Double>,
    val anticipation: Map<EventType, Double>,
    val smoothnessFraction: Double,
    val anticipationFraction: Double,
)

data class RuleSet(
    val version: String,
    val digest: String,
    val quality: QualityLimits,
    val mergeSeconds: Double,
    val rearmSeconds: Double,
    val events: Map<EventType, Map<String, Double>>,
    val score: ScoreWeights,
)
