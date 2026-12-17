package ro.drivingcoach.data.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick

// Only invoked for the opted-in, location-typed foreground service. Uses the platform's satellite provider.
class GnssSource(
    private val context: Context,
    private val intervalMillis: Long,
) {
    private fun permitted() = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun mock(fix: Location) = if (Build.VERSION.SDK_INT >= 31) fix.isMock else fix.isFromMockProvider

    fun observe(): kotlinx.coroutines.flow.Flow<Observation> {
        val locations =
            callbackFlow {
                val manager = context.getSystemService(LocationManager::class.java)
                val provider = LocationManager.GPS_PROVIDER
                if (!permitted() || !manager.isProviderEnabled(provider)) {
                    close()
                    return@callbackFlow
                }
                val listener =
                    object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (!permitted()) {
                                close()
                            } else if (!mock(location)) {
                                trySend(Location(location))
                            }
                        }

                        override fun onProviderDisabled(provider: String) {
                            close()
                        }

                        override fun onProviderEnabled(provider: String) = Unit

                        @Deprecated("Retained for platform compatibility")
                        @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
                        override fun onStatusChanged(
                            provider: String?,
                            status: Int,
                            extras: android.os.Bundle?,
                        ) = Unit
                    }
                try {
                    // Android can revoke while-in-use access between the initial provider check and this call.
                    if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                        close()
                        return@callbackFlow
                    }
                    manager.requestLocationUpdates(provider, intervalMillis, 0f, listener, Looper.getMainLooper())
                    awaitClose()
                } catch (_: SecurityException) {
                    close()
                } finally {
                    manager.removeUpdates(listener)
                }
            }
        val observations =
            flow {
                var previous = 0L
                locations.collect { fix ->
                    val now = SystemClock.elapsedRealtimeNanos()
                    val event = fix.elapsedRealtimeNanos
                    if (!permitted() || event !in (previous + 1)..now || now - event > 2 * intervalMillis * 1_000_000L) return@collect
                    if (!fix.hasAccuracy() ||
                        fix.accuracy <= 0f ||
                        fix.latitude !in -90.0..90.0 ||
                        fix.longitude !in -180.0..180.0
                    ) {
                        return@collect
                    }
                    previous = event
                    val at = Tick(event)
                    val data =
                        buildMap {
                            put(Signal.GNSS_LATITUDE, fix.latitude)
                            put(Signal.GNSS_LONGITUDE, fix.longitude)
                            put(Signal.GNSS_ACCURACY, fix.accuracy.toDouble())
                            if (fix.hasSpeed()) put(Signal.GNSS_SPEED, fix.speed.toDouble())
                            if (fix.hasBearing()) put(Signal.GNSS_BEARING, fix.bearing.toDouble())
                        }
                    data.forEach { (signal, value) ->
                        if (value.isFinite()) emit(Observation("gnss", Telemetry.Sample(at, signal, Origin.PHONE, Reading.Measured(value))))
                    }
                }
            }
        return observations
    }
}
