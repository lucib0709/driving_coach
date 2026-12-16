package ro.drivingcoach.core.application

// Diagnostic probes are admitted only when the car is parked by explicit confirmation and by fresh independent evidence (D05).
// Unknown or stale stationarity is always a denial.
class ParkedGate(
    private val stillNanos: Long = 5_000_000_000L,
    private val maxSampleAgeNanos: Long = 1_000_000_000L,
    private val minSpeedHz: Double = 2.0,
    private val imuStillVarianceLimit: Double?,
) {
    init {
        require(stillNanos > 0 && maxSampleAgeNanos > 0 && minSpeedHz > 0)
    }

    private var zeroSince: Long? = null
    private var lastSpeedNanos: Long? = null
    private val speedTimes = ArrayDeque<Long>()
    private val imuWindow = ArrayDeque<Pair<Long, Double>>()

    sealed interface Decision {
        data object Admit : Decision

        data class Deny(
            val reason: String,
        ) : Decision
    }

    fun observeSpeed(
        atNanos: Long,
        speedKmh: Double,
    ) {
        require(speedKmh.isFinite() && speedKmh >= 0)
        speedTimes.addLast(atNanos)
        while (speedTimes.isNotEmpty() && atNanos - speedTimes.first() > 1_000_000_000L) speedTimes.removeFirst()
        val previous = lastSpeedNanos
        if (previous != null && atNanos - previous > maxSampleAgeNanos) zeroSince = null
        lastSpeedNanos = atNanos
        if (speedKmh > 0.5) {
            // Any motion, however small, restarts the still interval.
            zeroSince = null
        } else if (zeroSince == null) {
            zeroSince = atNanos
        }
    }

    fun observeImu(
        atNanos: Long,
        accelerationMagnitude: Double,
    ) {
        require(accelerationMagnitude.isFinite())
        imuWindow.addLast(atNanos to accelerationMagnitude)
        while (imuWindow.isNotEmpty() && atNanos - imuWindow.first().first > stillNanos) imuWindow.removeFirst()
    }

    fun decide(
        nowNanos: Long,
        parkedConfirmed: Boolean,
    ): Decision {
        if (!parkedConfirmed) return Decision.Deny("parked state not confirmed")
        val limit = imuStillVarianceLimit ?: return Decision.Deny("stillness calibration missing")
        val last = lastSpeedNanos ?: return Decision.Deny("no speed evidence")
        if (nowNanos - last > maxSampleAgeNanos) return Decision.Deny("speed evidence is stale")
        val rate = speedTimes.count { nowNanos - it <= 1_000_000_000L }.toDouble()
        if (rate < minSpeedHz) return Decision.Deny("speed rate below minimum")
        val start = zeroSince ?: return Decision.Deny("vehicle has been moving recently")
        if (nowNanos - start < stillNanos) return Decision.Deny("still interval shorter than required")
        val recentImu = imuWindow.filter { nowNanos - it.first <= maxSampleAgeNanos }
        if (recentImu.isEmpty()) return Decision.Deny("IMU evidence is stale")
        val values = imuWindow.map { it.second }
        if (values.size < 2) return Decision.Deny("insufficient IMU evidence")
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return if (variance <= limit) Decision.Admit else Decision.Deny("IMU shows motion")
    }
}

// Probe limits from D05. Tunable values come from validated configuration, but these caps are fixed in code.
class ProbeBudget(
    private val maxProbes: Int = 30,
    private val maxSessionNanos: Long = 60_000_000_000L,
    private val minIntervalNanos: Long = 1_000_000_000L,
    private val consecutiveErrorLimit: Int = 3,
) {
    init {
        require(maxProbes in 1..30 && maxSessionNanos <= 60_000_000_000L && minIntervalNanos >= 1_000_000_000L)
        require(consecutiveErrorLimit in 1..3)
    }

    private var startedAt: Long? = null
    private var probes = 0
    private var errors = 0
    private var lastProbe: Long? = null
    private var aborted = false
    private var inFlight = false

    fun admit(nowNanos: Long): Boolean {
        if (aborted || inFlight || probes >= maxProbes) return false
        val start = startedAt
        if (start != null && nowNanos - start > maxSessionNanos) return false
        val previous = lastProbe
        if (previous != null && nowNanos - previous < minIntervalNanos) return false
        return true
    }

    fun begin(nowNanos: Long) {
        check(admit(nowNanos)) { "probe refused by budget" }
        startedAt = startedAt ?: nowNanos
        probes++
        lastProbe = nowNanos
        inFlight = true
    }

    fun succeeded() {
        inFlight = false
        errors = 0
    }

    fun failed() {
        inFlight = false
        errors++
        if (errors >= consecutiveErrorLimit) aborted = true
    }

    // Hard protocol failure or lost authority aborts immediately.
    fun abort() {
        inFlight = false
        aborted = true
    }

    val isAborted: Boolean get() = aborted
}
