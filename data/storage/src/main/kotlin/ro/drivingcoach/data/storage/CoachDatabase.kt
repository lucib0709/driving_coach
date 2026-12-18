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
        EventFeedbackEntity::class,
        ScoreRevisionEntity::class,
        CapabilityEntity::class,
        CapabilitySignalEntity::class,
    ],
    version = 7,
    autoMigrations = [
        AutoMigration(
            from = 1,
            to = 2,
        ), AutoMigration(
            from = 2,
            to = 3,
        ), AutoMigration(
            from = 3,
            to = 4,
        ), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7),
    ],
    exportSchema = true,
)
abstract class CoachDatabase : RoomDatabase() {
    abstract fun garage(): GarageDao

    abstract fun capabilities(): CapabilityDao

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
