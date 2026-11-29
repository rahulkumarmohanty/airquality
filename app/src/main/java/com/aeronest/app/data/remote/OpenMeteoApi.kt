package com.aeronest.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

interface OpenMeteoApi {
    @GET("v1/air-quality")
    suspend fun getAirQuality(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = HOURLY_VARS,
        @Query("current") current: String = CURRENT_VARS,
        @Query("forecast_hours") forecastHours: Int = 24,
        @Query("timezone") timezone: String = "auto",
    ): AirQualityResponseDto

    companion object {
        const val BASE_URL = "https://air-quality-api.open-meteo.com/"
        const val HOURLY_VARS = "pm10,pm2_5,nitrogen_dioxide,sulphur_dioxide,carbon_monoxide,ozone,us_aqi,european_aqi"
        const val CURRENT_VARS = "pm10,pm2_5,nitrogen_dioxide,sulphur_dioxide,carbon_monoxide,ozone,us_aqi,european_aqi"
    }
}

@Serializable
data class AirQualityResponseDto(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @SerialName("utc_offset_seconds") val utcOffsetSeconds: Int = 0,
    val current: CurrentDto? = null,
    val hourly: HourlyDto? = null,
)

@Serializable
data class CurrentDto(
    val time: String? = null,
    val pm10: Double? = null,
    @SerialName("pm2_5") val pm25: Double? = null,
    @SerialName("nitrogen_dioxide") val no2: Double? = null,
    @SerialName("sulphur_dioxide") val so2: Double? = null,
    @SerialName("carbon_monoxide") val co: Double? = null,
    val ozone: Double? = null,
    @SerialName("us_aqi") val usAqi: Double? = null,
    @SerialName("european_aqi") val euAqi: Double? = null,
)

@Serializable
data class HourlyDto(
    val time: List<String> = emptyList(),
    val pm10: List<Double?> = emptyList(),
    @SerialName("pm2_5") val pm25: List<Double?> = emptyList(),
    @SerialName("nitrogen_dioxide") val no2: List<Double?> = emptyList(),
    @SerialName("sulphur_dioxide") val so2: List<Double?> = emptyList(),
    @SerialName("carbon_monoxide") val co: List<Double?> = emptyList(),
    val ozone: List<Double?> = emptyList(),
    @SerialName("us_aqi") val usAqi: List<Double?> = emptyList(),
    @SerialName("european_aqi") val euAqi: List<Double?> = emptyList(),
)
