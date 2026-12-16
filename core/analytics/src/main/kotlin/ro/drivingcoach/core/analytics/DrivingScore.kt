package ro.drivingcoach.core.analytics

import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.QualityLimits
import ro.drivingcoach.core.domain.ScoreWeights

// Exposure facts for one scoring window. Events passed in must already be inside this exposure.
data class Exposure(
    val distanceKm: Double,
    val movingTimeCoverage: Double,
) {
    init {
        require(distanceKm.isFinite() && distanceKm >= 0)
        require(movingTimeCoverage.isFinite() && movingTimeCoverage in 0.0..1.0)
    }
}

sealed interface DimensionScore {
    // Raw facts stay unrounded. Presentation rounds them.
    data class Assessed(
        val value: Double,
        val penaltyRate: Double,
        val weightedCount: Double,
    ) : DimensionScore

    data class Unassessed(
        val reason: String,
    ) : DimensionScore
}

data class ScoreReport(
    val smoothness: DimensionScore,
    val anticipation: DimensionScore,
    val overall: Double?,
)

object DrivingScoreCalculator {
    fun score(
        events: List<DrivingEvent>,
        exposure: Exposure,
        weights: ScoreWeights,
        limits: QualityLimits,
    ): ScoreReport {
        val gate = eligibility(exposure, limits)
        val smoothness = dimension(events, weights.smoothness, exposure, weights, gate)
        val anticipation = dimension(events, weights.anticipation, exposure, weights, gate)
        val overall =
            if (smoothness is DimensionScore.Assessed && anticipation is DimensionScore.Assessed) {
                weights.smoothnessFraction * smoothness.value + weights.anticipationFraction * anticipation.value
            } else {
                null
            }
        return ScoreReport(smoothness, anticipation, overall)
    }

    // Only the events of one dimension count. Each type is weighted in the signed bundle.
    private fun dimension(
        events: List<DrivingEvent>,
        typeWeights: Map<EventType, Double>,
        exposure: Exposure,
        weights: ScoreWeights,
        gate: String?,
    ): DimensionScore {
        if (gate != null) return DimensionScore.Unassessed(gate)
        val weighted =
            typeWeights.entries.sumOf { (type, weight) ->
                weight * events.count { it.type == type }
            }
        val rate = weighted * weights.distanceNormalizationKm / exposure.distanceKm
        val value = (100.0 - weights.penaltyMultiplier * rate).coerceIn(0.0, 100.0)
        return DimensionScore.Assessed(value, rate, weighted)
    }

    private fun eligibility(
        exposure: Exposure,
        limits: QualityLimits,
    ): String? =
        when {
            exposure.distanceKm <= 0.0 -> "no exposure"
            exposure.distanceKm < limits.scoreMinEligibleKm -> "distance below minimum"
            exposure.movingTimeCoverage < limits.scoreMinMovingTimeCoverage -> "moving time coverage below minimum"
            else -> null
        }
}
