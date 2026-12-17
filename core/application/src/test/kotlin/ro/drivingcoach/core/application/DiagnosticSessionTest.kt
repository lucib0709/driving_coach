package ro.drivingcoach.core.application

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = 1_000_000_000L

class DiagnosticSessionTest {
    private fun parked(
        lease: FakeLease = FakeLease(),
        optedIn: () -> Boolean = { true },
        calibrated: Boolean = true,
        seconds: Int = 8,
    ): Pair<DiagnosticSession, FakeLease> {
        val gate = ParkedGate(imuStillVarianceLimit = if (calibrated) 0.01 else null)
        for (i in 0..seconds * 10) {
            gate.observeSpeed(i * S / 10, 0.0)
            gate.observeImu(i * S / 10, 9.81)
        }
        return DiagnosticSession(gate, ProbeBudget(), lease, optedIn) to lease
    }

    @Test
    fun entryNeedsConsentConfirmationAndCalibratedStillness() =
        runTest {
            val (off, offLease) = parked(optedIn = { false })
            assertTrue(off.begin(8 * S, true) is DiagnosticAdmission.Denied)
            assertEquals(DiagnosticEnd.OPTED_OUT, off.ended)
            assertEquals(1, offLease.releases)
            val (unconfirmed, _) = parked()
            assertTrue(unconfirmed.begin(8 * S, false) is DiagnosticAdmission.Denied)
            val (uncalibrated, _) = parked(calibrated = false)
            assertTrue(uncalibrated.begin(8 * S, true) is DiagnosticAdmission.Denied)
            val (ok, _) = parked()
            assertEquals(DiagnosticAdmission.Allowed, ok.begin(8 * S, true))
            assertTrue(ok.active)
        }

    @Test
    fun noProbeBeforeBeginAndOnlyOneInFlightPerSecond() =
        runTest {
            val (session, _) = parked()
            assertTrue(session.admitProbe(8 * S) is DiagnosticAdmission.Denied)
            val (second, lease) = parked()
            second.begin(8 * S, true)
            assertEquals(DiagnosticAdmission.Allowed, second.admitProbe(8 * S))
            assertTrue(second.admitProbe(8 * S + S / 2) is DiagnosticAdmission.Denied)
            assertTrue(lease.isCurrent().not())
        }

    @Test
    fun motionStopsTheSessionAndReleasesTheLeaseBeforeAnotherProbe() =
        runTest {
            val gate = ParkedGate(imuStillVarianceLimit = 0.01)
            for (i in 0..80) {
                gate.observeSpeed(i * S / 10, 0.0)
                gate.observeImu(i * S / 10, 9.81)
            }
            val lease = FakeLease()
            val session = DiagnosticSession(gate, ProbeBudget(), lease) { true }
            session.begin(8 * S, true)
            gate.observeSpeed(8 * S + S / 10, 12.0)
            gate.observeImu(8 * S + S / 10, 9.81)
            session.watchdog(8 * S + S / 10)
            assertEquals(DiagnosticEnd.MOTION_OR_STALE_EVIDENCE, session.ended)
            assertEquals(1, lease.releases)
            assertTrue(session.admitProbe(10 * S) is DiagnosticAdmission.Denied)
        }

    @Test
    fun staleSpeedEvidenceEndsTheSession() =
        runTest {
            val (session, lease) = parked()
            session.begin(8 * S, true)
            session.watchdog(8 * S + 2 * S)
            assertEquals(DiagnosticEnd.MOTION_OR_STALE_EVIDENCE, session.ended)
            assertEquals(1, lease.releases)
        }

    @Test
    fun threeConsecutiveErrorsAbortButASuccessResetsTheCount() =
        runTest {
            val gate = ParkedGate(imuStillVarianceLimit = 0.01)
            val lease = FakeLease()
            val session = DiagnosticSession(gate, ProbeBudget(), lease) { true }
            var now = 0L

            fun still(untilNanos: Long) {
                while (now < untilNanos) {
                    gate.observeSpeed(now, 0.0)
                    gate.observeImu(now, 9.81)
                    now += S / 10
                }
            }
            still(8 * S)
            session.begin(now, true)

            suspend fun probe(success: Boolean) {
                still(now + S)
                check(session.admitProbe(now) == DiagnosticAdmission.Allowed)
                if (success) session.probeSucceeded() else session.probeFailed()
            }
            probe(false)
            probe(false)
            probe(true)
            probe(false)
            probe(false)
            assertTrue(session.active)
            probe(false)
            assertEquals(DiagnosticEnd.ERROR_BUDGET, session.ended)
            assertEquals(1, lease.releases)
        }

    @Test
    fun externalEventsEndTheSessionOnceAndItCannotBeReused() =
        runTest {
            for (reason in listOf(
                DiagnosticEnd.BACKGROUND,
                DiagnosticEnd.SCREEN_LOCKED,
                DiagnosticEnd.TRIP_REQUESTED,
                DiagnosticEnd.IDENTITY_CHANGED,
                DiagnosticEnd.DISCONNECTED,
                DiagnosticEnd.PROTOCOL_FAILURE,
            )) {
                val (session, lease) = parked()
                session.begin(8 * S, true)
                session.interrupt(reason)
                session.interrupt(DiagnosticEnd.CANCELLED)
                assertEquals(reason, session.ended)
                assertEquals(1, lease.releases)
                assertTrue(session.admitProbe(9 * S) is DiagnosticAdmission.Denied)
                val reuse = runCatching { session.begin(9 * S, true) }
                assertTrue(reuse.isFailure)
            }
        }

    @Test
    fun aLeaseTakenByAnotherOwnerEndsTheSession() =
        runTest {
            val (session, lease) = parked()
            session.begin(8 * S, true)
            lease.current = false
            assertTrue(session.admitProbe(9 * S) is DiagnosticAdmission.Denied)
            assertEquals(DiagnosticEnd.LEASE_LOST, session.ended)
        }

    @Test
    fun optOutDuringTheSessionEndsIt() =
        runTest {
            var enabled = true
            val (session, _) = parked(optedIn = { enabled })
            session.begin(8 * S, true)
            enabled = false
            session.watchdog(8 * S + 1)
            assertEquals(DiagnosticEnd.OPTED_OUT, session.ended)
        }
}
