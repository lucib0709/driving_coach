package ro.drivingcoach.data.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// Version 1 is the first schema. No destructive fallback is configured. Future versions need explicit migrations.
@Database(
    entities = [VehicleEntity::class, DriverEntity::class, AdapterEntity::class, SelectionEntity::class, SelectionRevisionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CoachDatabase : RoomDatabase() {
    abstract fun garage(): GarageDao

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
