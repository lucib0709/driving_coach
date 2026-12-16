package ro.drivingcoach.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SEC = 1_000_000_000L

class ParkedGateTest {
    // Feeds 2 Hz speed and 10 Hz IMU for the given seconds, with the speed value supplied per second.
    private fun ParkedGate.feed(
        fromSeconds: Double,
        toSeconds: Double,
        speed: Double,
        imu: Double = 9.81,
    ) {
        var t = (fromSeconds * SEC).toLong()
        val end = (toSeconds * SEC).toLong()
        while (t <= end) {
            observeSpeed(t, speed)
            observeImu(t, imu)
            t += SEC / 10
        }
    }

    @Test
    fun admitsOnlyAfterFiveSecondsOfFreshZeroSpeedAndStillImu() {
        val gate = ParkedGate(imuStillVarianceLimit = 0.01)
        gate.feed(0.0, 4.9, speed = 0.0)
        assertTrue(gate.decide(4 * SEC + 900_000_000L, true) is ParkedGate.Decision.Deny)
        gate.feed(4.9, 5.2, speed = 0.0)
        assertEquals(ParkedGate.Decision.Admit, gate.decide(5_200_000_000L, true))
    }

    @Test
    fun unconfirmedParkingIsAlwaysDenied() {
        val gate = ParkedGate(imuStillVarianceLimit = 0.01)
        gate.feed(0.0, 6.0, speed = 0.0)
        assertTrue(gate.decide(6 * SEC, parkedConfirmed = false) is ParkedGate.Decision.Deny)
    }

    @Test
    fun missingCalibrationDefaultsToDeny() {
        val gate = ParkedGate(imuStillVarianceLimit = null)
        gate.feed(0.0, 6.0, speed = 0.0)
        assertTrue(gate.decide(6 * SEC, true) is ParkedGate.Decision.Deny)
    }

    @Test
    fun blipOfMotionResetsTheStillInterval() {
        val gate = ParkedGate(imuStillVarianceLimit = 0.01)
        gate.feed(0.0, 4.0, speed = 0.0)
        gate.feed(4.0, 4.5, speed = 0.8)
        gate.feed(4.5, 6.0, speed = 0.0)
        assertTrue(gate.decide(6 * SEC, true) is ParkedGate.Decision.Deny)
    }

    @Test
    fun staleSpeedEvidenceIsDenied() {
        val gate = ParkedGate(imuStillVarianceLimit = 0.01)
        gate.feed(0.0, 6.0, speed = 0.0)
        assertTrue(gate.decide(9 * SEC, true) is ParkedGate.Decision.Deny)
    }

    @Test
    fun imuMotionDeniesEvenWithZeroSpeed() {
        val gate = ParkedGate(imuStillVarianceLimit = 0.01)
        var t = 0L
        while (t <= 6 * SEC) {
            gate.observeSpeed(t, 0.0)
            gate.observeImu(t, if ((t / (SEC / 10)) % 2 == 0L) 8.0 else 11.0)
            t += SEC / 10
        }
        assertTrue(gate.decide(6 * SEC, true) is ParkedGate.Decision.Deny)
    }

    @Test
    fun probeBudgetCapsCountRateAndConsecutiveErrors() {
        val budget = ProbeBudget()
        assertTrue(budget.admit(0))
        budget.begin(0)
        assertFalse(budget.admit(500_000_000L))
        budget.succeeded()
        assertTrue(budget.admit(SEC))
        var now = SEC
        repeat(3) {
            budget.begin(now)
            budget.failed()
            now += SEC
        }
        assertTrue(budget.isAborted)
        assertFalse(budget.admit(now + 10 * SEC))
    }

    @Test
    fun budgetStopsAtThirtyProbesAndSixtySeconds() {
        val budget = ProbeBudget()
        var now = 0L
        repeat(30) {
            budget.begin(now)
            budget.succeeded()
            now += SEC
        }
        assertFalse(budget.admit(now))
    }
}
