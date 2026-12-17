package ro.drivingcoach.core.domain

import kotlinx.coroutines.flow.Flow

enum class LinkFailure { PERMISSION, DISABLED, NO_RADIO, MISSING, UNSUPPORTED, TIMEOUT, DISCONNECTED, BUSY, WRONG_CAR, SELECTION, PROTOCOL }

class LinkException(
    val reason: LinkFailure,
) : Exception()

enum class IdentityEvidence { MANUAL, UNAVAILABLE, ENROLLED, MATCH, MISMATCH }

class PairedAdapter(
    val id: String,
    val label: String,
    val supported: Boolean,
)

data class SetupTarget(
    val vehicle: InstanceId,
    val adapterId: String,
    val electric: Boolean,
    val parked: Boolean,
    val compareVin: Boolean,
)

data class SetupFrame(
    val snapshot: CapabilitySnapshot,
    val protocol: String?,
    val identity: IdentityEvidence,
    val readings: Map<Signal, Reading>,
    val ratesHz: Map<Signal, Double>,
    val latest: Observation?,
)

// The UI receives aliases. The infrastructure layer resolves routing IDs only for a chosen alias.
interface AdapterDirectory {
    suspend fun paired(known: List<AdapterBinding>): List<PairedAdapter>

    fun binding(id: String): AdapterBinding
}

interface SetupSource {
    fun observe(target: SetupTarget): Flow<SetupFrame>
}

interface SelectionBinder {
    suspend fun currentSelection(): GarageSelection?

    suspend fun bind(
        expected: GarageSelection,
        adapter: AdapterBinding,
        atMillis: Long,
    ): GarageSelection
}
