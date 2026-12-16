package ro.drivingcoach

import android.content.Context
import ro.drivingcoach.core.application.GarageService
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RoomGarageRepository
import ro.drivingcoach.data.vehiclecatalog.BundledCatalog

class AppGraph(
    context: Context,
) {
    private val catalog =
        BundledCatalog {
            val names = requireNotNull(context.assets.list("vehicle-profiles"))
            names
                .filter { it.endsWith(".json") && !it.endsWith(".schema.json") }
                .associateWith { name ->
                    context.assets.open("vehicle-profiles/$name").use { it.readBytes() }
                }
        }

    private val database = CoachDatabase.open(context)

    val garageService = GarageService(RoomGarageRepository(database), catalog)
}
