package com.aeronest.app.data.repository

import com.aeronest.app.data.local.AppDatabase
import com.aeronest.app.data.local.ExposureLogEntity
import com.aeronest.app.data.local.MicroPlumeEntity
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.data.remote.GeminiService
import com.aeronest.app.data.remote.PlumeClassification
import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.domain.model.ExposureSegment
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.model.MicroPlume
import com.aeronest.app.domain.model.PlumeSource
import com.aeronest.app.domain.usecase.CalculateInhaledDoseUseCase
import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.hypot

/** Persists activity segments and micro-plume reports, and prices each segment with the dose engine. */
@Singleton
class BreathBudgetRepository @Inject constructor(
    private val db: AppDatabase,
    private val airRepo: AirQualityRepository,
    private val doseUseCase: CalculateInhaledDoseUseCase,
    private val gemini: GeminiService,
    private val prefs: PreferencesManager,
) {
    private val mutex = Mutex()

    fun observeDay(epochDay: Long): Flow<List<ExposureSegment>> =
        db.exposureLogDao().observeDay(epochDay).map { rows -> rows.map { it.toSegment() } }

    fun observePlumes(): Flow<List<MicroPlume>> = db.microPlumeDao().observeRecent().map { rows -> rows.map { it.toDomain() } }

    /** Closes the previous segment (pricing it from the latest hourly PM2.5) and opens a new one. */
    suspend fun onActivityChange(activity: ActivityType, nowMillis: Long = System.currentTimeMillis(), hourly: List<HourlyPoint>? = null) =
        mutex.withLock {
            val dao = db.exposureLogDao()
            val open = dao.openSegment()
            if (open?.activityType == activity.name && open.dateEpochDay == today()) return@withLock
            val points = hourly ?: airRepo.cachedForecast()?.hourly.orEmpty()
            val plume = plumeMultiplier(nowMillis)
            open?.let {
                val dose = doseUseCase.doseForInterval(points, it.startTimeMillis, nowMillis, ActivityType.fromName(it.activityType), plume)
                dao.close(it.id, nowMillis, dose)
            }
            dao.insert(newSegment(activity, nowMillis, doseUseCase.pm25At(points, nowMillis)))
            dao.deleteBefore(today() - RETENTION_DAYS)
        }

    /** Starts a "still" baseline segment when nothing is open, and rolls over segments left from yesterday. */
    suspend fun ensureTracking(hourly: List<HourlyPoint>? = null) {
        val open = db.exposureLogDao().openSegment()
        val now = System.currentTimeMillis()
        if (open == null) onActivityChange(ActivityType.STILL_INDOOR, now, hourly)
        else if (open.dateEpochDay != today()) {
            val activity = ActivityType.fromName(open.activityType)
            val startOfToday = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            mutex.withLock {
                val points = hourly ?: airRepo.cachedForecast()?.hourly.orEmpty()
                db.exposureLogDao().close(open.id, startOfToday, doseUseCase.doseForInterval(points, open.startTimeMillis, startOfToday, activity))
            }
            db.exposureLogDao().insert(newSegment(activity, startOfToday, doseUseCase.pm25At(hourly.orEmpty(), startOfToday)))
        }
    }

    suspend fun plumeMultiplier(nowMillis: Long = System.currentTimeMillis()): Double {
        val loc = prefs.lastLocation.first() ?: return 1.0
        return plumeMultiplierAt(db.microPlumeDao().active(nowMillis).map { it.toDomain() }, loc.lat, loc.lon, nowMillis)
    }

    suspend fun classifyPlume(bitmap: Bitmap?, tagged: PlumeSource): PlumeClassification = gemini.classifyPlume(bitmap, tagged)

    suspend fun reportPlume(lat: Double, lon: Double, c: PlumeClassification, nowMillis: Long = System.currentTimeMillis()) {
        db.microPlumeDao().deleteExpired(nowMillis)
        db.microPlumeDao().insert(
            MicroPlumeEntity(
                latitude = lat, longitude = lon, sourceType = c.source.name,
                severityMultiplier = CalculateInhaledDoseUseCase.PLUME_MULTIPLIER,
                reportedAtMillis = nowMillis, expiresAtMillis = nowMillis + PLUME_TTL_MILLIS, summary = c.summary,
            ),
        )
    }

    private fun newSegment(activity: ActivityType, startMillis: Long, pm25: Double) = ExposureLogEntity(
        dateEpochDay = today(), startTimeMillis = startMillis, activityType = activity.name, ambientPm25 = pm25,
        ventilationRateM3PerHr = activity.ventilationM3PerHr, indoorAttenuationFactor = activity.indoorAttenuation,
    )

    private fun ExposureLogEntity.toSegment() =
        ExposureSegment(startTimeMillis, endTimeMillis, ActivityType.fromName(activityType), estimatedDoseMicrograms)

    private fun MicroPlumeEntity.toDomain() = MicroPlume(
        id, latitude, longitude, PlumeSource.fromName(sourceType) ?: PlumeSource.BIOMASS_SMOKE,
        severityMultiplier, reportedAtMillis, expiresAtMillis, summary,
    )

    companion object {
        const val PLUME_TTL_MILLIS = 2 * 3_600_000L
        const val PLUME_RADIUS_KM = 2.0
        private const val RETENTION_DAYS = 7L

        fun today(): Long = LocalDate.now().toEpochDay()

        /** Highest multiplier among unexpired plumes within [PLUME_RADIUS_KM] of the user, or 1.0. */
        fun plumeMultiplierAt(plumes: List<MicroPlume>, lat: Double, lon: Double, nowMillis: Long): Double =
            plumes.filter { it.expiresAtMillis > nowMillis && distanceKm(lat, lon, it.latitude, it.longitude) <= PLUME_RADIUS_KM }
                .maxOfOrNull { it.severityMultiplier } ?: 1.0

        private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dy = (lat2 - lat1) * 111.0
            val dx = (lon2 - lon1) * 111.0 * cos(Math.toRadians((lat1 + lat2) / 2))
            return hypot(dx, dy)
        }
    }
}
