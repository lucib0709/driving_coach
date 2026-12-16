package ro.drivingcoach.core.domain

// Purpose of one read. Each purpose has a single allowed lease mode and is checked before any byte is written.
enum class ReadPurpose { SETUP, DISCOVERY, SAMPLE, PARKED_DIAGNOSTIC, REVIEWED_CANDIDATE }

enum class LeaseMode { FOREGROUND_SETUP, RECORDING, PARKED_DIAGNOSTIC }

// Code-owned allowlist of standard requests. There is no constructor from free text. Parsing only succeeds for exact entries.
enum class StandardRead(
    val service: Int,
    val pid: Int?,
    val purpose: ReadPurpose,
) {
    SUPPORTED_01_20(0x01, 0x00, ReadPurpose.DISCOVERY),
    SUPPORTED_21_40(0x01, 0x20, ReadPurpose.DISCOVERY),
    SUPPORTED_41_60(0x01, 0x40, ReadPurpose.DISCOVERY),
    ENGINE_RPM(0x01, 0x0C, ReadPurpose.SAMPLE),
    VEHICLE_SPEED(0x01, 0x0D, ReadPurpose.SAMPLE),
    COOLANT_TEMPERATURE(0x01, 0x05, ReadPurpose.SAMPLE),
    ENGINE_LOAD(0x01, 0x04, ReadPurpose.SAMPLE),
    STORED_DTC(0x03, null, ReadPurpose.PARKED_DIAGNOSTIC),
    ;

    // Lowercase or padded input never matches, so injected text cannot widen the allowlist.
    companion object {
        fun parse(
            service: String,
            pid: String?,
        ): StandardRead? =
            entries.firstOrNull { entry ->
                service == "%02X".format(entry.service) &&
                    (entry.pid == null && pid == null || entry.pid != null && pid == "%02X".format(entry.pid))
            }
    }
}

data class SessionLease(
    val id: Long,
    val generation: Long,
    val adapterId: String,
    val mode: LeaseMode,
)

// Authority proven by the caller for one generation. It is never derived from a profile or a positive response.
data class ReadAuthority(
    val currentGeneration: Long,
    val allowedPurposes: Set<ReadPurpose>,
    val parkedConfirmed: Boolean,
)

sealed interface ReadDecision {
    data object Allow : ReadDecision

    data class Deny(
        val reason: String,
    ) : ReadDecision
}

object ReadPolicy {
    fun decide(
        request: StandardRead,
        lease: SessionLease?,
        authority: ReadAuthority,
    ): ReadDecision {
        if (lease == null) return ReadDecision.Deny("no active lease")
        if (lease.generation != authority.currentGeneration) return ReadDecision.Deny("stale lease generation")
        if (request.purpose !in authority.allowedPurposes) return ReadDecision.Deny("purpose not authorized")
        val modeAllows =
            when (request.purpose) {
                // Standard setup and discovery are allowed in every lease mode, but only with an explicit purpose grant.
                ReadPurpose.SETUP, ReadPurpose.DISCOVERY -> true
                ReadPurpose.SAMPLE -> lease.mode == LeaseMode.RECORDING || lease.mode == LeaseMode.FOREGROUND_SETUP
                ReadPurpose.PARKED_DIAGNOSTIC -> lease.mode == LeaseMode.PARKED_DIAGNOSTIC && authority.parkedConfirmed
                ReadPurpose.REVIEWED_CANDIDATE -> false
            }
        return if (modeAllows) ReadDecision.Allow else ReadDecision.Deny("lease mode does not permit purpose")
    }
}
