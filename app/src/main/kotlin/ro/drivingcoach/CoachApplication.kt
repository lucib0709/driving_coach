package ro.drivingcoach

import android.app.Application
import ro.drivingcoach.platform.recording.RecordingConfig
import ro.drivingcoach.platform.recording.ServiceControl

class CoachApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings =
            try {
                assets.open("config/recording-v1.json").bufferedReader().use { RecordingConfig.parse(it.readText()) }
            } catch (failure: Exception) {
                null
            }
        ServiceControl.install(null, settings)
    }
}
