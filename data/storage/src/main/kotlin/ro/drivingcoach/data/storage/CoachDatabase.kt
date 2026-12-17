package ro.drivingcoach.data.storage

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VehicleEntity::class,
        DriverEntity::class,
        AdapterEntity::class,
        SelectionEntity::class,
        SelectionRevisionEntity::class,
        TripEntity::class,
        SegmentEntity::class,
        CheckpointEntity::class,
        ChunkEntity::class,
        GapEntity::class,
        EventEntity::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
    exportSchema = true,
)
abstract class CoachDatabase : RoomDatabase() {
    abstract fun garage(): GarageDao

    abstract fun trips(): TripDao

    companion object {
        const val FILE_NAME = "coach.db"

        fun open(
            context: Context,
            fileName: String = FILE_NAME,
        ): CoachDatabase = Room.databaseBuilder(context.applicationContext, CoachDatabase::class.java, fileName).build()

        fun inMemory(context: Context): CoachDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, CoachDatabase::class.java).build()
    }
}
