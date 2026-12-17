package ro.drivingcoach.core.analytics

import java.util.TreeMap

enum class SpeedSource { OBD, GNSS }

// One validated speed reading on the monotonic clock. GNSS carries its reported speed accuracy.
data class SpeedPoint(
    val nanos: Long,
    val kmh: Double,
    val source: SpeedSource,
    val accuracyMps: Double? = null,
)

// OBD gap and minimum rate come from the canonical quality limits so the two files cannot drift.
data class FusionRules(
    val reorderNanos: Long,
    val obdMaxGapNanos: Long,
    val gnssMaxGapNanos: Long,
    val gnssMaxAccuracyMps: Double,
    val movingThresholdKmh: Double,
    val maxSpeedKmh: Double,
) {
    init {
        require(reorderNanos in 0..2_000_000_000L)
        require(obdMaxGapNanos > 0 && gnssMaxGapNanos >= obdMaxGapNanos)
        require(gnssMaxAccuracyMps > 0 && movingThresholdKmh >= 0 && maxSpeedKmh > movingThresholdKmh)
    }
}

// The reason a reading or interval did not count. Rejections are tallied, never silent.
enum class Rejection { LATE, DUPLICATE, IMPLAUSIBLE, GNSS_ACCURACY, GNSS_SHADOWED }

// Selected speed after ordering and source choice. Only OBD speed may qualify derivative events.
data class FusedSpeed(
    val nanos: Long,
    val kmh: Double,
    val source: SpeedSource,
) {
    val derivativeEligible: Boolean get() = source == SpeedSource.OBD
}

data class FusedExposure(
    val obdMeters: Double,
    val gnssMeters: Double,
    val observedNanos: Long,
    val movingNanos: Long,
    val unknownNanos: Long,
) {
    val distanceMeters: Double get() = obdMeters + gnssMeters

    // Share of the covered span that is known. Unknown time never counts as driving.
    val coverage: Double get() = if (observedNanos + unknownNanos == 0L) 0.0 else observedNanos.toDouble() / (observedNanos + unknownNanos)

    fun toExposure(): Exposure = Exposure(distanceMeters / 1000.0, coverage)
}

// Orders bounded out-of-order input by (time, source). Arrival order inside the allowance cannot change the output.
class ReorderBuffer(
    private val allowanceNanos: Long,
) {
    private val pending = TreeMap<Pair<Long, Int>, SpeedPoint>(compareBy<Pair<Long, Int>>({ it.first }, { it.second }))
    private val committed = HashMap<SpeedSource, Long>()
    private var newest = Long.MIN_VALUE
    private var released = Long.MIN_VALUE

    fun accept(point: SpeedPoint): Pair<List<SpeedPoint>, Rejection?> {
        val key = point.nanos to point.source.ordinal
        if (key in pending || committed[point.source] == point.nanos) return emptyList<SpeedPoint>() to Rejection.DUPLICATE
        // Anything at or behind the release horizon would already have been emitted, so it can no longer be ordered.
        if (point.nanos < released || (newest != Long.MIN_VALUE && point.nanos <= newest - allowanceNanos)) {
            return emptyList<SpeedPoint>() to Rejection.LATE
        }
        pending[key] = point
        newest = maxOf(newest, point.nanos)
        return drain(newest - allowanceNanos) to null
    }

    fun flush(): List<SpeedPoint> = drain(Long.MAX_VALUE)

    private fun drain(upTo: Long): List<SpeedPoint> {
        val out = mutableListOf<SpeedPoint>()
        while (pending.isNotEmpty() && pending.firstKey().first <= upTo) {
            val point = pending.pollFirstEntry().value
            committed[point.source] = point.nanos
            released = maxOf(released, point.nanos)
            out += point
        }
        return out
    }
}

// Chooses one speed source per interval and integrates each valid interval once, trapezoidally.
// Gaps, source changes and explicit breaks are never bridged: that time is unknown.
class SpeedFusion(
    private val rules: FusionRules,
) {
    private val buffer = ReorderBuffer(rules.reorderNanos)
    private var previous: FusedSpeed? = null
    private var lastObd: Long? = null
    private var breakFrom: Long? = null
    private var obdMeters = 0.0
    private var gnssMeters = 0.0
    private var observed = 0L
    private var moving = 0L
    private var unknown = 0L
    private val rejected = Tally()

    fun rejections(): Map<Rejection, Long> = rejected.toMap()

    fun exposure(): FusedExposure = FusedExposure(obdMeters, gnssMeters, observed, moving, unknown)

    fun accept(point: SpeedPoint): List<FusedSpeed> {
        if (!plausible(point)) return reject(Rejection.IMPLAUSIBLE)
        val (ready, rejection) = buffer.accept(point)
        if (rejection != null) return reject(rejection)
        return ready.mapNotNull(::select)
    }

    // A connection boundary, calibration shift or reboot: earlier readings cannot be joined to later ones.
    fun breakAt(nanos: Long): List<FusedSpeed> {
        val out = buffer.flush().mapNotNull(::select)
        val from = previous?.nanos ?: breakFrom
        if (from != null && nanos > from) breakFrom = from
        previous = null
        lastObd = null
        return out
    }

    fun finish(): List<FusedSpeed> = buffer.flush().mapNotNull(::select)

    private fun plausible(point: SpeedPoint): Boolean =
        point.nanos >= 0 &&
            point.kmh.isFinite() &&
            point.kmh in 0.0..rules.maxSpeedKmh &&
            (point.accuracyMps == null || (point.accuracyMps.isFinite() && point.accuracyMps >= 0))

    private fun reject(reason: Rejection): List<FusedSpeed> {
        rejected.add(reason)
        return emptyList()
    }

    private fun select(point: SpeedPoint): FusedSpeed? {
        if (point.source == SpeedSource.GNSS) {
            val accuracy = point.accuracyMps
            if (accuracy == null || accuracy > rules.gnssMaxAccuracyMps) {
                rejected.add(Rejection.GNSS_ACCURACY)
                return null
            }
            val obd = lastObd
            if (obd != null && point.nanos - obd <= rules.obdMaxGapNanos) {
                rejected.add(Rejection.GNSS_SHADOWED)
                return null
            }
        } else {
            lastObd = point.nanos
        }
        val fused = FusedSpeed(point.nanos, point.kmh, point.source)
        integrate(fused)
        previous = fused
        return fused
    }

    private fun integrate(next: FusedSpeed) {
        val last = previous
        if (last == null) {
            breakFrom?.let { unknown += maxOf(0L, next.nanos - it) }
            breakFrom = null
            return
        }
        val span = next.nanos - last.nanos
        val limit = if (next.source == SpeedSource.OBD) rules.obdMaxGapNanos else rules.gnssMaxGapNanos
        if (next.source != last.source || span > limit) {
            unknown += span
            return
        }
        val mean = (last.kmh + next.kmh) / 2
        val meters = mean / 3.6 * span / 1e9
        if (next.source == SpeedSource.OBD) obdMeters += meters else gnssMeters += meters
        observed += span
        if (mean > rules.movingThresholdKmh) moving += span
    }

    private class Tally {
        private val counts = LinkedHashMap<Rejection, Long>()

        fun add(reason: Rejection) {
            counts[reason] = (counts[reason] ?: 0L) + 1
        }

        fun toMap(): Map<Rejection, Long> = counts.toMap()
    }
}
