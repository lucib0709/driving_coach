package ro.drivingcoach.data.obd

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ro.drivingcoach.core.domain.LeaseMode
import ro.drivingcoach.core.domain.ReadAuthority
import ro.drivingcoach.core.domain.ReadDecision
import ro.drivingcoach.core.domain.ReadPolicy
import ro.drivingcoach.core.domain.ReadPurpose
import ro.drivingcoach.core.domain.SessionLease
import ro.drivingcoach.core.domain.StandardRead

// One app-scoped owner of the transport. Grant, revoke and every check-and-write share one lock,
// so a revoked lease can never reach the wire even if a request was queued before revocation.
class SessionArbiter {
    private val mutex = Mutex()
    private var generation = 0L
    private var nextLeaseId = 1L
    private var active: SessionLease? = null
    private var recordingIdentity: SessionLease? = null

    suspend fun grant(
        mode: LeaseMode,
        adapterId: String,
        verifyRecordingIdentity: Boolean = false,
    ): SessionLease =
        mutex.withLock {
            require(!verifyRecordingIdentity || mode == LeaseMode.RECORDING)
            check(active == null) { "a session lease is already held" }
            generation++
            SessionLease(nextLeaseId++, generation, adapterId, mode).also {
                active = it
                if (verifyRecordingIdentity) recordingIdentity = it
            }
        }

    suspend fun revoke(lease: SessionLease) {
        mutex.withLock {
            if (active === lease) {
                active = null
                recordingIdentity = null
                generation++
            }
        }
    }

    internal suspend fun setup(
        lease: SessionLease,
        read: SetupRead,
        parked: Boolean,
        consent: Boolean,
        wire: RawObdWire,
    ) {
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            check(active === lease)
            check((lease.mode == LeaseMode.FOREGROUND_SETUP && parked) || lease.mode == LeaseMode.RECORDING)
            if (read == SetupRead.IDENTITY) {
                check(consent && (lease.mode == LeaseMode.FOREGROUND_SETUP || recordingIdentity === lease))
            }
            wire.write((read.command + "\r").toByteArray(Charsets.US_ASCII))
        }
    }

    // The arbiter, not the caller, decides the generation. Callers can only request purposes.
    internal suspend fun <T> guarded(
        lease: SessionLease,
        request: StandardRead,
        allowedPurposes: Set<ReadPurpose>,
        parkedConfirmed: Boolean,
        write: suspend () -> T,
    ): GuardOutcome<T> =
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            val current = active
            if (current == null || current !== lease) {
                return@withLock GuardOutcome.Denied("lease is not the active lease")
            }
            val authority = ReadAuthority(generation, allowedPurposes, parkedConfirmed)
            when (val decision = ReadPolicy.decide(request, current, authority)) {
                is ReadDecision.Deny -> GuardOutcome.Denied(decision.reason)
                ReadDecision.Allow -> GuardOutcome.Sent(write())
            }
        }
}

sealed interface GuardOutcome<out T> {
    data class Sent<T>(
        val value: T,
    ) : GuardOutcome<T>

    data class Denied(
        val reason: String,
    ) : GuardOutcome<Nothing>
}
