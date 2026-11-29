package com.aeronest.app.domain.usecase

import com.aeronest.app.domain.model.HourlyPoint
import javax.inject.Inject

data class VentilationResult(
    /** Indices into the supplied hourly list. Null when there is no data. */
    val inversionRange: IntRange?,
    val safeRange: IntRange?,
    val peakPm25: Double,
    val safeAvgPm25: Double,
    /** How far PM2.5 in the safe window sits below the peak, in percent. */
    val dropPercent: Int,
    val safeStartMillis: Long?,
    val safeEndMillis: Long?,
    val safeLabel: String,
    val inversionLabel: String,
    val isOpenNow: Boolean,
)

/**
 * Finds the morning-inversion (PM2.5 peak) window and the best dispersion window
 * (lowest average PM2.5 over [windowHours] consecutive hours).
 */
class CalculateVentilationWindowUseCase @Inject constructor() {

    operator fun invoke(
        hourly: List<HourlyPoint>,
        windowHours: Int = 2,
        maxWindowHours: Int = 4,
        peakBand: Double = 0.8,
    ): VentilationResult {
        if (hourly.isEmpty()) {
            return VentilationResult(null, null, 0.0, 0.0, 0, null, null, "No data", "No data", false)
        }
        val w = windowHours.coerceIn(1, hourly.size)

        val peakIdx = hourly.indices.maxByOrNull { hourly[it].pm25 }!!
        val peak = hourly[peakIdx].pm25
        var s = peakIdx
        var e = peakIdx
        while (s > 0 && hourly[s - 1].pm25 >= peak * peakBand) s--
        while (e < hourly.lastIndex && hourly[e + 1].pm25 >= peak * peakBand) e++

        var bestStart = 0
        var bestAvg = Double.MAX_VALUE
        for (i in 0..hourly.size - w) {
            val avg = (i until i + w).map { hourly[it].pm25 }.average()
            if (avg < bestAvg) { bestAvg = avg; bestStart = i }
        }
        var bestEnd = bestStart + w - 1
        // Grow the window while air stays comparably clean.
        while (bestEnd < hourly.lastIndex &&
            bestEnd - bestStart + 1 < maxWindowHours &&
            hourly[bestEnd + 1].pm25 <= bestAvg * 1.15
        ) bestEnd++

        val safeAvg = (bestStart..bestEnd).map { hourly[it].pm25 }.average()
        val drop = if (peak > 0) ((peak - safeAvg) / peak * 100).toInt().coerceIn(0, 100) else 0
        val endMillis = hourly[bestEnd].epochMillis + HOUR_MS

        return VentilationResult(
            inversionRange = s..e,
            safeRange = bestStart..bestEnd,
            peakPm25 = peak,
            safeAvgPm25 = safeAvg,
            dropPercent = drop,
            safeStartMillis = hourly[bestStart].epochMillis,
            safeEndMillis = endMillis,
            safeLabel = "${formatHour(hourly[bestStart].hourOfDay)} – ${formatHour((hourly[bestEnd].hourOfDay + 1) % 24)}",
            inversionLabel = "${formatHour(hourly[s].hourOfDay)} – ${formatHour((hourly[e].hourOfDay + 1) % 24)}",
            isOpenNow = bestStart == 0,
        )
    }

    companion object {
        const val HOUR_MS = 3_600_000L

        fun formatHour(h: Int): String {
            val suffix = if (h < 12) "AM" else "PM"
            val hh = when (val x = h % 12) { 0 -> 12; else -> x }
            return "$hh $suffix"
        }
    }
}
