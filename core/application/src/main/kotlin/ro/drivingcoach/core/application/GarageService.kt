package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.Garage
import ro.drivingcoach.core.domain.GarageRepository
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LocalDriver
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.SelectionRevision
import ro.drivingcoach.core.domain.VehicleDefinition
import ro.drivingcoach.core.domain.VehicleInstance
import ro.drivingcoach.core.domain.VehicleProfileRepository

// User input for one vehicle. Catalog facts are never typed here; the catalog ID selects them.
data class VehicleDraft(
    val catalogId: String,
    val market: String?,
    val generation: String?,
    val modelYear: Int?,
    val engineCode: String?,
    val nickname: String?,
    // Explicit acknowledgement that the model year differs from the profile year (a transition year).
    val transitionYearConfirmed: Boolean = false,
)

sealed interface SaveOutcome {
    data class Saved(
        val vehicle: VehicleInstance,
    ) : SaveOutcome

    data object NeedsPrivacyConsent : SaveOutcome

    data object NeedsTransitionConfirmation : SaveOutcome

    data class Rejected(
        val reason: String,
    ) : SaveOutcome
}

sealed interface DriverOutcome {
    data class Saved(
        val driver: LocalDriver,
    ) : DriverOutcome

    // Nothing is stored until the shared-driver notice is acknowledged for this person.
    data object NeedsConsent : DriverOutcome

    data class Rejected(
        val reason: String,
    ) : DriverOutcome
}

sealed interface HandoffOutcome {
    data object Ready : HandoffOutcome

    // Identity must be confirmed for this vehicle before any adapter connection starts.
    data object NeedsIdentityConfirmation : HandoffOutcome
}

// What the UI may say about a catalog entry. None of these labels means a measured capability.
enum class SupportLabel { UNVERIFIED_PROFILE, UNKNOWN_CAPABILITY, NOT_APPLICABLE_POWERTRAIN }

class GarageService(
    private val repository: GarageRepository,
    private val catalog: VehicleProfileRepository,
    private val newId: () -> InstanceId = InstanceId::random,
    private val newDriverId: () -> String = {
        java.util.UUID
            .randomUUID()
            .toString()
    },
) {
    suspend fun definitions(): List<VehicleDefinition> = catalog.catalog()

    suspend fun garage(): Garage = repository.snapshot()

    suspend fun save(
        instanceId: InstanceId?,
        draft: VehicleDraft,
        privacyAcknowledged: Boolean,
    ): SaveOutcome {
        // Nothing is written before the privacy notice is acknowledged.
        if (!privacyAcknowledged) return SaveOutcome.NeedsPrivacyConsent
        val definition =
            definitions().firstOrNull { it.id == draft.catalogId }
                ?: return SaveOutcome.Rejected("unknown catalog entry")
        val year = draft.modelYear
        if (year != null && definition.year != null && year != definition.year && !draft.transitionYearConfirmed) {
            return SaveOutcome.NeedsTransitionConfirmation
        }
        return try {
            val vehicle =
                VehicleInstance(
                    id = instanceId ?: newId(),
                    catalogId = definition.id,
                    catalogRevision = definition.revision,
                    catalogDigest = definition.digest,
                    market = draft.market?.trim()?.ifBlank { null },
                    generation = draft.generation?.trim()?.ifBlank { null },
                    modelYear = year,
                    engineCode = draft.engineCode?.trim()?.ifBlank { null },
                    nickname = draft.nickname?.trim()?.ifBlank { null },
                )
            repository.saveVehicle(vehicle)
            SaveOutcome.Saved(vehicle)
        } catch (failure: IllegalArgumentException) {
            SaveOutcome.Rejected(failure.message ?: "invalid vehicle")
        }
    }

    suspend fun select(
        vehicleId: InstanceId?,
        atMillis: Long,
    ): SelectionRevision {
        val current = repository.snapshot().selection
        return repository.select(vehicleId, current.driverId, current.adapterId, atMillis)
    }

    suspend fun addDriver(
        nickname: String,
        consentAcknowledged: Boolean,
        atMillis: Long,
    ): DriverOutcome {
        if (!consentAcknowledged) return DriverOutcome.NeedsConsent
        val name = nickname.trim()
        if (name.isEmpty() || name.length > 40) return DriverOutcome.Rejected("invalid nickname")
        val existing = repository.snapshot().drivers
        if (existing.any { it.consentActive && it.nickname.equals(name, ignoreCase = true) }) {
            return DriverOutcome.Rejected("duplicate nickname")
        }
        return try {
            val driver = LocalDriver(newDriverId(), name, consentedAtMillis = atMillis, revokedAtMillis = null)
            repository.saveDriver(driver)
            DriverOutcome.Saved(driver)
        } catch (failure: IllegalArgumentException) {
            DriverOutcome.Rejected(failure.message ?: "invalid driver")
        }
    }

    // Only a driver with consent in force can be selected. Null clears the driver.
    suspend fun selectDriver(
        driverId: String?,
        atMillis: Long,
    ): SelectionRevision {
        val garage = repository.snapshot()
        require(driverId == null || garage.drivers.any { it.id == driverId && it.consentActive }) { "driver has no active consent" }
        val current = garage.selection
        return repository.select(current.vehicleId, driverId, current.adapterId, atMillis)
    }

    // Revocation takes effect at once and removes the driver from the active selection.
    suspend fun revokeDriver(
        driverId: String,
        atMillis: Long,
    ) = repository.revokeConsent(driverId, atMillis)

    // A handoff needs the identity the user confirmed for this exact selection revision.
    fun handoff(
        selection: GarageSelection,
        confirmedVehicleId: InstanceId?,
    ): HandoffOutcome =
        if (selection.vehicleId != null && selection.vehicleId == confirmedVehicleId) {
            HandoffOutcome.Ready
        } else {
            HandoffOutcome.NeedsIdentityConfirmation
        }

    // Summaries carry the selection revision they were built from. A newer revision makes them stale.
    fun summaryIsCurrent(
        summaryRevision: Long,
        selection: GarageSelection,
    ): Boolean = summaryRevision == selection.revision

    fun duplicateNicknames(garage: Garage): Set<String> =
        garage.vehicles
            .mapNotNull { it.nickname?.lowercase() }
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys

    // Every bundled seed is unverified (BundledCatalog enforces this); only the generic entry has no seed profile.
    // Capability is never asserted from the catalog, so a non-generic profile is always unverified.
    fun support(definition: VehicleDefinition): SupportLabel =
        when {
            definition.powertrain == Powertrain.ELECTRIC -> SupportLabel.NOT_APPLICABLE_POWERTRAIN
            definition.generic -> SupportLabel.UNKNOWN_CAPABILITY
            else -> SupportLabel.UNVERIFIED_PROFILE
        }

    // Electric catalog entries need a visible note, because combustion-only standard PIDs do not apply to them.
    fun needsElectricNote(definition: VehicleDefinition): Boolean = definition.powertrain == Powertrain.ELECTRIC
}
