package ro.drivingcoach.data.vehiclecatalog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.QualityLimits
import ro.drivingcoach.core.domain.RuleSet
import ro.drivingcoach.core.domain.ScoreWeights
import kotlin.math.abs

// Names describe the v1 contract. Every threshold and weight comes from the signed bundle.
object RuleDecoder {
    private val fields =
        mapOf(
            EventType.E01 to "maxAcceleration minDuration minOnsetSpeed highIntensityMaxAcceleration releaseAcceleration",
            EventType.E02 to "minAcceleration minDuration minPeakSpeed releaseAcceleration",
            EventType.E03 to
                "minAcceleration minAccelerationDuration minSpeedGain maxTransitionGap maxDeceleration minDecelerationDuration minSpeedLoss",
            EventType.E04 to "minAbsLateralAcceleration minDuration minSpeed releaseAbsLateralAcceleration",
            EventType.E05 to "minCycles minSpeedSwing windowSeconds",
            EventType.E10 to "minEvents windowSeconds",
        )

    fun decode(bytes: ByteArray): RuleSet {
        require(bytes.size in 1..65536)
        val root = Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)) as? JsonObject
        requireNotNull(root)
        root.exact("version status units quality eventMergeGapSeconds eventRearmSeconds rules score")
        val version = root.string("version")
        require(version == "0.1.0" && root.string("status") == "experimental")
        val units = root.child("units", "acceleration speed duration distance")
        require(units.string("acceleration") == "m/s²" && units.string("speed") == "km/h")
        require(units.string("duration") == "s" && units.string("distance") == "km")
        val quality =
            root.child(
                "quality",
                "imuMinHz imuMaxGapSeconds speedMinHz speedMaxGapSeconds scoreMinEligibleKm scoreMinMovingTimeCoverage",
            )
        val limits =
            with(quality) {
                QualityLimits(
                    number("imuMinHz"),
                    number("imuMaxGapSeconds"),
                    number("speedMinHz"),
                    number("speedMaxGapSeconds"),
                    number("scoreMinEligibleKm"),
                    number("scoreMinMovingTimeCoverage"),
                )
            }
        require(limits.scoreMinMovingTimeCoverage <= 1)
        val merge = root.number("eventMergeGapSeconds")
        val rearm = root.number("eventRearmSeconds")
        require(merge < rearm)
        return RuleSet(
            version,
            sha256(bytes),
            limits,
            merge,
            rearm,
            decodeEvents(root.child("rules", fields.keys.joinToString(" "))),
            decodeScore(root.child("score", "distanceNormalizationKm penaltyMultiplier smoothness anticipation overallWeights")),
        )
    }

    private fun decodeEvents(rules: JsonObject): Map<EventType, Map<String, Double>> {
        val events =
            fields.mapValues { (type, keys) ->
                val rule = rules.child(type.name, keys)
                rule.keys.associateWith { key ->
                    val value =
                        rule.number(
                            key,
                            negative =
                                key == "maxDeceleration" ||
                                    (type == EventType.E01 && key.endsWith("Acceleration")),
                        )
                    if (key == "minEvents" || key == "minCycles") require(value % 1.0 == 0.0)
                    value
                }
            }
        with(events.getValue(EventType.E01)) {
            require(getValue("highIntensityMaxAcceleration") < getValue("maxAcceleration"))
            require(getValue("maxAcceleration") < getValue("releaseAcceleration"))
        }
        with(events.getValue(EventType.E02)) {
            require(getValue("releaseAcceleration") < getValue("minAcceleration"))
        }
        with(events.getValue(EventType.E04)) {
            require(getValue("releaseAbsLateralAcceleration") < getValue("minAbsLateralAcceleration"))
        }
        return events
    }

    private fun decodeScore(score: JsonObject): ScoreWeights {
        val weights = score.child("overallWeights", "smoothness anticipation")
        val smooth = weights.number("smoothness")
        val anticipate = weights.number("anticipation")
        require(abs(smooth + anticipate - 1.0) <= 1e-12)

        fun dimension(
            key: String,
            keys: String,
        ): Map<EventType, Double> {
            val objectValue = score.child(key, keys)
            return objectValue.keys.associate { EventType.valueOf(it) to objectValue.number(it) }
        }
        return ScoreWeights(
            score.number("distanceNormalizationKm"),
            score.number("penaltyMultiplier"),
            dimension("smoothness", "E01 E02 E04"),
            dimension("anticipation", "E03 E05"),
            smooth,
            anticipate,
        )
    }

    private fun JsonObject.exact(names: String) {
        require(keys == names.split(" ").toSet())
    }

    private fun JsonObject.child(
        key: String,
        names: String,
    ): JsonObject = requireNotNull(this[key] as? JsonObject).also { it.exact(names) }

    private fun JsonObject.string(key: String): String {
        val primitive = requireNotNull(this[key] as? JsonPrimitive)
        require(primitive.isString)
        return primitive.content
    }

    private fun JsonObject.number(
        key: String,
        negative: Boolean = false,
    ): Double {
        val primitive = requireNotNull(this[key] as? JsonPrimitive)
        require(!primitive.isString)
        val value = requireNotNull(primitive.doubleOrNull)
        require(if (negative) value >= -100 && value < 0 else value > 0 && value <= 10000)
        return value
    }
}
