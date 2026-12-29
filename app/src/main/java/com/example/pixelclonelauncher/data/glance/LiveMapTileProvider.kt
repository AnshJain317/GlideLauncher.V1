package com.example.pixelclonelauncher.data.glance

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

@Immutable
data class LiveMapTileResult(
    val bitmap: Bitmap,
    val fracX: Float, // 0f..1f inside 256x256 tile
    val fracY: Float  // 0f..1f inside 256x256 tile
)

/**
 * Lightweight Slippy Map raster tile provider (zero third-party dependencies).
 * Fetches CartoDB Voyager / Dark All tiles at zoom 15 ONLY while Maps Navigation is active,
 * caching up to 8 tiles in an in-memory LruCache.
 */
object LiveMapTileProvider {

    private const val ZOOM = 15
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 4_000
    private val tileCache = LruCache<String, Bitmap>(8)

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    suspend fun fetchLiveTileForCurrentLocation(
        context: Context,
        isDarkTheme: Boolean
    ): LiveMapTileResult? {
        if (!hasLocationPermission(context)) return null
        val location = getCurrentOrLastLocation(context) ?: return null
        return fetchTileForCoords(location.latitude, location.longitude, isDarkTheme)
    }

    suspend fun fetchTileForCoords(
        lat: Double,
        lon: Double,
        isDarkTheme: Boolean
    ): LiveMapTileResult? {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val n = 2.0.pow(ZOOM)
        val xFloat = ((lon + 180.0) / 360.0) * n
        val latRad = clampedLat * PI / 180.0
        val yFloat = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0) * n

        val tileX = floor(xFloat).toInt().coerceIn(0, n.toInt() - 1)
        val tileY = floor(yFloat).toInt().coerceIn(0, n.toInt() - 1)
        val fracX = (xFloat - tileX).toFloat().coerceIn(0f, 1f)
        val fracY = (yFloat - tileY).toFloat().coerceIn(0f, 1f)

        val style = if (isDarkTheme) "dark_all" else "voyager"
        val cacheKey = "$style/$ZOOM/$tileX/$tileY"

        val cached = synchronized(tileCache) { tileCache.get(cacheKey) }
        if (cached != null && !cached.isRecycled) {
            return LiveMapTileResult(cached, fracX, fracY)
        }

        val url = "https://basemaps.cartocdn.com/rastertiles/$style/$ZOOM/$tileX/$tileY.png"
        val downloaded = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("User-Agent", "PixelCloneLauncher/1.0")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
                    } else {
                        null
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        } ?: return null

        synchronized(tileCache) { tileCache.put(cacheKey, downloaded) }
        return LiveMapTileResult(downloaded, fracX, fracY)
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCurrentOrLastLocation(context: Context): Location? {
        val appContext = context.applicationContext
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val lastKnown = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        if (lastKnown != null && System.currentTimeMillis() - lastKnown.time < 15 * 60_000L) {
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
                    if (cont.isActive) cont.resume(loc ?: lastKnown)
                }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(lastKnown)
            }
        }
    }
}
