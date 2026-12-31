package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WeatherSnapshot(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPercent: Int,
    val windKmh: Double,
    val precipitationMm: Double,
    val conditionLabel: String,
    val weatherCode: Int,
    val todayRainChancePercent: Int,
    val todayRainMm: Double,
    val todayEt0Mm: Double,
    val forecast: List<DailyForecast>
)

data class DailyForecast(
    val date: String,
    val weatherCode: Int,
    val conditionLabel: String,
    val maxTempC: Double,
    val minTempC: Double,
    val rainMm: Double,
    val rainChancePercent: Int,
    val et0Mm: Double
)

data class LocationResult(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

class WeatherRepository {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val forecastApi: OpenMeteoForecastApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoForecastApi::class.java)

    private val geocodingApi: OpenMeteoGeocodingApi = Retrofit.Builder()
        .baseUrl("https://geocoding-api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoGeocodingApi::class.java)

    suspend fun searchLocations(query: String): Result<List<LocationResult>> =
        withContext(Dispatchers.IO) {
            try {
                val trimmed = query.trim()
                if (trimmed.length < 2) return@withContext Result.success(emptyList())
                val response = geocodingApi.searchLocation(trimmed)
                val mapped = response.results.orEmpty().map { item ->
                    val region = listOfNotNull(item.admin1, item.country)
                        .filter { it.isNotBlank() }
                        .joinToString(", ")
                    LocationResult(
                        displayName = if (region.isNotEmpty()) "${item.name}, $region" else item.name,
                        latitude = item.latitude,
                        longitude = item.longitude
                    )
                }
                Result.success(mapped)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchWeather(
        latitude: Double,
        longitude: Double,
        locationName: String
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val response = forecastApi.getForecast(latitude = latitude, longitude = longitude)
            val current = response.current ?: error("Weather data unavailable for this location.")
            val daily = response.daily
            val times = daily?.time.orEmpty()
            val forecasts = times.indices.map { i ->
                val code = daily?.weatherCode?.getOrNull(i) ?: 0
                DailyForecast(
                    date = times[i],
                    weatherCode = code,
                    conditionLabel = weatherCodeToLabel(code),
                    maxTempC = daily?.temperatureMax?.getOrNull(i) ?: 0.0,
                    minTempC = daily?.temperatureMin?.getOrNull(i) ?: 0.0,
                    rainMm = daily?.precipitationSum?.getOrNull(i) ?: 0.0,
                    rainChancePercent = daily?.precipitationProbMax?.getOrNull(i) ?: 0,
                    et0Mm = daily?.et0Evapotranspiration?.getOrNull(i) ?: 0.0
                )
            }
            val today = forecasts.firstOrNull()
            Result.success(
                WeatherSnapshot(
                    locationName = locationName,
                    latitude = latitude,
                    longitude = longitude,
                    temperatureC = current.temperature2m,
                    feelsLikeC = current.apparentTemperature,
                    humidityPercent = current.relativeHumidity2m,
                    windKmh = current.windSpeed10m,
                    precipitationMm = current.precipitation,
                    conditionLabel = weatherCodeToLabel(current.weatherCode),
                    weatherCode = current.weatherCode,
                    todayRainChancePercent = today?.rainChancePercent ?: 0,
                    todayRainMm = today?.rainMm ?: 0.0,
                    todayEt0Mm = today?.et0Mm ?: 0.0,
                    forecast = forecasts
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentDeviceLocation(context: Context): Result<LocationResult> =
        withContext(Dispatchers.IO) {
            try {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val tokenSource = CancellationTokenSource()
                val location = client.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    tokenSource.token
                ).await() ?: client.lastLocation.await()
                    ?: return@withContext Result.failure(
                        IllegalStateException("Could not read GPS location. Try searching your city.")
                    )

                val name = resolveCityName(context, location.latitude, location.longitude)
                Result.success(LocationResult(name, location.latitude, location.longitude))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    @Suppress("DEPRECATION")
    private fun resolveCityName(context: Context, lat: Double, lon: Double): String {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                null
            } else {
                geocoder.getFromLocation(lat, lon, 1)
            }
            val addr = addresses?.firstOrNull()
            val label = listOfNotNull(addr?.locality, addr?.adminArea).joinToString(", ")
            if (label.isNotBlank()) label else "%.2f, %.2f".format(lat, lon)
        } catch (_: Exception) {
            "%.2f, %.2f".format(lat, lon)
        }
    }

    companion object {
        fun weatherCodeToLabel(code: Int): String = when (code) {
            0 -> "Clear sky"
            1, 2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Light drizzle"
            56, 57 -> "Freezing drizzle"
            61, 63 -> "Rain"
            65 -> "Heavy rain"
            66, 67 -> "Freezing rain"
            71, 73, 75 -> "Snowfall"
            77 -> "Snow grains"
            80, 81 -> "Rain showers"
            82 -> "Heavy showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm & hail"
            else -> "Variable skies"
        }
    }
}
