package ro.drivingcoach

import android.app.Application
import ro.drivingcoach.platform.recording.RecordingConfig
import ro.drivingcoach.platform.recording.ServiceControl

class CoachApplication : Application() {
    // The graph stays per Activity for now. A process-wide graph would keep a Room connection open across the garage
    // tests that delete the database. Revisit it together with the live session factory.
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
