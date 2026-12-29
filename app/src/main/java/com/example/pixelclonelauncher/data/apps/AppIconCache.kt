package com.example.pixelclonelauncher.data.apps

import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.DisplayMetrics
import android.util.LruCache
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, memory-bounded in-memory [LruCache] for rendered app icons (standard badged icons
 * plus Android 13+ monochrome adaptive icons when available).
 *
 * All decoding runs strictly on [Dispatchers.IO]. Concurrent requests for the same component key
 * share a single in-flight decode.
 */
class AppIconCache(
    private val iconSizePx: Int,
    private val iconDensityDpi: Int = DisplayMetrics.DENSITY_DEFAULT,
    maxMemoryBytes: Int = computeDefaultCacheBytes()
) {
    private val cache = object : LruCache<String, AppIconSet>(maxMemoryBytes) {
        override fun sizeOf(key: String, value: AppIconSet): Int {
            val primaryBytes = value.icon.width * value.icon.height * BYTES_PER_PIXEL
            val monoBytes = value.monochromeIcon?.let { it.width * it.height * BYTES_PER_PIXEL } ?: 0
            return (primaryBytes + monoBytes).coerceAtLeast(1)
        }
    }

    private val inFlight = ConcurrentHashMap<String, Deferred<AppIconSet?>>()

    /** Non-blocking memory cache lookup safe to call from composition. */
    fun getCached(componentKey: String): AppIconSet? = cache.get(componentKey)

    /**
     * Returns the cached [AppIconSet] or decodes it on [Dispatchers.IO] if absent.
     */
    suspend fun getOrLoad(
        activityInfo: LauncherActivityInfo,
        componentKey: String,
        scope: CoroutineScope
    ): AppIconSet? {
        cache.get(componentKey)?.let { return it }

        var created: Deferred<AppIconSet?>? = null
        val deferred = inFlight.computeIfAbsent(componentKey) {
            scope.async(Dispatchers.IO) {
                try {
                    val decoded = decodeIcons(activityInfo)
                    if (decoded != null) {
                        cache.put(componentKey, decoded)
                    }
                    decoded
                } finally {
                    val self = created
                    if (self != null) {
                        inFlight.remove(componentKey, self)
                    }
                }
            }.also { created = it }
        }
        return deferred.await()
    }

    /** Convenience off-thread loader when no shared scope is supplied. */
    suspend fun loadOffMain(
        activityInfo: LauncherActivityInfo,
        componentKey: String
    ): AppIconSet? = withContext(Dispatchers.IO) {
        cache.get(componentKey)?.let { return@withContext it }
        val decoded = decodeIcons(activityInfo)
        if (decoded != null) {
            cache.put(componentKey, decoded)
        }
        decoded
    }

    /** Removes all cached icons belonging to [packageName]. */
    fun evictPackage(packageName: String) {
        val marker = "/$packageName/"
        val keysToRemove = cache.snapshot().keys.filter { it.contains(marker) }
        keysToRemove.forEach { key ->
            cache.remove(key)
            inFlight.remove(key)?.cancel()
        }
    }

    fun clear() {
        cache.evictAll()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
    }

    private fun decodeIcons(activityInfo: LauncherActivityInfo): AppIconSet? {
        return try {
            val badgedDrawable = activityInfo.getBadgedIcon(iconDensityDpi) ?: return null
            val primaryBitmap = renderDrawableToBitmap(badgedDrawable, iconSizePx)

            val monochromeBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val rawDrawable = runCatching { activityInfo.getIcon(iconDensityDpi) }.getOrNull()
                if (rawDrawable is AdaptiveIconDrawable) {
                    rawDrawable.monochrome?.let { mono ->
                        renderDrawableToBitmap(mono, iconSizePx)
                    }
                } else {
                    null
                }
            } else {
                null
            }

            AppIconSet(
                icon = primaryBitmap.asImageBitmap(),
                monochromeIcon = monochromeBitmap?.asImageBitmap()
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun renderDrawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val safeSize = sizePx.coerceAtLeast(1)
        val bitmap = createBitmap(safeSize, safeSize)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, safeSize, safeSize)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        private const val BYTES_PER_PIXEL = 4
        private const val MIN_CACHE_BYTES = 8 * 1024 * 1024
        private const val MAX_CACHE_BYTES = 32 * 1024 * 1024

        private fun computeDefaultCacheBytes(): Int {
            val maxMemory = Runtime.getRuntime().maxMemory().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            return (maxMemory / 8).coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES)
        }
    }
}
