package com.example.pixelclonelauncher.data.apps

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure JVM-testable cache key & filename builder for the Two-Tier Icon Engine.
 */
object IconCacheKey {
    fun buildRamKey(
        componentKey: String,
        versionCode: Long,
        lastUpdateTime: Long,
        densityDpi: Int,
        sizePx: Int,
        shapeKey: String = "default"
    ): String = "$componentKey|$versionCode|$lastUpdateTime|$densityDpi|$sizePx|$shapeKey"

    fun buildDiskFilePrefix(packageName: String): String =
        "${sha256Short(packageName)}_"

    fun buildDiskFileName(
        packageName: String,
        componentKey: String,
        versionCode: Long,
        lastUpdateTime: Long,
        densityDpi: Int,
        sizePx: Int,
        shapeKey: String = "default"
    ): String {
        val pkgPrefix = buildDiskFilePrefix(packageName)
        val entryHash = sha256Short(
            buildRamKey(componentKey, versionCode, lastUpdateTime, densityDpi, sizePx, shapeKey)
        )
        return "${pkgPrefix}${entryHash}.webp"
    }

    fun isStaleEntry(fileName: String, activeFileNames: Set<String>): Boolean =
        fileName.endsWith(".webp") && fileName !in activeFileNames

    /**
     * Pure JVM-testable RAM budget calculation based on [ActivityManager.memoryClass] and
     * [ActivityManager.isLowRamDevice].
     *
     * Allocates ~14% of heap (capped safely between 8 MB and 48 MB) so 250–400+ icons sized at
     * ~144×144 px (~80 KB each) stay resident in RAM on 4 GB–8 GB phones without risking OOM on
     * 2–3 GB devices.
     */
    fun computeRamCacheBytes(memoryClassMb: Int, isLowRamDevice: Boolean): Int {
        val safeMb = memoryClassMb.coerceAtLeast(64)
        val fraction = if (isLowRamDevice) 0.10 else 0.14
        val rawBytes = (safeMb * 1024L * 1024L * fraction).toLong()
        val minBytes = 8L * 1024L * 1024L
        val maxBytes = if (isLowRamDevice) 16L * 1024L * 1024L else 48L * 1024L * 1024L
        return rawBytes.coerceIn(minBytes, maxBytes).toInt()
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(16)
        for (i in 0 until 8) {
            hex.append(String.format("%02x", digest[i]))
        }
        return hex.toString()
    }
}

/**
 * Zero-Reload Two-Tier Icon Engine:
 * - Tier 1 (RAM): Dynamically sized [LruCache] shared across Home, Dock, Folders, App Drawer,
 *   and At a Glance's mini music-app badge. Supports Frame-1 synchronous reads (`getCached`).
 * - Tier 2 (Disk): Pre-rasterized exact-size WebP thumbnails in `cacheDir/icon_cache`, keyed by
 *   `packageName + versionCode + lastUpdateTime + density + size + shapeKey`.
 *
 * All rasterization & disk I/O run strictly on [Dispatchers.IO]. Concurrent requests for the
 * same key share a single in-flight decode.
 */
