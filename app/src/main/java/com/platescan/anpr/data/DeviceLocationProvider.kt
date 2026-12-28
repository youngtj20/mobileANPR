package com.platescan.anpr.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Device GPS/network location sent with every search and heartbeat. */
data class DeviceLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
)

/**
 * Reads the device's current location using the platform [LocationManager] (no Google Play
 * Services dependency). Returns null when location permission is missing or no fix is available.
 */
class DeviceLocationProvider(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val prefs = appContext.getSharedPreferences("platescan_location", Context.MODE_PRIVATE)

    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Returns the best available location: a recent last-known fix is used immediately; otherwise
     * a single fresh fix is requested (network provider first for speed, GPS when only GPS is
     * enabled) and the newer of the fresh / last-known fixes wins. If no fix is available right
     * now, the most recent location previously obtained is returned so every search request still
     * carries the last known device position.
     */
    suspend fun currentLocation(timeoutMs: Long = 2500L): DeviceLocation? =
        withContext(Dispatchers.IO) {
            if (!hasPermission()) return@withContext null
            val manager = locationManager
            val last = manager?.let { runCatching { lastKnownBest(it) }.getOrNull() }
            if (last != null && System.currentTimeMillis() - last.time <= FRESH_FIX_MS) {
                cache(last)
                return@withContext last.toDeviceLocation()
            }

            val fresh = if (manager != null) {
                runCatching { requestSingleFix(manager, timeoutMs) }.getOrNull()
            } else {
                null
            }
            val best = listOfNotNull(fresh, last).maxByOrNull { it.time }
            if (best != null) {
                cache(best)
                val current = best.toDeviceLocation()
                if (current != null) return@withContext current
            }
            cachedLocation()?.toDeviceLocation()
        }

    private fun cachedLocation(): Location? {
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lng = prefs.getString(KEY_LNG, null)?.toDoubleOrNull() ?: return null
        return Location("cached").apply {
            latitude = lat
            longitude = lng
            time = prefs.getLong(KEY_TIME, 0L)
            val cachedAccuracy = prefs.getString(KEY_ACCURACY, null)?.toFloatOrNull()
            if (cachedAccuracy != null && cachedAccuracy.isFinite()) accuracy = cachedAccuracy
        }
    }

    private fun cache(location: Location) {
        val editor = prefs.edit()
            .putString(KEY_LAT, location.latitude.toString())
            .putString(KEY_LNG, location.longitude.toString())
            .putLong(KEY_TIME, location.time)
        if (location.hasAccuracy() && location.accuracy.isFinite()) {
            editor.putString(KEY_ACCURACY, location.accuracy.toString())
        } else {
            editor.remove(KEY_ACCURACY)
        }
        editor.apply()
    }

    @SuppressLint("MissingPermission")
    private fun lastKnownBest(manager: LocationManager): Location? {
        if (!hasPermission()) return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        return providers.mapNotNull { provider ->
            runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            }.getOrNull()
        }.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleFix(manager: LocationManager, timeoutMs: Long): Location? {
        if (!hasPermission()) return null
        val provider = when {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> return null
        }
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { runCatching { signal.cancel() } }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        manager.getCurrentLocation(
                            provider,
                            signal,
                            ContextCompat.getMainExecutor(appContext),
                        ) { location ->
                            if (cont.isActive) cont.resume(location)
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        manager.requestSingleUpdate(
                            provider,
                            { location -> if (cont.isActive) cont.resume(location) },
                            Looper.getMainLooper(),
                        )
                    }
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private fun Location.toDeviceLocation(): DeviceLocation? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        return DeviceLocation(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = if (hasAccuracy() && accuracy.isFinite()) accuracy else null,
        )
    }

    private companion object {
        const val FRESH_FIX_MS = 120_000L
        const val KEY_LAT = "lat"
        const val KEY_LNG = "lng"
        const val KEY_ACCURACY = "accuracy"
        const val KEY_TIME = "time"
    }
}
