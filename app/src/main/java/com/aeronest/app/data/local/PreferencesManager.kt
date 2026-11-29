package com.aeronest.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aeronest_prefs")

enum class DisplayMode(val label: String) {
    TELEMETRY_DARK("Telemetry Dark"),
    CALM_LIGHT("Calm Light"),
}

data class SavedLocation(val lat: Double, val lon: Double, val name: String)

@Singleton
class PreferencesManager @Inject constructor(@ApplicationContext private val context: Context) {

    private object Keys {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val LAT = doublePreferencesKey("last_lat")
        val LON = doublePreferencesKey("last_lon")
        val PLACE = stringPreferencesKey("last_place")
        val ACTIVE_SWAPS = stringSetPreferencesKey("active_swaps")
        val LAST_SEVERE_ALERT = longPreferencesKey("last_severe_alert")
        val LAST_VENT_ALERT = longPreferencesKey("last_vent_alert")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
    }

    private val store get() = context.dataStore

    val onboardingDone: Flow<Boolean> = store.data.map { it[Keys.ONBOARDED] ?: false }
    val activeSwapIds: Flow<Set<String>> = store.data.map { it[Keys.ACTIVE_SWAPS] ?: emptySet() }
    val lastLocation: Flow<SavedLocation?> = store.data.map { p ->
        val lat = p[Keys.LAT]; val lon = p[Keys.LON]
        if (lat != null && lon != null) SavedLocation(lat, lon, p[Keys.PLACE] ?: "Your area") else null
    }

    val displayMode: Flow<DisplayMode> = store.data.map { p ->
        DisplayMode.entries.firstOrNull { it.name == p[Keys.DISPLAY_MODE] } ?: DisplayMode.TELEMETRY_DARK
    }

    suspend fun setDisplayMode(mode: DisplayMode) = store.edit { it[Keys.DISPLAY_MODE] = mode.name }

    suspend fun setOnboardingDone(done: Boolean) = store.edit { it[Keys.ONBOARDED] = done }

    suspend fun saveLocation(loc: SavedLocation) = store.edit {
        it[Keys.LAT] = loc.lat; it[Keys.LON] = loc.lon; it[Keys.PLACE] = loc.name
    }

    suspend fun setSwapActive(id: String, active: Boolean) = store.edit {
        val cur = it[Keys.ACTIVE_SWAPS] ?: emptySet()
        it[Keys.ACTIVE_SWAPS] = if (active) cur + id else cur - id
    }

    suspend fun lastSevereAlert(): Long = store.data.first()[Keys.LAST_SEVERE_ALERT] ?: 0L
    suspend fun markSevereAlert(t: Long) = store.edit { it[Keys.LAST_SEVERE_ALERT] = t }
    suspend fun lastVentAlert(): Long = store.data.first()[Keys.LAST_VENT_ALERT] ?: 0L
    suspend fun markVentAlert(t: Long) = store.edit { it[Keys.LAST_VENT_ALERT] = t }
}
