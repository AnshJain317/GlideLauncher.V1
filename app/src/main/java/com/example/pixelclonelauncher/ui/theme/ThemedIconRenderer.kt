package com.example.pixelclonelauncher.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle
import com.example.pixelclonelauncher.data.notifications.PackageNotificationBadge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Immutable configuration snapshot for Android 13–17 Material You themed icon rendering.
 */
@Immutable
data class ThemedIconConfig(
    val enabled: Boolean = false,
    val applyInAppDrawer: Boolean = false,
    val fallbackEnabled: Boolean = true,
    val isDarkTheme: Boolean = false,
    val bgArgb: Int = 0,
    val fgArgb: Int = 0
) {
    fun cacheKeyFor(app: AppInfo, sizePx: Int): String =
        "$CACHE_VERSION|${app.componentKey}|$isDarkTheme|$bgArgb|$fgArgb|$fallbackEnabled|$sizePx"

    fun enabledForDrawer(): Boolean = enabled && applyInAppDrawer

    companion object {
        const val CACHE_VERSION = "v5"
    }
}

/**
 * Lightweight composition locals so badges & themed icons propagate cleanly across
 * Home, Dock, Folders, and App Drawer without bloating every call site signature.
 */
@Immutable
data class NotificationBadgeUiConfig(
    val badgesByPackage: Map<String, PackageNotificationBadge> = emptyMap(),
    val style: NotificationBadgeStyle = NotificationBadgeStyle.DOT,
    val showInAppDrawer: Boolean = true
) {
    fun countForPackage(packageName: String?, isAppDrawer: Boolean = false): Int {
        if (style == NotificationBadgeStyle.OFF) return 0
        if (isAppDrawer && !showInAppDrawer) return 0
        if (packageName.isNullOrBlank()) return 0
        return badgesByPackage[packageName]?.count ?: 0
    }

    fun countForFolder(packageNames: Iterable<String>): Int {
        if (style == NotificationBadgeStyle.OFF || badgesByPackage.isEmpty()) return 0
        val seen = HashSet<String>()
        var total = 0
        for (pkg in packageNames) {
            if (seen.add(pkg)) {
                total += badgesByPackage[pkg]?.count ?: 0
            }
        }
        return total
    }
}

val LocalNotificationBadgeConfig = compositionLocalOf { NotificationBadgeUiConfig() }
val LocalThemedIconConfig = compositionLocalOf { ThemedIconConfig() }
val LocalRawIconLoader = compositionLocalOf<(AppInfo) -> Drawable?> { { null } }

/**
 * Resolves stock Android 17 Pixel Themed Icon airy pastel palette via HSL so wallpaper chroma
 * never produces loud cornflower blue icons.
 *
 * - Light Mode: Airy icy periwinkle-white circle (`S <= 0.36f`, `L = 0.90f`) with crisp deep
 *   slate-navy foreground (`S <= 0.32f`, `L = 0.22f`).
 * - Dark Mode: Deep calm slate circle (`S <= 0.25f`, `L = 0.18f`) with bright crisp pastel
 *   foreground (`S <= 0.35f`, `L = 0.87f`).
 */
fun resolveThemedIconPalette(colorScheme: ColorScheme, isDarkTheme: Boolean): Pair<Int, Int> {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(colorScheme.primaryContainer.toArgb(), hsl)
    val hue = hsl[0]
    val baseSat = hsl[1]

    return if (isDarkTheme) {
        val bg = ColorUtils.HSLToColor(floatArrayOf(hue, minOf(baseSat, 0.25f), 0.18f))
        val fg = ColorUtils.HSLToColor(floatArrayOf(hue, minOf(baseSat, 0.35f), 0.87f))
        bg to fg
    } else {
        val bg = ColorUtils.HSLToColor(floatArrayOf(hue, minOf(baseSat, 0.36f), 0.90f))
        val fg = ColorUtils.HSLToColor(floatArrayOf(hue, minOf(baseSat, 0.32f), 0.22f))
        bg to fg
    }
}

/**
 * High-performance in-memory [LruCache] renderer for Android 13–17 Material You Themed Icons.
 *
 * - Uses native `AdaptiveIconDrawable.monochrome` on API 33+ with adaptive inset scaling
 *   (`~1.14f`) and `SRC_IN` foreground tinting.
 * - Provides a cohesive luminance/silhouette monochrome fallback for apps without a native
 *   monochrome layer so third-party apps blend smoothly alongside Google apps.
 * - Runs strictly off the main thread on [Dispatchers.Default] with zero main-thread frame drops.
 */
