package com.aeronest.app.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aeronest.app.data.local.PreferencesManager
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.domain.model.RiskLevel
import com.aeronest.app.domain.usecase.CalculateVentilationWindowUseCase
import com.aeronest.app.util.LocationHelper
import com.aeronest.app.widget.AeroNestWidget
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@HiltWorker
class SmogMonitorWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val repo: AirQualityRepository,
    private val prefs: PreferencesManager,
    private val notifications: NotificationHelper,
    private val ventilation: CalculateVentilationWindowUseCase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        // Background runs use the last known location; no background-location permission needed.
        val loc = prefs.lastLocation.first() ?: LocationHelper.DEFAULT
        val forecast = repo.getForecast(loc.lat, loc.lon, loc.name)
        val v = ventilation(forecast.hourly)
        val now = System.currentTimeMillis()
        val cur = forecast.current

        val severeNow = cur.risk == RiskLevel.SEVERE
        if (severeNow && now - prefs.lastSevereAlert() > SEVERE_COOLDOWN_MS) {
            notifications.notifySevere(cur.usAqi, cur.pm25.roundToInt())
            prefs.markSevereAlert(now)
        } else if (!severeNow && v.isOpenNow && v.dropPercent >= MIN_DROP_PERCENT &&
            now - prefs.lastVentAlert() > VENT_COOLDOWN_MS
        ) {
            notifications.notifyVentilationOpen(v.dropPercent)
            prefs.markVentAlert(now)
        }

        AeroNestWidget().updateAll(context)
        Result.success()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    companion object {
        private const val SEVERE_COOLDOWN_MS = 6 * 3_600_000L
        private const val VENT_COOLDOWN_MS = 12 * 3_600_000L
        private const val MIN_DROP_PERCENT = 25
        private const val UNIQUE_NAME = "smog_monitor"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SmogMonitorWorker>(3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
