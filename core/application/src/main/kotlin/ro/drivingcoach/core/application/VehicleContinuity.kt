package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal

// Profile and bonded routing are pinned separately. A verified responder belongs to one protocol.
@ConsistentCopyVisibility
data class VehicleContinuity private constructor(
    private val protocol: String,
    private val firmware: String,
    private val decoder: String,
    private val speedResponder: String,
) {
    fun matches(frame: SetupFrame): Boolean = this == from(frame)

    companion object {
        fun from(frame: SetupFrame): VehicleContinuity? {
            if (frame.identity != IdentityEvidence.MATCH || frame.snapshot.origin != Origin.STANDARD_OBD) return null
            val speed = frame.snapshot.evidence[Signal.SPEED] ?: return null
            if (speed.reason != null || frame.readings[Signal.SPEED] !is Reading.Measured) return null
            val responder = speed.responders.singleOrNull()?.takeUnless { it == "anonymous" } ?: return null
            return VehicleContinuity(
                frame.protocol ?: return null,
                frame.snapshot.firmwareDigest ?: return null,
                frame.snapshot.decoder ?: return null,
                responder,
            )
        }
    }
}

class ReconnectPolicy(
    private val delaysMillis: List<Long>,
    val timeoutMillis: Long,
    private val jitterPercent: Int,
) {
    init {
        require(delaysMillis.isNotEmpty() && delaysMillis.size <= 12)
        require(delaysMillis.all { it in 500..30_000 } && delaysMillis.zipWithNext().all { (a, b) -> a <= b })
        require(timeoutMillis in 1_000..300_000 && jitterPercent in 0..20)
    }

    fun delayMillis(
        attempt: Int,
        jitter: Double,
    ): Long {
        require(attempt >= 0 && jitter in -1.0..1.0)
        val base = delaysMillis[attempt.coerceAtMost(delaysMillis.lastIndex)]
        return (base * (1 + jitter * jitterPercent / 100)).toLong().coerceIn(1, 30_000)
    }

    fun retryable(reason: LinkFailure): Boolean = reason in setOf(LinkFailure.DISABLED, LinkFailure.TIMEOUT, LinkFailure.DISCONNECTED)
}
