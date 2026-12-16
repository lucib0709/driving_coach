package ro.drivingcoach.core.domain

import java.util.UUID

// Immutable identity of one owned car. Two instances of the same catalog model are distinct instances.
@JvmInline
value class InstanceId(
    val value: String,
) {
    init {
        require(runCatching { UUID.fromString(value).toString() == value }.getOrDefault(false)) { "instance ID must be a canonical UUID" }
    }

    companion object {
        fun random(): InstanceId = InstanceId(UUID.randomUUID().toString())
    }
}

// Catalog definition is pinned by revision and digest. Overrides are user-entered facts, never catalog facts.
data class VehicleInstance(
    val id: InstanceId,
    val catalogId: String,
    val catalogRevision: Int,
    val catalogDigest: String,
    val market: String?,
    val generation: String?,
    val modelYear: Int?,
    val engineCode: String?,
    val nickname: String?,
) {
    init {
        require(catalogId.matches(Regex("[a-z0-9-]{1,64}")))
        require(catalogRevision > 0 && catalogDigest.matches(Regex("[0-9a-f]{64}")))
        require(market == null || market.isNotBlank() && market.length <= 16)
        require(generation == null || generation.isNotBlank() && generation.length <= 32)
        require(modelYear == null || modelYear in 1886..2100)
        require(engineCode == null || engineCode.isNotBlank() && engineCode.length <= 32)
        require(nickname == null || nickname.isNotBlank() && nickname.length <= 40)
    }
}

// Driver identity is local and separate from the vehicle. Consent is a dated fact that can be revoked.
data class LocalDriver(
    val id: String,
    val nickname: String,
    val consentedAtMillis: Long?,
    val revokedAtMillis: Long?,
) {
    init {
        require(id.matches(Regex("[a-z0-9-]{8,64}")))
        require(nickname.isNotBlank() && nickname.length <= 40)
        require(consentedAtMillis == null || consentedAtMillis >= 0)
        require(revokedAtMillis == null || consentedAtMillis != null && revokedAtMillis >= consentedAtMillis)
    }

    // Consent is in force only when it was given and has not been revoked.
    val consentActive: Boolean get() = consentedAtMillis != null && revokedAtMillis == null
}

// Bonded adapter identity. The routing ID is sensitive and must never reach display models or logs.
data class AdapterBinding(
    val id: String,
    val routingId: String,
    val firmware: String?,
) {
    init {
        require(id.matches(Regex("[a-z0-9-]{8,64}")))
        require(routingId.isNotBlank() && routingId.length <= 64)
        require(firmware == null || firmware.length <= 64)
    }
}

data class GarageSelection(
    val revision: Long,
    val vehicleId: InstanceId?,
    val driverId: String?,
    val adapterId: String?,
)

// Pinned at each selection change so later trips can reference the exact catalog revision in force.
data class SelectionRevision(
    val revision: Long,
    val vehicleId: InstanceId?,
    val catalogRevision: Int?,
    val catalogDigest: String?,
    val driverId: String?,
    val adapterId: String?,
    val changedAtMillis: Long,
)

data class Garage(
    val vehicles: List<VehicleInstance>,
    val drivers: List<LocalDriver>,
    val adapters: List<AdapterBinding>,
    val selection: GarageSelection,
)

// Display model. It excludes sensitive identifiers by construction.
data class GarageVehicleView(
    val id: InstanceId,
    val catalogId: String,
    val nickname: String?,
    val market: String?,
    val modelYear: Int?,
)

fun Garage.displayVehicles(): List<GarageVehicleView> =
    vehicles.map { GarageVehicleView(it.id, it.catalogId, it.nickname, it.market, it.modelYear) }

interface GarageRepository {
    suspend fun snapshot(): Garage

    suspend fun saveVehicle(vehicle: VehicleInstance)

    // Removing a vehicle clears the selection if it was selected. The cleared state is recorded as a new revision.
    suspend fun removeVehicle(
        id: InstanceId,
        atMillis: Long,
    )

    suspend fun saveDriver(driver: LocalDriver)

    // Revocation takes effect immediately and removes the driver from the active selection.
    suspend fun revokeConsent(
        driverId: String,
        atMillis: Long,
    )

    suspend fun saveAdapter(adapter: AdapterBinding)

    // All-or-nothing selection change. A failure leaves the previous consistent selection in place.
    suspend fun select(
        vehicleId: InstanceId?,
        driverId: String?,
        adapterId: String?,
        atMillis: Long,
    ): SelectionRevision

    suspend fun revisions(): List<SelectionRevision>
}
