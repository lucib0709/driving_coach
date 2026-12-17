package ro.drivingcoach.data.storage

import androidx.room.withTransaction
import ro.drivingcoach.core.domain.AdapterBinding
import ro.drivingcoach.core.domain.Garage
import ro.drivingcoach.core.domain.GarageRepository
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.LocalDriver
import ro.drivingcoach.core.domain.SelectionBinder
import ro.drivingcoach.core.domain.SelectionRevision
import ro.drivingcoach.core.domain.VehicleInstance

class RoomGarageRepository(
    private val db: CoachDatabase,
) : GarageRepository,
    SelectionBinder {
    private val dao = db.garage()

    override suspend fun snapshot(): Garage =
        db.withTransaction {
            Garage(
                vehicles = dao.vehicles().map { it.toDomain() },
                drivers = dao.drivers().map { it.toDomain() },
                adapters = dao.adapters().map { it.toDomain() },
                selection = dao.selection()?.toDomain() ?: GarageSelection(0, null, null, null),
            )
        }

    override suspend fun saveVehicle(vehicle: VehicleInstance) {
        dao.upsertVehicle(vehicle.toEntity())
    }

    override suspend fun removeVehicle(
        id: InstanceId,
        atMillis: Long,
    ) {
        db.withTransaction {
            val current = dao.selection()
            if (current?.vehicleId == id.value) {
                writeSelection(null, current.driverId, current.adapterId, atMillis)
            }
            db.capabilities().deleteForVehicle(id.value)
            dao.deleteVehicle(id.value)
        }
    }

    override suspend fun saveDriver(driver: LocalDriver) {
        dao.upsertDriver(driver.toEntity())
    }

    override suspend fun revokeConsent(
        driverId: String,
        atMillis: Long,
    ) {
        db.withTransaction {
            val existing = requireNotNull(dao.driver(driverId)) { "unknown driver" }
            require(existing.consentedAt != null) { "driver never consented" }
            dao.upsertDriver(existing.copy(revokedAt = atMillis))
            val current = dao.selection()
            if (current?.driverId == driverId) {
                writeSelection(current.vehicleId?.let(::InstanceId), null, current.adapterId, atMillis)
            }
        }
    }

    override suspend fun currentSelection(): GarageSelection? = dao.selection()?.toDomain()

    override suspend fun bind(
        expected: GarageSelection,
        adapter: AdapterBinding,
        atMillis: Long,
    ): GarageSelection =
        db.withTransaction {
            if (dao.selection()?.toDomain() != expected) throw LinkException(LinkFailure.SELECTION)
            val existing = dao.adapter(adapter.id)
            if (existing != null && existing.routingId != adapter.routingId) throw LinkException(LinkFailure.SELECTION)
            if (existing == null) dao.upsertAdapter(adapter.toEntity())
            if (expected.adapterId != adapter.id) writeSelection(expected.vehicleId, expected.driverId, adapter.id, atMillis)
            checkNotNull(dao.selection()).toDomain()
        }

    override suspend fun saveAdapter(adapter: AdapterBinding) {
        dao.upsertAdapter(adapter.toEntity())
    }

    override suspend fun select(
        vehicleId: InstanceId?,
        driverId: String?,
        adapterId: String?,
        atMillis: Long,
    ): SelectionRevision =
        db.withTransaction {
            // Every reference is verified inside the transaction. Any failure rolls back to the previous selection.
            vehicleId?.let { requireNotNull(dao.vehicle(it.value)) { "unknown vehicle" } }
            driverId?.let {
                val driver = requireNotNull(dao.driver(it)) { "unknown driver" }
                require(driver.consentedAt != null && driver.revokedAt == null) { "driver consent is not active" }
            }
            adapterId?.let { requireNotNull(dao.adapter(it)) { "unknown adapter" } }
            writeSelection(vehicleId, driverId, adapterId, atMillis)
        }

    override suspend fun revisions(): List<SelectionRevision> = dao.revisions().map { it.toDomain() }

    // Caller holds the transaction. Writes the selection row and its pinned revision together.
    private suspend fun writeSelection(
        vehicleId: InstanceId?,
        driverId: String?,
        adapterId: String?,
        atMillis: Long,
    ): SelectionRevision {
        val previous = dao.selection()?.revision ?: 0L
        val next = previous + 1
        val vehicle = vehicleId?.let { dao.vehicle(it.value) }
        dao.writeSelection(SelectionEntity(SELECTION_SINGLETON, next, vehicleId?.value, driverId, adapterId))
        val pinned =
            SelectionRevisionEntity(
                revision = next,
                vehicleId = vehicleId?.value,
                catalogRevision = vehicle?.catalogRevision,
                catalogDigest = vehicle?.catalogDigest,
                driverId = driverId,
                adapterId = adapterId,
                changedAt = atMillis,
            )
        dao.insertRevision(pinned)
        return pinned.toDomain()
    }
}
