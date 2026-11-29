package com.aeronest.app.data.remote

import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.HourlyPoint
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt

object AirQualityMapper {

    /** Maps the API response; returns null when the payload has no usable hourly data. */
    fun toForecast(dto: AirQualityResponseDto, locationName: String, nowMillis: Long): AirQualityForecast? {
        val h = dto.hourly ?: return null
        val offset = ZoneOffset.ofTotalSeconds(dto.utcOffsetSeconds)
        val points = h.time.indices.mapNotNull { i ->
            val pm25 = h.pm25.getOrNull(i) ?: return@mapNotNull null
            val ldt = runCatching { LocalDateTime.parse(h.time[i]) }.getOrNull() ?: return@mapNotNull null
            val pm10 = h.pm10.getOrNull(i) ?: pm25 * 1.6
            HourlyPoint(
                epochMillis = ldt.toEpochSecond(offset) * 1000,
                hourOfDay = ldt.hour,
                pm25 = pm25, pm10 = pm10,
                no2 = h.no2.getOrNull(i) ?: 0.0,
                so2 = h.so2.getOrNull(i) ?: 0.0,
                co = h.co.getOrNull(i) ?: 0.0,
                o3 = h.ozone.getOrNull(i) ?: 0.0,
                usAqi = (h.usAqi.getOrNull(i) ?: pm25ToUsAqi(pm25).toDouble()).roundToInt(),
                euAqi = (h.euAqi.getOrNull(i) ?: 0.0).roundToInt(),
            )
        }
        if (points.isEmpty()) return null
        val upcoming = points.filter { it.epochMillis + 3_600_000L > nowMillis }.ifEmpty { points }.take(24)
        val c = dto.current
        val now = if (c?.pm25 != null) {
            upcoming.first().copy(
                pm25 = c.pm25, pm10 = c.pm10 ?: upcoming.first().pm10,
                no2 = c.no2 ?: upcoming.first().no2, so2 = c.so2 ?: upcoming.first().so2,
                co = c.co ?: upcoming.first().co, o3 = c.ozone ?: upcoming.first().o3,
                usAqi = c.usAqi?.roundToInt() ?: pm25ToUsAqi(c.pm25),
                euAqi = c.euAqi?.roundToInt() ?: upcoming.first().euAqi,
            )
        } else upcoming.first()
        return AirQualityForecast(locationName, dto.latitude, dto.longitude, now, upcoming, nowMillis)
    }

    /** US EPA PM2.5 breakpoints (2024). */
    fun pm25ToUsAqi(pm: Double): Int {
        val bp = listOf(
            doubleArrayOf(0.0, 9.0, 0.0, 50.0), doubleArrayOf(9.1, 35.4, 51.0, 100.0),
            doubleArrayOf(35.5, 55.4, 101.0, 150.0), doubleArrayOf(55.5, 125.4, 151.0, 200.0),
            doubleArrayOf(125.5, 225.4, 201.0, 300.0), doubleArrayOf(225.5, 500.0, 301.0, 500.0),
        )
        val x = pm.coerceIn(0.0, 500.0)
        val b = bp.firstOrNull { x <= it[1] } ?: bp.last()
        return (((b[3] - b[2]) / (b[1] - b[0])) * (x - b[0]) + b[2]).roundToInt()
    }

    /**
     * Deterministic winter-smog diurnal curve (morning inversion peak, afternoon dispersion).
     * Used as the last-resort fallback when offline with no cached data.
     */
    fun demoForecast(locationName: String, lat: Double, lon: Double, nowMillis: Long): AirQualityForecast {
        val zone = java.time.ZoneId.systemDefault()
        val start = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).withMinute(0).withSecond(0).withNano(0)
        val pts = (0 until 24).map { i ->
            val t = start.plusHours(i.toLong())
            val hr = t.hour
            val morning = 150.0 * exp(-((hr - 8.5) * (hr - 8.5)) / 8.0)
            val evening = 70.0 * exp(-((hr - 20.0) * (hr - 20.0)) / 10.0)
            val pm25 = 28.0 + morning + evening - 12.0 * cos((hr - 14) * PI / 12).coerceAtLeast(0.0)
            HourlyPoint(
                epochMillis = t.toInstant().toEpochMilli(), hourOfDay = hr, pm25 = pm25, pm10 = pm25 * 1.7,
                no2 = 30 + pm25 * 0.2, so2 = 8.0, co = 400 + pm25 * 4, o3 = 25.0,
                usAqi = pm25ToUsAqi(pm25), euAqi = (pm25 * 1.2).roundToInt(),
            )
        }
        return AirQualityForecast(locationName, lat, lon, pts.first(), pts, nowMillis, isCached = true)
    }
}