class AppIconCache(
    private val iconSizePx: Int,
    private val iconDensityDpi: Int = DisplayMetrics.DENSITY_DEFAULT,
    maxMemoryBytes: Int = DEFAULT_FALLBACK_CACHE_BYTES,
    private val diskCacheDir: File? = null,
    private val shapeKey: String = "default"
) {
    private val cache = object : LruCache<String, AppIconSet>(maxMemoryBytes) {
        override fun sizeOf(key: String, value: AppIconSet): Int {
            val primaryBytes = value.icon.width * value.icon.height * BYTES_PER_PIXEL
            val monoBytes = value.monochromeIcon?.let { it.width * it.height * BYTES_PER_PIXEL } ?: 0
            return (primaryBytes + monoBytes).coerceAtLeast(1)
        }
    }

    private val componentToRamKey = ConcurrentHashMap<String, String>()
    private val packageToComponentKeys = ConcurrentHashMap<String, MutableSet<String>>()
    private val inFlight = ConcurrentHashMap<String, Deferred<AppIconSet?>>()

    constructor(
        context: Context,
        iconSizePx: Int,
        iconDensityDpi: Int = context.resources.displayMetrics.densityDpi,
        shapeKey: String = "default"
    ) : this(
        iconSizePx = iconSizePx,
        iconDensityDpi = iconDensityDpi,
        maxMemoryBytes = resolveDeviceCacheBytes(context),
        diskCacheDir = File(context.cacheDir, DISK_CACHE_DIR_NAME).apply { mkdirs() },
        shapeKey = shapeKey
    )

    /** Non-blocking synchronous RAM lookup safe to call directly inside composition. */
    fun getCached(componentKey: String): AppIconSet? {
        val direct = cache.get(componentKey)
        if (direct != null) return direct
        val mapped = componentToRamKey[componentKey] ?: return null
        return cache.get(mapped)
    }

    /** Fast shared lookup by [packageName] (used by At a Glance mini music badge). */
    fun getCachedForPackage(packageName: String): AppIconSet? {
        if (packageName.isBlank()) return null
        val keys = packageToComponentKeys[packageName] ?: return null
        for (compKey in keys) {
            getCached(compKey)?.let { return it }
        }
        return null
    }

    /**
     * Returns the cached [AppIconSet], reading Tier-2 disk thumbnail before rasterizing
     * [activityInfo] on [Dispatchers.IO].
     */
    suspend fun getOrLoad(
        activityInfo: LauncherActivityInfo,
        appInfo: AppInfo,
        scope: CoroutineScope
    ): AppIconSet? {
        getCached(appInfo.componentKey)?.let { return it }

        val ramKey = IconCacheKey.buildRamKey(
            componentKey = appInfo.componentKey,
            versionCode = appInfo.versionCode,
            lastUpdateTime = appInfo.lastUpdateTime,
            densityDpi = iconDensityDpi,
            sizePx = iconSizePx,
            shapeKey = shapeKey
        )
        cache.get(ramKey)?.let {
            registerMapping(appInfo.packageName, appInfo.componentKey, ramKey)
            return it
        }

        val deferred = inFlight.computeIfAbsent(ramKey) {
            scope.async(Dispatchers.IO) {
                try {
                    val loaded = loadFromDiskOrDecode(activityInfo, appInfo)
                    if (loaded != null) {
                        cache.put(ramKey, loaded)
                        registerMapping(appInfo.packageName, appInfo.componentKey, ramKey)
                    }
                    loaded
                } finally {
                    inFlight.remove(ramKey)
                }
            }
        }
        return deferred.await()
    }

    /** Convenience off-thread loader used by background pre-warming. */
    suspend fun loadOffMain(
        activityInfo: LauncherActivityInfo,
        appInfo: AppInfo
    ): AppIconSet? = withContext(Dispatchers.IO) {
        getCached(appInfo.componentKey)?.let { return@withContext it }

        val ramKey = IconCacheKey.buildRamKey(
            componentKey = appInfo.componentKey,
            versionCode = appInfo.versionCode,
            lastUpdateTime = appInfo.lastUpdateTime,
            densityDpi = iconDensityDpi,
            sizePx = iconSizePx,
            shapeKey = shapeKey
        )
        cache.get(ramKey)?.let {
            registerMapping(appInfo.packageName, appInfo.componentKey, ramKey)
            return@withContext it
        }

        val loaded = loadFromDiskOrDecode(activityInfo, appInfo)
        if (loaded != null) {
            cache.put(ramKey, loaded)
            registerMapping(appInfo.packageName, appInfo.componentKey, ramKey)
        }
        loaded
    }

    /** Removes all RAM & disk cached icons belonging to [packageName]. */
    fun evictPackage(packageName: String) {
        val compKeys = packageToComponentKeys.remove(packageName).orEmpty()
        compKeys.forEach { compKey ->
            componentToRamKey.remove(compKey)?.let { ramKey ->
                cache.remove(ramKey)
                inFlight.remove(ramKey)?.cancel()
            }
            cache.remove(compKey)
        }

        val marker = "/$packageName/"
        cache.snapshot().keys.filter { it.contains(marker) }.forEach { key ->
            cache.remove(key)
            inFlight.remove(key)?.cancel()
        }

        // Clean disk thumbnails for this package asynchronously-safe.
        diskCacheDir?.let { dir ->
            val prefix = IconCacheKey.buildDiskFilePrefix(packageName)
            runCatching {
                dir.listFiles { file -> file.name.startsWith(prefix) }?.forEach { it.delete() }
            }
        }
    }

    /** Removes obsolete disk entries whose filenames no longer match any installed app. */
    fun pruneStaleDiskEntries(installedApps: List<AppInfo>) {
        val dir = diskCacheDir ?: return
        if (!dir.isDirectory) return
        val activeNames = installedApps.mapTo(HashSet(installedApps.size)) { app ->
            IconCacheKey.buildDiskFileName(
                packageName = app.packageName,
                componentKey = app.componentKey,
                versionCode = app.versionCode,
                lastUpdateTime = app.lastUpdateTime,
                densityDpi = iconDensityDpi,
                sizePx = iconSizePx,
                shapeKey = shapeKey
            )
        }
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (IconCacheKey.isStaleEntry(file.name, activeNames)) {
                    file.delete()
                }
            }
        }
    }

    /**
     * Memory-pressure aware trim:
     * - NEVER wipes icons on [ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN] or minor background transitions.
     * - Trims RAM cache under genuine pressure while keeping the disk cache intact.
     */
    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                cache.evictAll()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                cache.trimToSize(cache.maxSize() / 4)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                cache.trimToSize(cache.maxSize() / 2)
            }
        }
    }

    fun clear() {
        cache.evictAll()
        componentToRamKey.clear()
        packageToComponentKeys.clear()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
    }

    private fun registerMapping(packageName: String, componentKey: String, ramKey: String) {
        componentToRamKey[componentKey] = ramKey
        packageToComponentKeys
            .computeIfAbsent(packageName) { ConcurrentHashMap.newKeySet() }
            .add(componentKey)
    }

    private fun loadFromDiskOrDecode(
        activityInfo: LauncherActivityInfo,
        appInfo: AppInfo
    ): AppIconSet? {
        val diskFile = diskCacheDir?.let { dir ->
            File(
                dir,
                IconCacheKey.buildDiskFileName(
                    packageName = appInfo.packageName,
                    componentKey = appInfo.componentKey,
                    versionCode = appInfo.versionCode,
                    lastUpdateTime = appInfo.lastUpdateTime,
                    densityDpi = iconDensityDpi,
                    sizePx = iconSizePx,
                    shapeKey = shapeKey
                )
            )
        }

        // 1. Try fast Tier-2 disk thumbnail first
        if (diskFile != null && diskFile.isFile && diskFile.length() > 0L) {
            val diskBitmap = runCatching {
                BitmapFactory.decodeFile(diskFile.absolutePath)
            }.getOrNull()
            if (diskBitmap != null) {
                return AppIconSet(icon = diskBitmap.asImageBitmap())
            }
        }

        // 2. Fallback: rasterize exact-size icon once & persist to disk
        return try {
            val badgedDrawable = activityInfo.getBadgedIcon(iconDensityDpi) ?: return null
            val primaryBitmap = renderDrawableToBitmap(badgedDrawable, iconSizePx)

            if (diskFile != null) {
                writeBitmapToDiskAtomic(primaryBitmap, diskFile)
            }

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

    private fun writeBitmapToDiskAtomic(bitmap: Bitmap, targetFile: File) {
        runCatching {
            val parent = targetFile.parentFile ?: return
            if (!parent.exists()) parent.mkdirs()
            val tmp = File(parent, "${targetFile.name}.tmp")
            FileOutputStream(tmp).use { out ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bitmap.compress(format, 90, out)
            }
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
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
        const val DISK_CACHE_DIR_NAME = "icon_cache"
        private const val BYTES_PER_PIXEL = 4
        private const val DEFAULT_FALLBACK_CACHE_BYTES = 24 * 1024 * 1024

        private fun resolveDeviceCacheBytes(context: Context): Int {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memoryClassMb = runCatching { am?.memoryClass ?: 192 }.getOrDefault(192)
            val isLowRam = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
            return IconCacheKey.computeRamCacheBytes(memoryClassMb, isLowRam)
        }
    }
}
