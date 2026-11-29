package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.Sensitivity
import javax.inject.Inject

enum class SmogCastStatus { CLEAN, CLEARING, STEADY, PEAK_ACTIVE }

/** Per-minute PM2.5 projection for the next [HORIZON_MIN] minutes, plus when the air is expected to clear. */
data class SmogCast(
    /** Index = minutes from now, size = HORIZON_MIN + 1. */
    val pm25PerMinute: List<Double>,
    val status: SmogCastStatus,
    val clearingInMinutes: Int?,
    val clearingAtMillis: Long?,
) {
    companion object { const val HORIZON_MIN = 120 }
}

/** Builds the MinuteCast-style dispersion trend by interpolating Open-Meteo's hourly PM2.5 values. */
class BuildSmogCastUseCase @Inject constructor() {

    operator fun invoke(hourly: List<HourlyPoint>, nowMillis: Long = System.currentTimeMillis()): SmogCast {
        if (hourly.isEmpty()) return SmogCast(List(SmogCast.HORIZON_MIN + 1) { 0.0 }, SmogCastStatus.CLEAN, null, null)
        val samples = List(SmogCast.HORIZON_MIN + 1) { m -> pm25At(hourly, nowMillis + m * MINUTE_MS) }
        val current = samples.first()
        if (current <= CLEAN_PM25) return SmogCast(samples, SmogCastStatus.CLEAN, null, null)

        val target = maxOf(CLEAN_PM25, current * CLEARING_FACTOR)
        val m = samples.indexOfFirst { it <= target }
        if (m > 0) return SmogCast(samples, SmogCastStatus.CLEARING, m, nowMillis + m * MINUTE_MS)
        val status = if (current >= PEAK_PM25) SmogCastStatus.PEAK_ACTIVE else SmogCastStatus.STEADY
        return SmogCast(samples, status, null, null)
    }

    companion object {
        const val CLEAN_PM25 = 12.0
        const val PEAK_PM25 = 55.0
        private const val CLEARING_FACTOR = 0.75
        private const val MINUTE_MS = 60_000L

        fun pm25At(hourly: List<HourlyPoint>, millis: Long): Double {
            val sorted = hourly
            if (millis <= sorted.first().epochMillis) return sorted.first().pm25
            for (i in 0 until sorted.lastIndex) {
                val a = sorted[i]; val b = sorted[i + 1]
                if (millis <= b.epochMillis) {
                    val f = (millis - a.epochMillis).toDouble() / (b.epochMillis - a.epochMillis).coerceAtLeast(1)
                    return a.pm25 + (b.pm25 - a.pm25) * f
                }
            }
            return sorted.last().pm25
        }
    }
}

enum class TileLevel { GOOD, CAUTION, AVOID }
enum class HealthTileKind { RUNNING, COMMUTE, VENTILATION, KIDS_SENIORS }

data class HealthTile(val kind: HealthTileKind, val title: String, val status: String, val level: TileLevel)

/** Derives the 2x2 Health & Activities guidance from live PM2.5, the ventilation window and household personas. */
object HealthActivities {
    private const val MODERATE = 12.0
    private const val UNHEALTHY = 35.4
    private const val SENSITIVE_SCALE = 0.7

    fun build(pm25: Double, personas: List<HouseholdPersona>, ventilation: VentilationResult?): List<HealthTile> {
        val hasVulnerable = personas.any { it.ageGroup != AgeGroup.ADULT || it.sensitivity == Sensitivity.ASTHMA || it.sensitivity == Sensitivity.HEART }
        val vulnerableScale = if (hasVulnerable) SENSITIVE_SCALE else 1.0

        val running = when {
            pm25 <= MODERATE -> HealthTile(HealthTileKind.RUNNING, "Running", "Great For Outdoor Runs", TileLevel.GOOD)
            pm25 <= UNHEALTHY * vulnerableScale -> HealthTile(HealthTileKind.RUNNING, "Running", "Go Easy Outdoors", TileLevel.CAUTION)
            else -> HealthTile(HealthTileKind.RUNNING, "Running", "Avoid Outdoor Exercise", TileLevel.AVOID)
        }
        val commute = when {
            pm25 <= MODERATE -> HealthTile(HealthTileKind.COMMUTE, "Commute", "Clear To Travel", TileLevel.GOOD)
            pm25 <= UNHEALTHY * 1.5 -> HealthTile(HealthTileKind.COMMUTE, "Commute", "Mask Recommended", TileLevel.CAUTION)
            else -> HealthTile(HealthTileKind.COMMUTE, "Commute", "N95 Mask Required", TileLevel.AVOID)
        }
        val vent = when {
            ventilation?.isOpenNow == true -> HealthTile(HealthTileKind.VENTILATION, "Ventilation", "Open Windows Now", TileLevel.GOOD)
            pm25 > UNHEALTHY -> HealthTile(HealthTileKind.VENTILATION, "Ventilation", "Keep Windows Closed", TileLevel.AVOID)
            else -> HealthTile(HealthTileKind.VENTILATION, "Ventilation", "Open Briefly Only", TileLevel.CAUTION)
        }
        val kids = when {
            pm25 <= MODERATE * vulnerableScale -> HealthTile(HealthTileKind.KIDS_SENIORS, "Kids & Seniors", "Safe To Play Outside", TileLevel.GOOD)
            pm25 <= UNHEALTHY * vulnerableScale -> HealthTile(HealthTileKind.KIDS_SENIORS, "Kids & Seniors", "Keep Outdoor Time Short", TileLevel.CAUTION)
            else -> HealthTile(HealthTileKind.KIDS_SENIORS, "Kids & Seniors", "Limit Outdoor Play", TileLevel.AVOID)
        }
        return listOf(running, commute, vent, kids)
    }
}
