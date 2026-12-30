package com.example.pixelclonelauncher.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.local.CustomFontEntry
import com.example.pixelclonelauncher.data.local.LauncherFontOption
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

val PlusJakartaSansFontFamily: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
)

val InterFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val OutfitFontFamily: FontFamily = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold)
)

private val BaseMaterialTypography = Typography()

/**
 * Applies the chosen [fontFamily] across every Material 3 [Typography] style slot so
 * Home icons, At a Glance, folders, App Drawer, search bar, and Settings update immediately.
 */
fun buildLauncherTypography(fontFamily: FontFamily): Typography = Typography(
    displayLarge = BaseMaterialTypography.displayLarge.copy(fontFamily = fontFamily),
    displayMedium = BaseMaterialTypography.displayMedium.copy(fontFamily = fontFamily),
    displaySmall = BaseMaterialTypography.displaySmall.copy(fontFamily = fontFamily),
    headlineLarge = BaseMaterialTypography.headlineLarge.copy(fontFamily = fontFamily),
    headlineMedium = BaseMaterialTypography.headlineMedium.copy(fontFamily = fontFamily),
    headlineSmall = BaseMaterialTypography.headlineSmall.copy(fontFamily = fontFamily),
    titleLarge = BaseMaterialTypography.titleLarge.copy(fontFamily = fontFamily),
    titleMedium = BaseMaterialTypography.titleMedium.copy(fontFamily = fontFamily),
    titleSmall = BaseMaterialTypography.titleSmall.copy(fontFamily = fontFamily),
    bodyLarge = BaseMaterialTypography.bodyLarge.copy(fontFamily = fontFamily),
    bodyMedium = BaseMaterialTypography.bodyMedium.copy(fontFamily = fontFamily),
    bodySmall = BaseMaterialTypography.bodySmall.copy(fontFamily = fontFamily),
    labelLarge = BaseMaterialTypography.labelLarge.copy(fontFamily = fontFamily),
    labelMedium = BaseMaterialTypography.labelMedium.copy(fontFamily = fontFamily),
    labelSmall = BaseMaterialTypography.labelSmall.copy(fontFamily = fontFamily)
)

fun builtInFontFamily(option: LauncherFontOption): FontFamily = when (option) {
    LauncherFontOption.SYSTEM_DEFAULT -> FontFamily.Default
    LauncherFontOption.GLIDE_GEOMETRIC -> PlusJakartaSansFontFamily
    LauncherFontOption.CLEAN_SANS -> InterFontFamily
    LauncherFontOption.MODERN_ROUNDED -> OutfitFontFamily
    LauncherFontOption.CLASSIC_ROBOTO -> FontFamily.SansSerif
}

/**
 * Resolves the active [FontFamily] from either a built-in [LauncherFontOption] or an
 * imported custom font in app-internal storage, falling back safely to [FontFamily.Default].
 */
fun resolveLauncherFontFamily(
    context: Context,
    fontKey: String,
    customFonts: List<CustomFontEntry>
): FontFamily {
    if (LauncherFontOption.isCustomFontKey(fontKey)) {
        val entry = customFonts.firstOrNull { it.id == fontKey } ?: return FontFamily.Default
        return CustomFontStorage.loadFontFamily(context, entry.fileName) ?: FontFamily.Default
    }
    return builtInFontFamily(LauncherFontOption.fromStorageValue(fontKey))
}

/**
 * Manages copying, validating, loading, and deleting user-imported `.ttf` / `.otf` fonts
 * stored inside `filesDir/custom_fonts/`.
 */
object CustomFontStorage {
    private const val CUSTOM_FONTS_DIR = "custom_fonts"
    private const val MAX_FONT_BYTES = 25L * 1024L * 1024L // 25 MB safety cap
    private val ALLOWED_EXTENSIONS = setOf("ttf", "otf")

    private fun fontsDir(context: Context): File =
        File(context.applicationContext.filesDir, CUSTOM_FONTS_DIR).apply {
            if (!exists()) mkdirs()
        }

    fun sanitizeFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trimStart('.')
        return cleaned.ifBlank { "custom_font.ttf" }
    }

    fun hasAllowedFontExtension(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
        return ext in ALLOWED_EXTENSIONS
    }

    fun deriveDisplayName(fileName: String): String {
        val withoutExt = fileName.substringBeforeLast('.')
        return withoutExt
            .replace(Regex("[_-]+"), " ")
            .trim()
            .ifBlank { "Custom Font" }
    }

    fun importFromUri(context: Context, uri: Uri): Result<CustomFontEntry> {
        val appContext = context.applicationContext
        val rawName = queryDisplayName(appContext, uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: ""

        if (rawName.isBlank() || !hasAllowedFontExtension(rawName)) {
            return Result.failure(IllegalArgumentException("Please select a valid .ttf or .otf font file."))
        }

        val dir = fontsDir(appContext)
        val sanitizedBase = sanitizeFileName(rawName)
        val ext = sanitizedBase.substringAfterLast('.', "ttf").lowercase(Locale.ROOT)
        val stem = sanitizedBase.substringBeforeLast('.').ifBlank { "font" }
        var targetFile = File(dir, "$stem.$ext")
        var suffix = 1
        while (targetFile.exists()) {
            targetFile = File(dir, "${stem}_$suffix.$ext")
            suffix++
        }

        val tempFile = File(dir, ".tmp_${System.nanoTime()}.$ext")
        return try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: return Result.failure(IOException("Unable to open selected font file."))

            var totalBytes = 0L
            input.use { inStream ->
                FileOutputStream(tempFile).use { outStream ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = inStream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_FONT_BYTES) {
                            throw IOException("Font file is too large (max 25 MB).")
                        }
                        outStream.write(buffer, 0, read)
                    }
                    outStream.flush()
                }
            }

            if (totalBytes <= 0L) {
                throw IOException("Selected font file is empty.")
            }

            // Strictly validate by loading via Android Typeface before accepting the file.
            val loadedTypeface = Typeface.createFromFile(tempFile)
            if (loadedTypeface == null) {
                throw IllegalArgumentException("Font file is invalid or corrupted.")
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val finalFileName = targetFile.name
            val entry = CustomFontEntry(
                id = "${LauncherFontOption.CUSTOM_PREFIX}$finalFileName",
                displayName = deriveDisplayName(rawName),
                fileName = finalFileName
            )
            Result.success(entry)
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { if (targetFile.exists()) targetFile.delete() }
            Result.failure(
                IllegalArgumentException(
                    t.message?.takeIf { it.isNotBlank() }
                        ?: "Could not load font. The file may be corrupted or unsupported.",
                    t
                )
            )
        }
    }

    fun loadFontFamily(context: Context, fileName: String): FontFamily? {
        if (fileName.isBlank()) return null
        val safeName = File(fileName).name
        val file = File(fontsDir(context), safeName)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val typeface = Typeface.createFromFile(file) ?: return null
            FontFamily(typeface)
        }.getOrNull()
    }

    fun deleteFont(context: Context, entry: CustomFontEntry): Boolean {
        val safeName = File(entry.fileName).name
        val file = File(fontsDir(context), safeName)
        return runCatching { if (file.exists()) file.delete() else true }.getOrDefault(false)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
