package com.aeronest.app.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.data.local.SavedLocation
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class LocationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: PreferencesManager,
) {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Best available location: fresh fix -> last known -> persisted -> default city.
     * Always succeeds so the app works without permission.
     */
    @SuppressLint("MissingPermission")
    suspend fun resolveLocation(): SavedLocation {
        if (hasLocationPermission()) {
            val loc = runCatching {
                withTimeoutOrNull(8_000) {
                    client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token).await()
                } ?: client.lastLocation.await()
            }.getOrNull()
            if (loc != null) {
                val saved = SavedLocation(loc.latitude, loc.longitude, reverseGeocode(loc.latitude, loc.longitude))
                prefs.saveLocation(saved)
                return saved
            }
        }
        return prefs.lastLocation.first() ?: DEFAULT
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocode(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext "Your area"
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                withTimeoutOrNull(5_000) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<android.location.Address>) { cont.resume(addresses.firstOrNull()) }
                            override fun onError(errorMessage: String?) { cont.resume(null) }
                        })
                    }
                }
            } else geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
        }.getOrNull()
        address?.let { listOfNotNull(it.subLocality ?: it.locality, it.adminArea).distinct().joinToString(", ") }
            ?.ifBlank { null } ?: "Your area"
    }

    companion object {
        val DEFAULT = SavedLocation(28.6139, 77.2090, "New Delhi, Delhi")
    }
}
