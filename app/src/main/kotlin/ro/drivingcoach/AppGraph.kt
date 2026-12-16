package ro.drivingcoach

import android.content.res.AssetManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.application.LoadGarage
import ro.drivingcoach.data.vehiclecatalog.BundledCatalog

class AppGraph(
    assets: AssetManager,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val garage =
        LoadGarage(
            BundledCatalog {
                val names = requireNotNull(assets.list("vehicle-profiles"))
                names
                    .filter { it.endsWith(".json") && !it.endsWith(".schema.json") }
                    .associateWith { name ->
                        assets.open("vehicle-profiles/$name").use { it.readBytes() }
                    }
            },
        )

    suspend fun loadGarage() = withContext(io) { garage() }
}
