package ro.drivingcoach.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import ro.drivingcoach.core.domain.AdapterDirectory
import ro.drivingcoach.core.domain.CapabilityHistory
import ro.drivingcoach.core.domain.GarageRepository
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.PairedAdapter
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.SelectionBinder
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.SetupSource
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.VehicleProfileRepository

sealed interface ConnectionState {
    data object Connecting : ConnectionState

    data class Failed(
        val reason: LinkFailure,
    ) : ConnectionState

    data class Ended(
        val frame: SetupFrame,
    ) : ConnectionState

    data class Connected(
        val selection: GarageSelection,
        val frame: SetupFrame,
    ) : ConnectionState
}

object VerifyIdentity {
    fun check(
        target: SetupTarget,
        evidence: IdentityEvidence,
    ) {
        if (!target.parked || evidence == IdentityEvidence.MISMATCH) throw LinkException(LinkFailure.WRONG_CAR)
        if (!target.compareVin && evidence != IdentityEvidence.MANUAL) throw LinkException(LinkFailure.SELECTION)
    }
}

class ConnectVehicle(
    private val garage: GarageRepository,
    private val catalog: VehicleProfileRepository,
    private val binder: SelectionBinder,
    private val directory: AdapterDirectory,
    private val source: SetupSource,
    private val replay: SetupSource,
    private val history: CapabilityHistory,
    private val utc: () -> Long = System::currentTimeMillis,
) {
    suspend fun paired(): List<PairedAdapter> = directory.paired(garage.snapshot().adapters)

    fun connect(
        selection: GarageSelection,
        adapter: PairedAdapter,
        parked: Boolean,
        consent: Boolean,
    ): Flow<ConnectionState> =
        flow<ConnectionState> {
            if (!adapter.supported) throw LinkException(LinkFailure.UNSUPPORTED)
            val snapshot = garage.snapshot()
            if (snapshot.selection != selection || !parked) throw LinkException(LinkFailure.SELECTION)
            val vehicle = snapshot.vehicles.singleOrNull { it.id == selection.vehicleId } ?: throw LinkException(LinkFailure.SELECTION)
            val profile =
                catalog.catalog().singleOrNull { it.id == vehicle.catalogId && it.digest == vehicle.catalogDigest }
                    ?: throw LinkException(LinkFailure.SELECTION)
            val target = SetupTarget(vehicle.id, adapter.id, profile.powertrain == Powertrain.ELECTRIC, parked, consent)
            val binding = directory.binding(adapter.id)
            check(binding.id == adapter.id)
            var pinned: GarageSelection? = null
            var latest: SetupFrame? = null
            emit(ConnectionState.Connecting)
            source.observe(target).collect { frame ->
                VerifyIdentity.check(target, frame.identity)
                check(frame.snapshot.origin == Origin.STANDARD_OBD)
                val current = pinned ?: binder.bind(selection, binding, utc()).also { pinned = it }
                if (current.vehicleId != vehicle.id || current.adapterId != binding.id || binder.currentSelection() != current) {
                    throw LinkException(LinkFailure.SELECTION)
                }
                if (latest?.snapshot?.revision != frame.snapshot.revision) history.record(current, vehicle, frame, utc())
                latest = frame
                emit(ConnectionState.Connected(current, frame))
            }
            emit(ConnectionState.Ended(latest ?: throw LinkException(LinkFailure.DISCONNECTED)))
        }.catch { failure ->
            if (failure is CancellationException) throw failure
            val reason =
                when (failure) {
                    is LinkException -> failure.reason
                    is SecurityException -> LinkFailure.PERMISSION
                    else -> LinkFailure.DISCONNECTED
                }
            emit(ConnectionState.Failed(reason))
        }

    // Replay never accesses a real selection, directory, identity vault or repository.
    fun demo(): Flow<SetupFrame> = replay.observe(SetupTarget(InstanceId.random(), "synthetic", false, true, false))
}
