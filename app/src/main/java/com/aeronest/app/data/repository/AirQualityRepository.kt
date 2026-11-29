package com.aeronest.app.data.repository

import com.aeronest.app.data.local.AppDatabase
import com.aeronest.app.data.local.ForecastCacheEntity
import com.aeronest.app.data.local.PersonaEntity
import com.aeronest.app.data.remote.AirQualityMapper
import com.aeronest.app.data.remote.GeminiService
import com.aeronest.app.data.remote.OpenMeteoApi
import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.CommuteMode
import com.aeronest.app.domain.model.DailyBrief
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.Sensitivity
import com.aeronest.app.domain.usecase.VentilationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AirQualityRepository @Inject constructor(
    private val api: OpenMeteoApi,
    private val db: AppDatabase,
    private val gemini: GeminiService,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Network first; then Room cache; finally a deterministic demo curve so the UI is never empty. */
    suspend fun getForecast(lat: Double, lon: Double, locationName: String): AirQualityForecast {
        val now = System.currentTimeMillis()
        try {
            val dto = api.getAirQuality(lat, lon)
            AirQualityMapper.toForecast(dto, locationName, now)?.let {
                db.forecastCacheDao().put(ForecastCacheEntity(json = json.encodeToString(it), savedAt = now))
                return it
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // fall through to cache
        }
        return cachedForecast()?.copy(locationName = locationName.ifBlank { "Your area" })
            ?: AirQualityMapper.demoForecast(locationName, lat, lon, now)
    }

    suspend fun cachedForecast(): AirQualityForecast? {
        val row = db.forecastCacheDao().get() ?: return null
        return runCatching { json.decodeFromString<AirQualityForecast>(row.json) }.getOrNull()
            ?.let { f ->
                val upcoming = f.hourly.filter { it.epochMillis + 3_600_000L > System.currentTimeMillis() }
                if (upcoming.isEmpty()) f.copy(isCached = true)
                else f.copy(hourly = upcoming, current = upcoming.first(), isCached = true)
            }
    }

    suspend fun dailyBrief(f: AirQualityForecast, v: VentilationResult, personas: List<HouseholdPersona>): DailyBrief =
        gemini.dailyBrief(f, v, personas)

    suspend fun ask(q: String, f: AirQualityForecast, v: VentilationResult, personas: List<HouseholdPersona>): String =
        gemini.answer(q, f, v, personas)

    fun observePersonas(): Flow<List<HouseholdPersona>> = db.personaDao().observeAll().map { l -> l.map { it.toDomain() } }
    suspend fun personas(): List<HouseholdPersona> = db.personaDao().getAll().map { it.toDomain() }

    suspend fun addPersona(p: HouseholdPersona) {
        db.personaDao().insert(PersonaEntity(name = p.name, ageGroup = p.ageGroup.name, sensitivity = p.sensitivity.name, commuteMode = p.commuteMode.name))
    }

    suspend fun removePersona(id: Long) = db.personaDao().delete(id)

    private fun PersonaEntity.toDomain() = HouseholdPersona(
        id, name,
        runCatching { AgeGroup.valueOf(ageGroup) }.getOrDefault(AgeGroup.ADULT),
        runCatching { Sensitivity.valueOf(sensitivity) }.getOrDefault(Sensitivity.NONE),
        runCatching { CommuteMode.valueOf(commuteMode) }.getOrDefault(CommuteMode.WFH),
    )
}
