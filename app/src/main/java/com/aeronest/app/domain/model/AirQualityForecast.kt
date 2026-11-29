package com.aeronest.app.domain.model

import kotlinx.serialization.Serializable

enum class RiskLevel { SAFE, MODERATE, SEVERE;

    val label: String
        get() = when (this) {
            SAFE -> "Safe"
            MODERATE -> "Caution"
            SEVERE -> "Inversion Trap"
        }

    companion object {
        fun fromUsAqi(aqi: Int): RiskLevel = when {
            aqi <= 50 -> SAFE
            aqi <= 150 -> MODERATE
            else -> SEVERE
        }

        /** Severity derived from PM2.5 (µg/m³) when AQI is unavailable. */
        fun fromPm25(pm25: Double): RiskLevel = when {
            pm25 <= 12.0 -> SAFE
            pm25 <= 55.4 -> MODERATE
            else -> SEVERE
        }
    }
}

@Serializable
data class HourlyPoint(
    val epochMillis: Long,
    val hourOfDay: Int,
    val pm25: Double,
    val pm10: Double,
    val no2: Double,
    val so2: Double,
    val co: Double,
    val o3: Double,
    val usAqi: Int,
    val euAqi: Int,
) {
    val risk: RiskLevel get() = RiskLevel.fromUsAqi(usAqi)
}

@Serializable
data class AirQualityForecast(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val current: HourlyPoint,
    /** Next ~24 hours, first entry is the current hour. */
    val hourly: List<HourlyPoint>,
    val fetchedAtMillis: Long,
    val isCached: Boolean = false,
)
