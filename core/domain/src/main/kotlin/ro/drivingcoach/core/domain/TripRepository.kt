package ro.drivingcoach.core.domain

// Only opaque local identifiers and reviewed revision keys belong here.
data class TripRevisions(
    val rules: String,
    val capabilities: String,
    val calibration: String?,
    val decoder: String,
    val algorithm: String,
)

data class Observation(
    val source: String,
    val telemetry: Telemetry,
    val sent: Tick? = null,
    val ecuAlias: String? = null,
    val quality: String? = null,
) {
    init {
        require(source.matches(alias))
        require(ecuAlias == null || ecuAlias.matches(alias))
        require(quality == null || quality.matches(alias))
        require(sent == null || sent <= telemetry.at)
    }

    companion object {
        private val alias = Regex("[a-zA-Z0-9_-]{1,32}")
    }
}

data class InterruptedTrip(
    val tripId: String,
    val segment: Long,
    val nextSequence: Long,
    val verifiedThrough: Tick,
    val quarantined: Boolean,
)

interface TripRepository {
    suspend fun recover(): List<InterruptedTrip>
}
