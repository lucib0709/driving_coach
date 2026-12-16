package ro.drivingcoach.data.storage

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ro.drivingcoach.core.domain.AdapterBinding
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LocalDriver
import ro.drivingcoach.core.domain.SelectionRevision
import ro.drivingcoach.core.domain.VehicleInstance

// Catalog identity is pinned by revision and digest. Overrides live beside it and never replace catalog facts.
@Entity(tableName = "vehicle_instance", indices = [Index("catalogId")])
data class VehicleEntity(
    @PrimaryKey val instanceId: String,
    val catalogId: String,
    val catalogRevision: Int,
    val catalogDigest: String,
    val market: String?,
    val generation: String?,
    val modelYear: Int?,
    val engineCode: String?,
    val nickname: String?,
)

@Entity(tableName = "local_driver")
data class DriverEntity(
    @PrimaryKey val driverId: String,
    val nickname: String,
    val consentedAt: Long?,
    val revokedAt: Long?,
)

// Routing ID is sensitive. It is stored only here and never copied into display models.
@Entity(tableName = "adapter_binding")
data class AdapterEntity(
    @PrimaryKey val adapterId: String,
    val routingId: String,
    val firmware: String?,
)

// Current selection, one row. Changes are written only with a matching SelectionRevisionEntity in one transaction.
@Entity(
    tableName = "garage_selection",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["instanceId"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(entity = DriverEntity::class, parentColumns = ["driverId"], childColumns = ["driverId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(
            entity = AdapterEntity::class,
            parentColumns = ["adapterId"],
            childColumns = ["adapterId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("vehicleId"), Index("driverId"), Index("adapterId")],
)
data class SelectionEntity(
    @PrimaryKey val singletonId: Int,
    val revision: Long,
    val vehicleId: String?,
    val driverId: String?,
    val adapterId: String?,
)

// History is deliberately not foreign-keyed. Pinned facts must survive later removal of the vehicle or driver.
@Entity(tableName = "selection_revision", indices = [Index("vehicleId")])
data class SelectionRevisionEntity(
    @PrimaryKey val revision: Long,
    val vehicleId: String?,
    val catalogRevision: Int?,
    val catalogDigest: String?,
    val driverId: String?,
    val adapterId: String?,
    val changedAt: Long,
)

const val SELECTION_SINGLETON = 1

fun VehicleEntity.toDomain() =
    VehicleInstance(
        id = InstanceId(instanceId),
        catalogId = catalogId,
        catalogRevision = catalogRevision,
        catalogDigest = catalogDigest,
        market = market,
        generation = generation,
        modelYear = modelYear,
        engineCode = engineCode,
        nickname = nickname,
    )

fun VehicleInstance.toEntity() =
    VehicleEntity(
        instanceId = id.value,
        catalogId = catalogId,
        catalogRevision = catalogRevision,
        catalogDigest = catalogDigest,
        market = market,
        generation = generation,
        modelYear = modelYear,
        engineCode = engineCode,
        nickname = nickname,
    )

fun DriverEntity.toDomain() = LocalDriver(driverId, nickname, consentedAt, revokedAt)

fun LocalDriver.toEntity() = DriverEntity(id, nickname, consentedAtMillis, revokedAtMillis)

fun AdapterEntity.toDomain() = AdapterBinding(adapterId, routingId, firmware)

fun AdapterBinding.toEntity() = AdapterEntity(id, routingId, firmware)

fun SelectionEntity.toDomain() = GarageSelection(revision, vehicleId?.let { InstanceId(it) }, driverId, adapterId)

fun SelectionRevisionEntity.toDomain() =
    SelectionRevision(
        revision = revision,
        vehicleId = vehicleId?.let { InstanceId(it) },
        catalogRevision = catalogRevision,
        catalogDigest = catalogDigest,
        driverId = driverId,
        adapterId = adapterId,
        changedAtMillis = changedAt,
    )
