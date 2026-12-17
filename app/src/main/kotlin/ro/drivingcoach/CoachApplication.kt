package ro.drivingcoach

import android.app.Application
import ro.drivingcoach.platform.recording.RecordingConfig
import ro.drivingcoach.platform.recording.ServiceControl

class CoachApplication : Application() {
    // One graph per process. The recording service and every Activity instance share it.
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        // No live session factory is installed yet: the adapter handoff to a recording lease is not built.
        // Starting is therefore refused before any foreground promotion, and the Trip tab says so.
        val settings =
            try {
                assets.open("config/recording-v1.json").bufferedReader().use { RecordingConfig.parse(it.readText()) }
            } catch (failure: Exception) {
                null
            }
        ServiceControl.install(null, settings)
    }
}