object ThemedIconRenderer {

    private const val BYTES_PER_PIXEL = 4
    private const val MIN_CACHE_BYTES = 4 * 1024 * 1024
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(computeCacheBytes()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * BYTES_PER_PIXEL).coerceAtLeast(1)
    }

    private val renderScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inFlight = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()

    private fun computeCacheBytes(): Int {
        val maxMem = Runtime.getRuntime().maxMemory().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return (maxMem / 24).coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES)
    }

    /** Fast non-blocking lookup safe to invoke directly during composition. */
    fun getCached(key: String): ImageBitmap? = cache.get(key)

    /** Removes all themed cached icons belonging to [packageName]. */
    fun evictPackage(packageName: String) {
        val marker = "/$packageName/"
        val keys = cache.snapshot().keys.filter { it.contains(marker) }
        keys.forEach { cache.remove(it) }
    }

    fun clear() {
        cache.evictAll()
    }

    /**
     * Returns a cached themed icon or generates it asynchronously on [Dispatchers.Default].
     * Returns `null` when the app lacks a native monochrome layer and `config.fallbackEnabled == false`
     * (signaling callers to fall back to the full-color icon).
     */
    suspend fun getOrRender(
        app: AppInfo,
        config: ThemedIconConfig,
        sizePx: Int,
        loadRawDrawable: (AppInfo) -> Drawable?
    ): ImageBitmap? {
        if (!config.enabled) return null
        val safeSize = sizePx.coerceIn(64, 192)
        val key = config.cacheKeyFor(app, safeSize)
        cache.get(key)?.let { return it }

        val existing = inFlight[key]
        val deferred = if (existing != null && !existing.isCompleted) {
            existing
        } else {
            val created = renderScope.async(start = CoroutineStart.LAZY) {
                val rendered = renderInternal(
                    app = app,
                    bgArgb = config.bgArgb,
                    fgArgb = config.fgArgb,
                    fallbackEnabled = config.fallbackEnabled,
                    sizePx = safeSize,
                    loadRawDrawable = loadRawDrawable
                )
                if (rendered != null) {
                    cache.put(key, rendered)
                }
                rendered
            }
            val winner = inFlight.putIfAbsent(key, created)
            if (winner != null) {
                created.cancel()
                winner
            } else {
                created.invokeOnCompletion { inFlight.remove(key, created) }
                created.start()
                created
            }
        }
        return deferred.await()
    }

    /**
     * Direct off-thread render helper (e.g. for settings preview row or prewarming).
     */
    suspend fun renderPreview(
        app: AppInfo,
        config: ThemedIconConfig,
        sizePx: Int,
        loadRawDrawable: (AppInfo) -> Drawable?
    ): ImageBitmap? = withContext(Dispatchers.Default) {
        if (!config.enabled) return@withContext null
        val safeSize = sizePx.coerceIn(64, 192)
        val key = config.cacheKeyFor(app, safeSize)
        cache.get(key)?.let { return@withContext it }
        val rendered = renderInternal(
            app = app,
            bgArgb = config.bgArgb,
            fgArgb = config.fgArgb,
            fallbackEnabled = config.fallbackEnabled,
            sizePx = safeSize,
            loadRawDrawable = loadRawDrawable
        )
        if (rendered != null) {
            cache.put(key, rendered)
        }
        rendered
    }

    private fun renderInternal(
        app: AppInfo,
        bgArgb: Int,
        fgArgb: Int,
        fallbackEnabled: Boolean,
        sizePx: Int,
        loadRawDrawable: (AppInfo) -> Drawable?
    ): ImageBitmap? {
        return try {
            val rawDrawable = loadRawDrawable(app) ?: return null
            val adaptiveDrawable = unwrapAdaptiveIconDrawable(rawDrawable)
            val nativeMono = if (adaptiveDrawable != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                adaptiveDrawable.monochrome
            } else {
                null
            }
            val isFilesApp = isFilesPackage(app.packageName)

            if (nativeMono != null) {
                val rendered = renderNativeMonochrome(nativeMono, bgArgb, fgArgb, sizePx)
                if (isFilesApp && computeGlyphCoverageFraction(rendered, bgArgb) < 0.06f) {
                    rendered.recycle()
                    return renderFilesVectorFallback(bgArgb, fgArgb, sizePx).asImageBitmap()
                }
                rendered.asImageBitmap()
            } else if (fallbackEnabled) {
                if (isFilesApp) {
                    return renderFilesVectorFallback(bgArgb, fgArgb, sizePx).asImageBitmap()
                }
                // Last-resort crisp vector fallback ONLY when the APK truly omits <monochrome>.
                val vectorOverride = renderStockSystemVectorFallback(app.packageName, bgArgb, fgArgb, sizePx)
                if (vectorOverride != null) {
                    vectorOverride.asImageBitmap()
                } else {
                    val fallback = renderFallbackMonochrome(adaptiveDrawable ?: rawDrawable, bgArgb, fgArgb, sizePx)
                    if (computeGlyphCoverageFraction(fallback, bgArgb) < 0.03f) {
                        fallback.recycle()
                        null
                    } else {
                        fallback.asImageBitmap()
                    }
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun isFilesPackage(packageName: String): Boolean =
        packageName == "com.android.documentsui" ||
            packageName == "com.google.android.documentsui" ||
            packageName == "com.google.android.apps.nbu.files"

    /**
     * Measures fraction of pixels inside the inner 72% circle that visibly differ from [bgArgb]
     * (used to catch nearly-blank Files monochrome renders or empty fallback outputs).
     */
    private fun computeGlyphCoverageFraction(bitmap: Bitmap, bgArgb: Int): Float {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return 0f

        val bgR = Color.red(bgArgb)
        val bgG = Color.green(bgArgb)
        val bgB = Color.blue(bgArgb)
        val cx = width / 2f
        val cy = height / 2f
        val maxR2 = (minOf(width, height) * 0.36f).let { it * it }
        val step = if (width >= 96) 2 else 1

        var total = 0
        var visible = 0
        var y = 0
        while (y < height) {
            val dy = y - cy
            var x = 0
            while (x < width) {
                val dx = x - cx
                if (dx * dx + dy * dy <= maxR2) {
                    total++
                    val p = bitmap.getPixel(x, y)
                    val diff = abs(Color.red(p) - bgR) +
                        abs(Color.green(p) - bgG) +
                        abs(Color.blue(p) - bgB)
                    if (diff > 36) {
                        visible++
                    }
                }
                x += step
            }
            y += step
        }
        return if (total == 0) 0f else visible.toFloat() / total.toFloat()
    }

    private fun renderFilesVectorFallback(bgArgb: Int, fgArgb: Int, sizePx: Int): Bitmap {
        val output = createBitmap(sizePx, sizePx)
        val canvas = Canvas(output)
        val center = sizePx / 2f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgArgb }
        canvas.drawCircle(center, center, center, bgPaint)

        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgArgb }
        val s = sizePx / 108f
        canvas.save()
        canvas.scale(s, s)
        // Bold, crisp solid Material 3 rounded folder silhouette with subtle top-left tab notch
        val folderPath = Path().apply {
            moveTo(30f, 32f)
            lineTo(45f, 32f)
            lineTo(52f, 39f)
            lineTo(78f, 39f)
            quadTo(84f, 39f, 84f, 45f)
            lineTo(84f, 70f)
            quadTo(84f, 76f, 78f, 76f)
            lineTo(30f, 76f)
            quadTo(24f, 76f, 24f, 70f)
            lineTo(24f, 38f)
            quadTo(24f, 32f, 30f, 32f)
            close()
        }
        canvas.drawPath(folderPath, fgPaint)
        canvas.restore()
        return maskToCircle(output)
    }

    private fun unwrapAdaptiveIconDrawable(drawable: Drawable?, depth: Int = 0): AdaptiveIconDrawable? {
        if (drawable == null || depth > 5) return null
        if (drawable is AdaptiveIconDrawable) return drawable
        if (drawable is InsetDrawable) {
            return unwrapAdaptiveIconDrawable(drawable.drawable, depth + 1)
        }
        if (drawable is DrawableWrapper) {
            return unwrapAdaptiveIconDrawable(drawable.drawable, depth + 1)
        }
        if (drawable is LayerDrawable) {
            var fallback: AdaptiveIconDrawable? = null
            for (i in 0 until drawable.numberOfLayers) {
                val found = unwrapAdaptiveIconDrawable(drawable.getDrawable(i), depth + 1)
                if (found != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && found.monochrome != null) {
                        return found
                    }
                    if (fallback == null) fallback = found
                }
            }
            return fallback
        }
        return null
    }

    /**
     * Last-resort flat Material 3 vector glyphs for stock system Camera APK ONLY when
     * `AdaptiveIconDrawable.monochrome == null` (never overrides real native monochrome icons).
     */
    private fun renderStockSystemVectorFallback(
        packageName: String,
        bgArgb: Int,
        fgArgb: Int,
        sizePx: Int
    ): Bitmap? {
        val isCamera = packageName == "com.android.camera2" ||
            packageName == "com.google.android.GoogleCamera"
        if (!isCamera) return null

        val output = createBitmap(sizePx, sizePx)
        val canvas = Canvas(output)
        val center = sizePx / 2f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgArgb }
        canvas.drawCircle(center, center, center, bgPaint)

        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fgArgb }
        val s = sizePx / 108f
        canvas.save()
        canvas.scale(s, s)

        // Classic rectangular Material 3 camera body with circular lens cutout punched cleanly to bgArgb
        val cameraPath = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            // Top viewfinder bump
            moveTo(42f, 34f)
            lineTo(46f, 29f)
            lineTo(62f, 29f)
            lineTo(66f, 34f)
            // Main rounded body
            addRoundRect(27f, 34f, 81f, 75f, 9f, 9f, Path.Direction.CW)
            // Circular lens cutout
            addCircle(54f, 55f, 12.5f, Path.Direction.CW)
        }
        canvas.drawPath(cameraPath, fgPaint)
        // Crisp inner lens dot
        canvas.drawCircle(54f, 55f, 7f, fgPaint)

        canvas.restore()
        return maskToCircle(output)
    }

    /**
     * Renders an Android 13+ native monochrome adaptive layer centered over a tonal circle.
     * Adaptive icon layers use a 108dp canvas with 18dp bleed around the 72dp safe viewport
     * (`108 / 72 = 1.5f`). Scaling to `1.42f` matches stock Pixel Launcher bold glyph fill
     * without clipping any glyph edges.
     */
    private fun renderNativeMonochrome(
        monoDrawable: Drawable,
        bgArgb: Int,
        fgArgb: Int,
        sizePx: Int
    ): Bitmap {
        val output = createBitmap(sizePx, sizePx)
        val canvas = Canvas(output)
        val center = sizePx / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgArgb }
        canvas.drawCircle(center, center, center, bgPaint)

        // Render monochrome layer into an offscreen buffer with SRC_IN tint so the glyph is razor crisp.
        val glyphBitmap = createBitmap(sizePx, sizePx)
        val glyphCanvas = Canvas(glyphBitmap)
        val insetScale = 1.42f
        val mutated = monoDrawable.mutate()
        glyphCanvas.save()
        glyphCanvas.scale(insetScale, insetScale, center, center)
        mutated.setBounds(0, 0, sizePx, sizePx)
        mutated.draw(glyphCanvas)
        glyphCanvas.restore()

        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(fgArgb, PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(glyphBitmap, 0f, 0f, tintPaint)
        glyphBitmap.recycle()

        return maskToCircle(output)
    }

    /**
     * Cohesive monochrome fallback for apps without a native Android 13+ monochrome layer:
     * 1. Detects bright opaque backing cards (e.g., `TMobile`, white-card third-party apps) inside
     *    the inner 60%–80% circle and extracts the **inner emblem** using luminance + chroma
     *    distance from the backing card so `bgArgb` shows through instead of a solid blob.
     * 2. Detects clean transparent-background logos/glyphs and renders crisp alpha-weighted
     *    `fgArgb` silhouettes with subtle contrast normalization.
     * 3. Handles colored/dark full-bleed icons by estimating the outer-ring backing color and
     *    extracting the contrasting foreground emblem cleanly.
     */
    private fun renderFallbackMonochrome(
        drawable: Drawable,
        bgArgb: Int,
        fgArgb: Int,
        sizePx: Int
    ): Bitmap {
        val sampleSize = 96
        val sampleBitmap = createBitmap(sampleSize, sampleSize)
        val sampleCenter = sampleSize / 2f

        val isAdaptive = drawable is AdaptiveIconDrawable
        val hasForegroundOnly = isAdaptive && drawable.foreground != null

        // First sample foreground layer alone (at adaptive 1.40f scale) if available so we can
        // detect transparent silhouettes vs bright opaque backing cards accurately.
        val fgBitmap = if (hasForegroundOnly) {
            createBitmap(sampleSize, sampleSize).also { bmp ->
                val c = Canvas(bmp)
                val fgDrawable = drawable.foreground.mutate()
                c.save()
                c.scale(1.40f, 1.40f, sampleCenter, sampleCenter)
                fgDrawable.setBounds(0, 0, sampleSize, sampleSize)
                fgDrawable.draw(c)
                c.restore()
            }
        } else {
            null
        }

        val fullBitmap = sampleBitmap.also { bmp ->
            val c = Canvas(bmp)
            val mutated = drawable.mutate()
            if (isAdaptive) {
                c.save()
                c.scale(1.40f, 1.40f, sampleCenter, sampleCenter)
                mutated.setBounds(0, 0, sampleSize, sampleSize)
                mutated.draw(c)
                c.restore()
            } else {
                val inset = (sampleSize * 0.12f).roundToInt()
                mutated.setBounds(inset, inset, sampleSize - inset, sampleSize - inset)
                mutated.draw(c)
            }
        }

        val totalPixels = sampleSize * sampleSize
        val fgPixels = fgBitmap?.let { bmp ->
            IntArray(totalPixels).also { bmp.getPixels(it, 0, sampleSize, 0, 0, sampleSize, sampleSize) }
        }
        val fullPixels = IntArray(totalPixels).also {
            fullBitmap.getPixels(it, 0, sampleSize, 0, 0, sampleSize, sampleSize)
        }
        fgBitmap?.recycle()
        fullBitmap.recycle()

        // Inspect inner 70% circle of foreground (if available) to distinguish:
        // (a) clean transparent logo/glyph  vs  (b) bright opaque backing card (like TMobile)
        val fgStats = fgPixels?.let { analyzeRegion(it, sampleSize, 0f, 0.40f) }
        val isCleanTransparentFg = fgStats != null &&
            fgStats.transparentRatio > 0.28f &&
            fgStats.brightLowSatRatio < 0.42f

        val fgR = Color.red(fgArgb)
        val fgG = Color.green(fgArgb)
        val fgB = Color.blue(fgArgb)

        val glyphPixels = IntArray(totalPixels)

        if (isCleanTransparentFg) {
            val cleanFgPixels = fgPixels!!
            // Clean transparent logo/glyph: filter faint soft drop shadows (alpha < 110 -> 0) and
            // ramp edges cleanly (110..175 -> 0..255) so icons render flat, bold, and razor-sharp.
            for (i in 0 until totalPixels) {
                val p = cleanFgPixels[i]
                val a = Color.alpha(p)
                if (a < 110) {
                    glyphPixels[i] = Color.TRANSPARENT
                } else {
                    val cleanAlpha = if (a >= 175) 255 else (((a - 110f) / 65f) * 255f).roundToInt().coerceIn(0, 255)
                    glyphPixels[i] = if (cleanAlpha == 0) {
                        Color.TRANSPARENT
                    } else {
                        Color.argb(cleanAlpha, fgR, fgG, fgB)
                    }
                }
            }
        } else {
            // Pick source pixels: prefer fgPixels if it contains a bright backing card with an emblem;
            // otherwise use the composite full icon pixels.
            val sourcePixels = if (fgPixels != null && fgStats != null && fgStats.brightLowSatRatio >= 0.42f) {
                fgPixels
            } else {
                fullPixels
            }
            val innerStats = analyzeRegion(sourcePixels, sampleSize, 0f, 0.38f)
            val outerRingStats = analyzeRegion(sourcePixels, sampleSize, 0.32f, 0.46f)

            val hasBrightCard = innerStats.brightLowSatRatio >= 0.35f || outerRingStats.brightLowSatRatio >= 0.45f
            if (hasBrightCard) {
                // Compute average color of bright, low-saturation backing-card pixels in inner 80% circle
                val cardColor = estimateBrightCardColor(sourcePixels, sampleSize)
                val cardR = Color.red(cardColor)
                val cardG = Color.green(cardColor)
                val cardB = Color.blue(cardColor)
                val cardLum = luminance(cardR, cardG, cardB)

                for (i in 0 until totalPixels) {
                    val p = sourcePixels[i]
                    val a = Color.alpha(p)
                    if (a < 110) {
                        glyphPixels[i] = Color.TRANSPARENT
                        continue
                    }
                    val r = Color.red(p)
                    val g = Color.green(p)
                    val b = Color.blue(p)
                    val lum = luminance(r, g, b)
                    val sat = saturation(r, g, b)
                    val chromaDist = sqrt(
                        ((r - cardR) * (r - cardR) +
                            (g - cardG) * (g - cardG) +
                            (b - cardB) * (b - cardB)).toFloat()
                    ) / 441.67f
                    val lumDiff = abs(cardLum - lum)
                    val emblemScore = (chromaDist * 0.72f + lumDiff * 0.48f + sat * 0.25f)
                        .coerceIn(0f, 1.5f)
                    val isBrightCardPixel = lum > 0.78f && sat < 0.24f && chromaDist < 0.16f
                    if (isBrightCardPixel || emblemScore < 0.20f) {
                        glyphPixels[i] = Color.TRANSPARENT
                    } else {
                        // Tight binary snap with crisp anti-aliased edge band only (no muddy washes)
                        val edgeFactor = ((emblemScore - 0.20f) / 0.14f).coerceIn(0f, 1f)
                        val alphaFactor = if (a >= 175) 1f else ((a - 110f) / 65f).coerceIn(0f, 1f)
                        val outAlpha = (edgeFactor * alphaFactor * 255f).roundToInt().coerceIn(0, 255)
                        glyphPixels[i] = if (outAlpha < 32) {
                            Color.TRANSPARENT
                        } else {
                            Color.argb(outAlpha, fgR, fgG, fgB)
                        }
                    }
                }
            } else {
                // Opaque colored or dark backing icon: estimate dominant outer-ring backing color
                // and snap interior cutout contrast cleanly between 0 (bgArgb) and 255 (fgArgb).
                val refR = outerRingStats.avgR
                val refG = outerRingStats.avgG
                val refB = outerRingStats.avgB
                val refLum = outerRingStats.avgLum

                var maxDist = 0.01f
                val dists = FloatArray(totalPixels)
                for (i in 0 until totalPixels) {
                    val p = sourcePixels[i]
                    if (Color.alpha(p) < 110) {
                        dists[i] = 0f
                        continue
                    }
                    val r = Color.red(p)
                    val g = Color.green(p)
                    val b = Color.blue(p)
                    val colorDist = sqrt(
                        ((r - refR) * (r - refR) +
                            (g - refG) * (g - refG) +
                            (b - refB) * (b - refB)).toFloat()
                    ) / 441.67f
                    val lumDist = abs(luminance(r, g, b) - refLum)
                    val combined = colorDist * 0.70f + lumDist * 0.55f
                    dists[i] = combined
                    if (combined > maxDist) maxDist = combined
                }

                val lowThreshold = (maxDist * 0.30f).coerceIn(0.12f, 0.28f)
                val highThreshold = (lowThreshold + 0.14f).coerceAtMost(maxDist.coerceAtLeast(lowThreshold + 0.08f))

                for (i in 0 until totalPixels) {
                    val a = Color.alpha(sourcePixels[i])
                    if (a < 110) {
                        glyphPixels[i] = Color.TRANSPARENT
                        continue
                    }
                    val edgeFactor = ((dists[i] - lowThreshold) / (highThreshold - lowThreshold)).coerceIn(0f, 1f)
                    val alphaFactor = if (a >= 175) 1f else ((a - 110f) / 65f).coerceIn(0f, 1f)
                    val outAlpha = (edgeFactor * alphaFactor * 255f).roundToInt().coerceIn(0, 255)
                    glyphPixels[i] = if (outAlpha < 32) {
                        Color.TRANSPARENT
                    } else {
                        Color.argb(outAlpha, fgR, fgG, fgB)
                    }
                }
            }
        }

        val outBitmap = createBitmap(sizePx, sizePx)
        val outCanvas = Canvas(outBitmap)
        val center = sizePx / 2f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgArgb }
        outCanvas.drawCircle(center, center, center, bgPaint)

        val rawGlyph = Bitmap.createBitmap(glyphPixels, sampleSize, sampleSize, Bitmap.Config.ARGB_8888)
        val glyphRect = android.graphics.Rect(0, 0, sizePx, sizePx)
        outCanvas.drawBitmap(rawGlyph, null, glyphRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        rawGlyph.recycle()

        return maskToCircle(outBitmap)
    }

    private data class RegionStats(
        val transparentRatio: Float,
        val brightLowSatRatio: Float,
        val avgLum: Float,
        val avgR: Float,
        val avgG: Float,
        val avgB: Float
    )

    private fun analyzeRegion(
        pixels: IntArray,
        size: Int,
        minRadiusFrac: Float,
        maxRadiusFrac: Float
    ): RegionStats {
        val center = size / 2f
        val minR2 = (minRadiusFrac * size).let { it * it }
        val maxR2 = (maxRadiusFrac * size).let { it * it }

        var total = 0
        var transparent = 0
        var opaque = 0
        var brightLowSat = 0
        var lumSum = 0.0
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0

        for (y in 0 until size) {
            val dy = y - center
            val rowOffset = y * size
            for (x in 0 until size) {
                val dx = x - center
                val d2 = dx * dx + dy * dy
                if (d2 < minR2 || d2 > maxR2) continue
                total++
                val p = pixels[rowOffset + x]
                val a = Color.alpha(p)
                if (a < 40) {
                    transparent++
                } else {
                    opaque++
                    val r = Color.red(p)
                    val g = Color.green(p)
                    val b = Color.blue(p)
                    val lum = luminance(r, g, b)
                    val sat = saturation(r, g, b)
                    if (lum > 0.80f && sat < 0.22f) {
                        brightLowSat++
                    }
                    lumSum += lum
                    rSum += r
                    gSum += g
                    bSum += b
                }
            }
        }

        val safeTotal = total.coerceAtLeast(1).toFloat()
        val safeOpaque = opaque.coerceAtLeast(1).toFloat()
        return RegionStats(
            transparentRatio = transparent / safeTotal,
            brightLowSatRatio = brightLowSat / safeOpaque,
            avgLum = (lumSum / safeOpaque).toFloat(),
            avgR = (rSum / safeOpaque).toFloat(),
            avgG = (gSum / safeOpaque).toFloat(),
            avgB = (bSum / safeOpaque).toFloat()
        )
    }

    private fun estimateBrightCardColor(pixels: IntArray, size: Int): Int {
        val center = size / 2f
        val maxR2 = (0.40f * size).let { it * it }
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L

        for (y in 0 until size) {
            val dy = y - center
            val rowOffset = y * size
            for (x in 0 until size) {
                val dx = x - center
                if (dx * dx + dy * dy > maxR2) continue
                val p = pixels[rowOffset + x]
                if (Color.alpha(p) < 120) continue
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                if (luminance(r, g, b) > 0.80f && saturation(r, g, b) < 0.22f) {
                    rSum += r
                    gSum += g
                    bSum += b
                    count++
                }
            }
        }
        return if (count > 0L) {
            Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        } else {
            Color.WHITE
        }
    }

    private fun luminance(r: Int, g: Int, b: Int): Float =
        (0.299f * r + 0.587f * g + 0.114f * b) / 255f

    private fun saturation(r: Int, g: Int, b: Int): Float {
        val maxC = maxOf(r, g, b)
        val minC = minOf(r, g, b)
        return if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC.toFloat()
    }

    private fun maskToCircle(source: Bitmap): Bitmap {
        val size = source.width
        val masked = createBitmap(size, size)
        val canvas = Canvas(masked)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, 0f, 0f, paint)
        source.recycle()
        return masked
    }
}

/**
 * Observes a cached or asynchronously rendered Material You themed icon for [app].
 * Returns `null` when theming is disabled or fallback is disabled for a non-monochrome app.
 */
@Composable
fun rememberThemedIcon(
    app: AppInfo,
    enabled: Boolean,
    sizePx: Int = 144
): ImageBitmap? {
    val config = LocalThemedIconConfig.current
    val loadRawDrawable = LocalRawIconLoader.current
    val active = enabled && config.enabled
    val key = remember(app.componentKey, active, config.isDarkTheme, config.bgArgb, config.fgArgb, config.fallbackEnabled, sizePx) {
        if (active) config.cacheKeyFor(app, sizePx.coerceIn(64, 192)) else null
    }
    val cached = remember(key) {
        if (key != null) ThemedIconRenderer.getCached(key) else null
    }
    val rendered by produceState<ImageBitmap?>(initialValue = cached, key1 = key) {
        if (key == null) {
            value = null
        } else {
            value = cached ?: ThemedIconRenderer.getOrRender(
                app = app,
                config = config,
                sizePx = sizePx,
                loadRawDrawable = loadRawDrawable
            )
        }
    }
    return if (active) rendered else null
}
