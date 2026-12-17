package ro.drivingcoach.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.CapabilitySnapshot
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.SignalEvidence
import ro.drivingcoach.core.domain.Tick

class VehicleContinuityTest {
    private val speed = SignalEvidence(setOf("ecu-7E8"), null, Tick(10), 100, 1, null, 2.0)
    private val frame =
        SetupFrame(
            CapabilitySnapshot(
                "synthetic",
                Origin.STANDARD_OBD,
                setOf(Signal.SPEED),
                mapOf(Signal.SPEED to speed),
                decoder = "test-decoder",
                firmwareDigest = "test-firmware",
            ),
            "A6",
            IdentityEvidence.MATCH,
            mapOf(Signal.SPEED to Reading.Measured(0.0)),
            emptyMap(),
            null,
        )

    @Test
    fun automaticContinuationRequiresStrongMatchAndCompatibleEvidence() {
        val pinned = requireNotNull(VehicleContinuity.from(frame))
        assertTrue(pinned.matches(frame.copy(readings = mapOf(Signal.SPEED to Reading.Measured(20.0)))))
        assertFalse(pinned.matches(frame.copy(protocol = "A8")))
        assertFalse(pinned.matches(frame.copy(snapshot = frame.snapshot.copy(firmwareDigest = "other"))))
        val differentResponder = speed.copy(responders = setOf("ecu-7E9"))
        assertFalse(pinned.matches(frame.copy(snapshot = frame.snapshot.copy(evidence = mapOf(Signal.SPEED to differentResponder)))))
        assertNull(VehicleContinuity.from(frame.copy(identity = IdentityEvidence.ENROLLED)))
        assertNull(VehicleContinuity.from(frame.copy(identity = IdentityEvidence.UNAVAILABLE)))
        assertNull(VehicleContinuity.from(frame.copy(snapshot = frame.snapshot.copy(origin = Origin.SYNTHETIC))))
    }

    @Test
    fun boundedJitterAndTerminalFailures() {
        val policy = ReconnectPolicy(listOf(1000, 2000, 30_000), 300_000, 15)
        assertEquals(850L, policy.delayMillis(0, -1.0))
        assertEquals(2300L, policy.delayMillis(1, 1.0))
        assertEquals(30000L, policy.delayMillis(20, 1.0))
        assertTrue(policy.retryable(LinkFailure.DISABLED))
        assertFalse(policy.retryable(LinkFailure.PERMISSION))
        assertFalse(policy.retryable(LinkFailure.WRONG_CAR))
        assertFalse(policy.retryable(LinkFailure.PROTOCOL))
    }
}
