package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.domain.model.CalendarAdvice
import com.aeronest.app.domain.model.CalendarEventInfo
import com.aeronest.app.domain.model.CalendarShieldItem
import com.aeronest.app.domain.model.HourlyPoint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

/** Pure logic behind Calendar Shield: event filtering, dose projection and the offline advice fallback. */
class CalendarShieldPlanner @Inject constructor(private val doseUseCase: CalculateInhaledDoseUseCase) {

    fun isLikelyOutdoor(title: String, location: String?): Boolean =
        !location.isNullOrBlank() || OUTDOOR_KEYWORDS.any { title.contains(it, ignoreCase = true) }

    fun inferActivity(title: String): ActivityType {
        val t = title.lowercase()
        return when {
            listOf("run", "jog", "cricket", "football", "gym").any { t.contains(it) } -> ActivityType.RUNNING
            listOf("bike", "cycle", "cycling").any { t.contains(it) } -> ActivityType.ON_BICYCLE
            listOf("commute", "drive", "school", "drop-off", "drop off").any { t.contains(it) } -> ActivityType.IN_VEHICLE
            else -> ActivityType.WALKING
        }
    }

    fun project(
        events: List<CalendarEventInfo>,
        hourly: List<HourlyPoint>,
        dailyLimit: Double,
        plumeMultiplier: Double = 1.0,
    ): List<CalendarShieldItem> = events.sortedBy { it.startMillis }.map { e ->
        val activity = inferActivity(e.title)
        val dose = doseUseCase.doseForInterval(hourly, e.startMillis, e.endMillis, activity, plumeMultiplier)
        val impact = dose / dailyLimit * 100
        CalendarShieldItem(e, activity, dose, impact, impact > FLAG_THRESHOLD_PERCENT, null)
    }

    /** Micrograms avoided by starting the same event at [hour] on its own day instead. */
    fun savedIfMovedTo(item: CalendarShieldItem, hour: Int, hourly: List<HourlyPoint>, plumeMultiplier: Double = 1.0): Double {
        val (start, end) = movedWindow(item.event, hour)
        val moved = doseUseCase.doseForInterval(hourly, start, end, item.activity, plumeMultiplier)
        return item.projectedDoseMicrograms - moved
    }

    fun movedWindow(event: CalendarEventInfo, hour: Int): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalDate().atStartOfDay(zone)
            .plusHours(hour.toLong()).toInstant().toEpochMilli()
        return start to start + (event.endMillis - event.startMillis)
    }

    /** Lowest-PM2.5 one-hour slot between 12 PM and 6 PM; 4 PM if the forecast has no afternoon data. */
    fun bestAfternoonHour(hourly: List<HourlyPoint>): Int =
        hourly.filter { CalculateInhaledDoseUseCase.localHour(it.epochMillis) in AFTERNOON_START until AFTERNOON_END }
            .minWithOrNull(compareBy<HourlyPoint> { it.pm25 }.thenBy { it.epochMillis })
            ?.let { CalculateInhaledDoseUseCase.localHour(it.epochMillis) } ?: DEFAULT_HOUR

    fun fallbackAdvice(item: CalendarShieldItem, hourly: List<HourlyPoint>, plumeMultiplier: Double = 1.0): CalendarAdvice {
        val hour = bestAfternoonHour(hourly)
        val saved = savedIfMovedTo(item, hour, hourly, plumeMultiplier).coerceAtLeast(0.0)
        val newTime = formatHour(hour)
        val oldTime = formatMillis(item.event.startMillis)
        val pmNow = doseUseCase.pm25At(hourly, item.event.startMillis).roundToInt()
        val pmNew = hourly.firstOrNull { CalculateInhaledDoseUseCase.localHour(it.epochMillis) == hour }?.pm25?.roundToInt() ?: pmNow
        val rationale = if (saved > 0.5) {
            "Air is dirtier at $oldTime (PM2.5 ≈ $pmNow µg/m³). Around $newTime it drops to ≈ $pmNew, " +
                "so you inhale about ${saved.roundToInt()} µg less."
        } else {
            "Air at $oldTime is already close to the afternoon best, so keeping it is fine."
        }
        val message = "Hi! Air quality is poor around $oldTime (PM2.5 ≈ $pmNow). " +
            "Can we move \"${item.event.title}\" to $newTime when it's cleaner (≈ $pmNew)? Easier on the lungs 🌿"
        return CalendarAdvice(item.event.id, hour, saved, rationale, message, isAiGenerated = false)
    }

    companion object {
        const val FLAG_THRESHOLD_PERCENT = 25.0
        private const val AFTERNOON_START = 12
        private const val AFTERNOON_END = 18
        private const val DEFAULT_HOUR = 16
        private val OUTDOOR_KEYWORDS = listOf(
            "run", "jog", "walk", "gym", "commute", "drive", "school", "drop-off", "drop off",
            "cricket", "football", "park", "bike", "market",
        )
        private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

        fun formatHour(hour: Int): String = formatMillis(
            java.time.LocalDate.now().atStartOfDay(ZoneId.systemDefault()).plusHours(hour.toLong()).toInstant().toEpochMilli(),
        )

        fun formatMillis(millis: Long): String = timeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    }
}
