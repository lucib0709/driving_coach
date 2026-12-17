package ro.drivingcoach.core.application

// Why a diagnostic session ended. Every reason is terminal: a new session needs a new explicit entry.
enum class DiagnosticEnd {
    DENIED,
    MOTION_OR_STALE_EVIDENCE,
    OPTED_OUT,
    BACKGROUND,
    SCREEN_LOCKED,
    TRIP_REQUESTED,
    IDENTITY_CHANGED,
    DISCONNECTED,
    LEASE_LOST,
    ERROR_BUDGET,
    PROTOCOL_FAILURE,
    BUDGET_EXHAUSTED,
    CANCELLED,
}

sealed interface DiagnosticAdmission {
    data object Allowed : DiagnosticAdmission

    data class Denied(
        val reason: String,
    ) : DiagnosticAdmission
}

// One parked diagnostic session over an exclusive lease (D05). Single use: after any end it only reports ended.
// The caller supplies the lease and evidence. This class never talks to the adapter itself, so a denial or an
// abort here means no byte can be written by code that asks it first.
class DiagnosticSession(
    private val gate: ParkedGate,
    private val budget: ProbeBudget,
    private val lease: OwnedLease,
    private val optedIn: () -> Boolean,
) {
    private var started = false
    var ended: DiagnosticEnd? = null
        private set

    val active: Boolean get() = started && ended == null

    // Entry needs consent, an explicit parked confirmation made for this entry and fresh independent evidence.
    suspend fun begin(
        nowNanos: Long,
        parkedConfirmed: Boolean,
    ): DiagnosticAdmission {
        check(!started && ended == null) { "session already used" }
        started = true
        if (!optedIn()) return denied(DiagnosticEnd.OPTED_OUT, "diagnostics not enabled")
        if (!lease.isCurrent()) return denied(DiagnosticEnd.LEASE_LOST, "no lease")
        return when (val decision = gate.decide(nowNanos, parkedConfirmed)) {
            ParkedGate.Decision.Admit -> DiagnosticAdmission.Allowed
            is ParkedGate.Decision.Deny -> denied(DiagnosticEnd.DENIED, decision.reason)
        }
    }

    // Asked before every probe. Evidence is rechecked each time, not only at entry.
    suspend fun admitProbe(nowNanos: Long): DiagnosticAdmission {
        ended?.let { return DiagnosticAdmission.Denied("session ended: $it") }
        if (!started) return DiagnosticAdmission.Denied("session not begun")
        if (!optedIn()) return denied(DiagnosticEnd.OPTED_OUT, "diagnostics disabled")
        if (!lease.isCurrent()) return denied(DiagnosticEnd.LEASE_LOST, "lease lost")
        val decision = gate.decide(nowNanos, parkedConfirmed = true)
        if (decision is ParkedGate.Decision.Deny) return denied(DiagnosticEnd.MOTION_OR_STALE_EVIDENCE, decision.reason)
        if (!budget.admit(nowNanos)) {
            val exhausted = budget.isAborted
            return denied(if (exhausted) DiagnosticEnd.ERROR_BUDGET else DiagnosticEnd.BUDGET_EXHAUSTED, "probe budget")
        }
        budget.begin(nowNanos)
        return DiagnosticAdmission.Allowed
    }

    suspend fun probeSucceeded() {
        if (active) budget.succeeded()
    }

    suspend fun probeFailed() {
        if (!active) return
        budget.failed()
        if (budget.isAborted) end(DiagnosticEnd.ERROR_BUDGET)
    }

    // Watchdog tick: keeps authority alive only while the same evidence still holds.
    suspend fun watchdog(nowNanos: Long) {
        if (!active) return
        if (!optedIn()) return end(DiagnosticEnd.OPTED_OUT)
        if (!lease.isCurrent()) return end(DiagnosticEnd.LEASE_LOST)
        if (gate.decide(nowNanos, parkedConfirmed = true) is ParkedGate.Decision.Deny) end(DiagnosticEnd.MOTION_OR_STALE_EVIDENCE)
    }

    suspend fun interrupt(reason: DiagnosticEnd) {
        if (ended == null) end(reason)
    }

    private suspend fun denied(
        reason: DiagnosticEnd,
        text: String,
    ): DiagnosticAdmission {
        end(reason)
        return DiagnosticAdmission.Denied(text)
    }

    // The lease is revoked before anything else can reuse the adapter.
    private suspend fun end(reason: DiagnosticEnd) {
        if (ended != null) return
        ended = reason
        budget.abort()
        lease.release()
    }
}
