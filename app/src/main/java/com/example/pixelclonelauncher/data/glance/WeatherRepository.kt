package com.example.pixelclonelauncher.data.glance

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Open-Meteo Weather Repository (zero API key, zero third-party network libraries).
 * Uses HttpURLConnection + org.json + native LocationManager with a 30-minute DataStore cache.
 */
class WeatherRepository(
    private val context: Context,
    private val preferencesDataStore: LauncherPreferencesDataStore
) {
    private val appContext = context.applicationContext

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Hydrates the UI bridge from DataStore's cached weather snapshot if available.
     */
    fun hydrateFromSettings(settings: LauncherSettings) {
        if (settings.weatherCachedCode >= 0 && !settings.weatherCachedTempC.isNaN()) {
            val current = GlanceLiveBridge.weatherState.value
            if (!current.hasValidData || current.lastUpdatedMillis < settings.weatherLastUpdatedMillis) {
                GlanceLiveBridge.updateWeatherState(
                    WeatherGlanceState(
                        city = settings.weatherCachedCity.ifBlank { settings.weatherManualCity },
                        tempC = settings.weatherCachedTempC,
                        highC = settings.weatherCachedHighC,
                        lowC = settings.weatherCachedLowC,
                        weatherCode = settings.weatherCachedCode,
                        isDay = settings.weatherCachedIsDay,
                        lastUpdatedMillis = settings.weatherLastUpdatedMillis,
                        isLoading = false,
                        errorMessage = null
                    )
                )
            }
        }
    }

    suspend fun refreshWeatherIfNeeded(settings: LauncherSettings, force: Boolean = false) {
        hydrateFromSettings(settings)
        if (!settings.glanceWeatherEnabled) return

        val now = System.currentTimeMillis()
        val cacheFresh = settings.weatherCachedCode >= 0 &&
            !settings.weatherCachedTempC.isNaN() &&
            now - settings.weatherLastUpdatedMillis < CACHE_DURATION_MS

        if (!force && cacheFresh) return

        GlanceLiveBridge.updateWeatherState(
            GlanceLiveBridge.weatherState.value.copy(isLoading = true, errorMessage = null)
        )

        val result = withContext(Dispatchers.IO) {
            try {
                val (lat, lon, cityLabel) = resolveCoordinates(settings)
                    ?: return@withContext Result.failure<WeatherGlanceState>(
                        IllegalStateException("Set a city or allow location")
                    )

                val forecast = fetchForecast(lat, lon, cityLabel)
                preferencesDataStore.saveWeatherCache(
                    city = forecast.city,
                    lat = lat,
                    lon = lon,
                    tempC = forecast.tempC,
                    highC = forecast.highC,
                    lowC = forecast.lowC,
                    weatherCode = forecast.weatherCode,
                    isDay = forecast.isDay,
                    updatedMillis = forecast.lastUpdatedMillis
                )
                Result.success(forecast)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        result.fold(
            onSuccess = { state ->
                GlanceLiveBridge.updateWeatherState(state)
            },
            onFailure = { error ->
                GlanceLiveBridge.updateWeatherState(
                    GlanceLiveBridge.weatherState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Unable to fetch weather"
                    )
                )
            }
        )
    }

    suspend fun saveManualCityAndFetch(cityQuery: String): Result<WeatherGlanceState> {
        val trimmed = cityQuery.trim()
        if (trimmed.isEmpty()) {
            preferencesDataStore.clearWeatherManualCity()
            return Result.failure(IllegalArgumentException("Enter a city name"))
        }

        GlanceLiveBridge.updateWeatherState(
            GlanceLiveBridge.weatherState.value.copy(isLoading = true, errorMessage = null)
        )

        val result = withContext(Dispatchers.IO) {
            try {
                val geo = geocodeCity(trimmed)
                    ?: return@withContext Result.failure<WeatherGlanceState>(
                        IllegalStateException("City not found")
                    )
                preferencesDataStore.saveWeatherManualLocation(
                    city = geo.displayName,
                    lat = geo.lat,
                    lon = geo.lon
                )
                val forecast = fetchForecast(geo.lat, geo.lon, geo.displayName)
                preferencesDataStore.saveWeatherCache(
                    city = forecast.city,
                    lat = geo.lat,
                    lon = geo.lon,
                    tempC = forecast.tempC,
                    highC = forecast.highC,
                    lowC = forecast.lowC,
                    weatherCode = forecast.weatherCode,
                    isDay = forecast.isDay,
                    updatedMillis = forecast.lastUpdatedMillis
                )
                Result.success(forecast)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        result.fold(
            onSuccess = { GlanceLiveBridge.updateWeatherState(it) },
            onFailure = { err ->
                GlanceLiveBridge.updateWeatherState(
                    GlanceLiveBridge.weatherState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to find city"
                    )
                )
            }
        )
        return result
    }

    private suspend fun resolveCoordinates(settings: LauncherSettings): Triple<Double, Double, String>? {
        // 1. Prefer manual city coordinates if explicitly configured
        if (settings.weatherManualCity.isNotBlank()) {
            if (settings.weatherHasCoords) {
                return Triple(settings.weatherLat, settings.weatherLon, settings.weatherManualCity)
            }
            val geo = geocodeCity(settings.weatherManualCity)
            if (geo != null) {
                preferencesDataStore.saveWeatherManualLocation(geo.displayName, geo.lat, geo.lon)
                return Triple(geo.lat, geo.lon, geo.displayName)
            }
        }

        // 2. Auto location when ACCESS_COARSE_LOCATION is granted
        if (hasLocationPermission()) {
            val location = getCurrentOrLastLocation()
            if (location != null) {
                val city = reverseGeocodeCity(location.latitude, location.longitude)
                    ?: settings.weatherCachedCity.ifBlank { "Current location" }
                return Triple(location.latitude, location.longitude, city)
            }
        }

        // 3. Fallback to previously cached coords
        if (settings.weatherHasCoords) {
            return Triple(
                settings.weatherLat,
                settings.weatherLon,
                settings.weatherCachedCity.ifBlank { "Local" }
            )
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCurrentOrLastLocation(): Location? {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val lastKnown = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        if (lastKnown != null && System.currentTimeMillis() - lastKnown.time < 60 * 60_000L) {
            return lastKnown
        }

        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            else -> return lastKnown
        }

        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            try {
                lm.getCurrentLocation(
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(appContext)
                ) { loc ->
                    if (cont.isActive) {
                        cont.resume(loc ?: lastKnown)
                    }
                }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(lastKnown)
            }
        }
    }

    private fun reverseGeocodeCity(lat: Double, lon: Double): String? {
        return runCatching {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull()
            addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
        }.getOrNull()
    }

    private data class GeoResult(val displayName: String, val lat: Double, val lon: Double)

    private fun geocodeCity(cityQuery: String): GeoResult? {
        val encoded = URLEncoder.encode(cityQuery, StandardCharsets.UTF_8.name())
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
        val json = httpGetJson(url)
        val results = json.optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val first = results.getJSONObject(0)
        val name = first.optString("name", cityQuery)
        val admin = first.optString("admin1", "")
        val lat = first.getDouble("latitude")
        val lon = first.getDouble("longitude")
        val label = if (admin.isNotBlank() && admin != name) "$name, $admin" else name
        return GeoResult(label, lat, lon)
    }

    private fun fetchForecast(lat: Double, lon: Double, cityLabel: String): WeatherGlanceState {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min,weather_code" +
            "&timezone=auto&forecast_days=1"
        val json = httpGetJson(url)
        val current = json.getJSONObject("current")
        val tempC = current.getDouble("temperature_2m")
        val code = current.getInt("weather_code")
        val isDay = current.optInt("is_day", 1) == 1

        val daily = json.optJSONObject("daily")
        val highC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, tempC) ?: tempC
        val lowC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, tempC) ?: tempC

        return WeatherGlanceState(
            city = cityLabel,
            tempC = tempC,
            highC = highC,
            lowC = lowC,
            weatherCode = code,
            isDay = isDay,
            lastUpdatedMillis = System.currentTimeMillis(),
            isLoading = false,
            errorMessage = null
        )
    }

    private fun httpGetJson(urlString: String): JSONObject {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = conn.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("Weather server error ($status)")
            }
            val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val CACHE_DURATION_MS = 30 * 60_000L
    }
}
