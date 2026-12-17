package ro.drivingcoach.feature.garage

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ro.drivingcoach.core.application.DriverOutcome
import ro.drivingcoach.core.application.GarageService
import ro.drivingcoach.core.application.HandoffOutcome
import ro.drivingcoach.core.application.SaveOutcome
import ro.drivingcoach.core.application.SupportLabel
import ro.drivingcoach.core.application.VehicleDraft
import ro.drivingcoach.core.domain.Garage
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.VehicleDefinition

data class GarageUiState(
    val loaded: Boolean = false,
    val catalogError: Boolean = false,
    val catalog: List<VehicleDefinition> = emptyList(),
    val garage: Garage? = null,
    // Identity is confirmed per selection; any selection change clears it.
    val confirmedVehicle: InstanceId? = null,
) {
    val selection: GarageSelection? get() = garage?.selection
}

// Holds the garage view state. All rules live in GarageService; this class only sequences calls and state.
class GarageStore(
    private val service: GarageService,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutable = MutableStateFlow(GarageUiState())
    val state: StateFlow<GarageUiState> = mutable.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        scope.launch {
            try {
                val catalog = service.definitions()
                val garage = service.garage()
                mutable.update { it.copy(loaded = true, catalogError = false, catalog = catalog, garage = garage) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutable.update { it.copy(loaded = true, catalogError = true) }
            }
        }
    }

    fun select(vehicle: InstanceId) {
        scope.launch {
            service.select(vehicle, clock())
            mutable.update { it.copy(confirmedVehicle = null) }
            reload()
        }
    }

    fun confirmIdentity() {
        val selected = state.value.selection?.vehicleId ?: return
        mutable.update { it.copy(confirmedVehicle = selected) }
    }

    fun adapterSetupReady(): Boolean {
        val selection = state.value.selection ?: return false
        return service.handoff(selection, state.value.confirmedVehicle) is HandoffOutcome.Ready
    }

    fun save(
        instanceId: InstanceId?,
        draft: VehicleDraft,
        privacyAcknowledged: Boolean,
        onResult: (SaveOutcome) -> Unit,
    ) {
        scope.launch {
            val outcome =
                try {
                    service.save(instanceId, draft, privacyAcknowledged)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    SaveOutcome.Rejected("storage")
                }
            if (outcome is SaveOutcome.Saved) reload()
            onResult(outcome)
        }
    }

    fun addDriver(
        nickname: String,
        consentAcknowledged: Boolean,
        onResult: (DriverOutcome) -> Unit,
    ) {
        scope.launch {
            val outcome =
                try {
                    service.addDriver(nickname, consentAcknowledged, clock())
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    DriverOutcome.Rejected("storage")
                }
            if (outcome is DriverOutcome.Saved) reload()
            onResult(outcome)
        }
    }

    fun selectDriver(driverId: String?) {
        scope.launch {
            try {
                service.selectDriver(driverId, clock())
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                // The previous selection stays in force.
            }
            mutable.update { it.copy(confirmedVehicle = null) }
            reload()
        }
    }

    fun revokeDriver(driverId: String) {
        scope.launch {
            try {
                service.revokeDriver(driverId, clock())
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                // Reload below shows what was actually stored.
            }
            mutable.update { it.copy(confirmedVehicle = null) }
            reload()
        }
    }

    fun support(definition: VehicleDefinition): SupportLabel = service.support(definition)

    fun duplicateNicknames(garage: Garage): Set<String> = service.duplicateNicknames(garage)
}
