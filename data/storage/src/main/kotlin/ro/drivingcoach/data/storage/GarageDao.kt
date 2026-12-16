package ro.drivingcoach.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface GarageDao {
    @Query("SELECT * FROM vehicle_instance ORDER BY instanceId")
    suspend fun vehicles(): List<VehicleEntity>

    @Query("SELECT * FROM vehicle_instance WHERE instanceId = :id")
    suspend fun vehicle(id: String): VehicleEntity?

    @Upsert
    suspend fun upsertVehicle(vehicle: VehicleEntity)

    @Query("DELETE FROM vehicle_instance WHERE instanceId = :id")
    suspend fun deleteVehicle(id: String): Int

    @Query("SELECT * FROM local_driver ORDER BY driverId")
    suspend fun drivers(): List<DriverEntity>

    @Query("SELECT * FROM local_driver WHERE driverId = :id")
    suspend fun driver(id: String): DriverEntity?

    @Upsert
    suspend fun upsertDriver(driver: DriverEntity)

    @Query("SELECT * FROM adapter_binding ORDER BY adapterId")
    suspend fun adapters(): List<AdapterEntity>

    @Query("SELECT * FROM adapter_binding WHERE adapterId = :id")
    suspend fun adapter(id: String): AdapterEntity?

    @Upsert
    suspend fun upsertAdapter(adapter: AdapterEntity)

    @Query("SELECT * FROM garage_selection WHERE singletonId = $SELECTION_SINGLETON")
    suspend fun selection(): SelectionEntity?

    @Upsert
    suspend fun writeSelection(selection: SelectionEntity)

    @Insert
    suspend fun insertRevision(revision: SelectionRevisionEntity)

    @Query("SELECT * FROM selection_revision ORDER BY revision")
    suspend fun revisions(): List<SelectionRevisionEntity>
}
