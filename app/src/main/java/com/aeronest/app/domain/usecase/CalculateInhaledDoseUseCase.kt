package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.domain.model.AgeGroup
import com.aeronest.app.domain.model.BreathBudgetState
import com.aeronest.app.domain.model.ExposureSegment
import com.aeronest.app.domain.model.HouseholdPersona
import com.aeronest.app.domain.model.HourlyPoint
import com.aeronest.app.domain.model.Sensitivity
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/**
 * Inhaled-dose physics:
 * `dose µg = PM2.5 µg/m³ × ventilation m³/hr × hours × indoor attenuation × plume multiplier`.
 */
class CalculateInhaledDoseUseCase @Inject constructor() {

    fun dose(
        ambientPm25: Double,
        ventilationM3PerHr: Double,
        durationHours: Double,
        indoorAttenuationFactor: Double,
        plumeMultiplier: Double = 1.0,
    ): Double = (ambientPm25.coerceAtLeast(0.0) * ventilationM3PerHr * durationHours.coerceAtLeast(0.0) *
        indoorAttenuationFactor * plumeMultiplier)

    fun dose(ambientPm25: Double, activity: ActivityType, durationHours: Double, plumeMultiplier: Double = 1.0): Double =
        dose(ambientPm25, activity.ventilationM3PerHr, durationHours, activity.indoorAttenuation, plumeMultiplier)

    /** Integrates the dose over [startMillis, endMillis) following the hourly PM2.5 curve. */
    fun doseForInterval(
        hourly: List<HourlyPoint>,
        startMillis: Long,
        endMillis: Long,
        activity: ActivityType,
        plumeMultiplier: Double = 1.0,
        fallbackPm25: Double = DEFAULT_PM25,
    ): Double {
        if (endMillis <= startMillis) return 0.0
        var total = 0.0
        var t = startMillis
        while (t < endMillis) {
            val stepEnd = minOf(t + STEP_MILLIS, endMillis)
            val mid = (t + stepEnd) / 2
            total += dose(pm25At(hourly, mid, fallbackPm25), activity, (stepEnd - t).toDouble() / HOUR_MILLIS, plumeMultiplier)
            t = stepEnd
        }
        return total
    }

    /**
     * PM2.5 at an instant. Outside the forecast window the same local hour of day is used
     * as a diurnal proxy, so past and far-future times still get a sensible value.
     */
    fun pm25At(hourly: List<HourlyPoint>, millis: Long, fallbackPm25: Double = DEFAULT_PM25): Double {
        if (hourly.isEmpty()) return fallbackPm25
        val first = hourly.first().epochMillis
        val last = hourly.last().epochMillis + HOUR_MILLIS
        if (millis in first until last) {
            return (hourly.lastOrNull { it.epochMillis <= millis } ?: hourly.first()).pm25
        }
        val hour = localHour(millis)
        return hourly.firstOrNull { localHour(it.epochMillis) == hour }?.pm25 ?: hourly.minBy { kotlin.math.abs(it.epochMillis - millis) }.pm25
    }

    /** WHO 24 h guideline: ~15 µg/m³ × ~12 m³/day ≈ 180 µg, tightened to 120 µg for sensitive households. */
    fun dailyLimit(personas: List<HouseholdPersona>): Double =
        if (personas.any { it.ageGroup == AgeGroup.CHILD || it.ageGroup == AgeGroup.SENIOR || it.sensitivity == Sensitivity.ASTHMA }) {
            SENSITIVE_LIMIT_UG
        } else {
            HEALTHY_LIMIT_UG
        }

    operator fun invoke(
        segments: List<ExposureSegment>,
        personas: List<HouseholdPersona>,
        nowMillis: Long,
        hourly: List<HourlyPoint>,
        plumeMultiplier: Double = 1.0,
    ): BreathBudgetState {
        val limit = dailyLimit(personas)
        val open = segments.lastOrNull { it.endMillis == null }
        val closedDose = segments.filter { it.endMillis != null }.sumOf { it.doseMicrograms }
        val openDose = open?.let { doseForInterval(hourly, it.startMillis, nowMillis, it.activity, plumeMultiplier) } ?: 0.0
        val consumed = closedDose + openDose
        val activity = open?.activity ?: ActivityType.STILL_INDOOR
        val burn = dose(pm25At(hourly, nowMillis), activity, 1.0, plumeMultiplier)
        return BreathBudgetState(
            consumedMicrograms = consumed,
            dailyLimitMicrograms = limit,
            remainingPercent = ((1 - consumed / limit) * 100).coerceIn(0.0, 100.0),
            cigaretteEquivalent = consumed / MICROGRAMS_PER_CIGARETTE,
            currentActivityType = activity,
            burnRatePerHour = burn,
        )
    }

    companion object {
        const val HEALTHY_LIMIT_UG = 180.0
        const val SENSITIVE_LIMIT_UG = 120.0
        const val MICROGRAMS_PER_CIGARETTE = 22.0
        const val PLUME_MULTIPLIER = 1.35
        const val DEFAULT_PM25 = 25.0
        /** Hour of day on the user's device clock, matching how calendar events are expressed. */
        fun localHour(millis: Long): Int = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).hour

        private const val HOUR_MILLIS = 3_600_000L
        private const val STEP_MILLIS = 5 * 60_000L
    }
}
