package com.diy.homeview.data.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A place to show the weather for. The coordinates and the name always travel together, so the label never names one
 * town while the numbers point at another. [name] is null when the town could not be looked up ("My location").
 * Coordinates are rounded to 2 decimals (about 1 km): enough for weather, and no more precise than that leaves the phone.
 */
data class Place(val latitude: Double, val longitude: Double, val name: String?) {
    /** "6.93" style, always with a dot whatever the phone's language, for the request URL. */
    val latText: String get() = String.format(Locale.US, "%.2f", latitude)
    val lngText: String get() = String.format(Locale.US, "%.2f", longitude)

    companion object {
        /** Until the user allows location (or if they never do). */
        val Default = Place(6.93, 79.86, "Colombo")

        fun rounded(latitude: Double, longitude: Double, name: String?) =
            Place((latitude * 100).roundToInt() / 100.0, (longitude * 100).roundToInt() / 100.0, name)
    }
}

/**
 * The phone's approximate location for the weather (DECISIONS D19). Only the coarse permission, never GPS:
 * 1. the location the phone already knows (free, from any provider), if it is under 30 minutes old;
 * 2. otherwise one fresh fix from the network provider (Wi-Fi and cell towers), at most 10 s;
 * 3. otherwise the last place Vibe saved, then Colombo.
 * The town's name comes from Android's Geocoder, looked up only when the place changes. Called once per weather refresh
 * (every 10 minutes while Vibe is on screen), so it never listens in the background.
 */
class PhoneLocation(context: Context) {
    private val app = context.applicationContext
    private val manager = app.getSystemService(LocationManager::class.java)
    private val prefs = app.getSharedPreferences("weather_place", Context.MODE_PRIVATE)
    private val executor = Executors.newSingleThreadExecutor()

    fun permitted(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The last place found, kept on the phone (backups are off), so the screens start on it instead of Colombo. */
    fun saved(): Place? {
        if (!prefs.contains(KEY_LAT)) return null
        return Place(
            prefs.getFloat(KEY_LAT, 0f).toDouble(),
            prefs.getFloat(KEY_LNG, 0f).toDouble(),
            prefs.getString(KEY_NAME, null),
        )
    }

    /** Where to show the weather for now. Never throws. */
    suspend fun current(): Place {
        val saved = saved()
        if (!permitted() || manager == null) return saved ?: Place.Default
        val fix = runCatching { locate() }.getOrNull() ?: return saved ?: Place.Default
        val near = Place.rounded(fix.latitude, fix.longitude, null)
        // Same place as last time: keep its name, no lookup.
        if (saved != null && saved.name != null && abs(saved.latitude - near.latitude) < 0.005 && abs(saved.longitude - near.longitude) < 0.005) {
            return saved
        }
        val place = near.copy(name = townName(fix))
        prefs.edit()
            .putFloat(KEY_LAT, place.latitude.toFloat())
            .putFloat(KEY_LNG, place.longitude.toFloat())
            .apply { if (place.name != null) putString(KEY_NAME, place.name) else remove(KEY_NAME) }
            .apply()
        return place
    }

    fun close() = executor.shutdown()

    private suspend fun locate(): Location? {
        val m = manager ?: return null
        val known = m.allProviders.mapNotNull { p -> runCatching { m.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
        val ageMillis = known?.let { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000 }
        if (known != null && ageMillis != null && ageMillis < FreshMillis) return known
        val fresh = if (runCatching { m.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            withTimeoutOrNull(FixTimeoutMillis) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    runCatching {
                        LocationManagerCompat.getCurrentLocation(m, LocationManager.NETWORK_PROVIDER, cancel, executor) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
        } else {
            null
        }
        return fresh ?: known
    }

    /** The town or suburb, in the phone's language. Null if there is no Geocoder, no network or no answer in 5 s. */
    private suspend fun townName(loc: Location): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(app, Locale.getDefault())
        val address = withTimeoutOrNull(GeocodeTimeoutMillis) {
            if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine<android.location.Address?> { cont ->
                    runCatching {
                        geocoder.getFromLocation(loc.latitude, loc.longitude, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    runCatching { geocoder.getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull() }.getOrNull()
                }
            }
        } ?: return null
        return listOf(address.locality, address.subLocality, address.subAdminArea, address.adminArea)
            .firstOrNull { !it.isNullOrBlank() }
    }

    private companion object {
        const val KEY_LAT = "lat"
        const val KEY_LNG = "lng"
        const val KEY_NAME = "name"
        const val FreshMillis = 30 * 60_000L
        const val FixTimeoutMillis = 10_000L
        const val GeocodeTimeoutMillis = 5_000L
    }
}
