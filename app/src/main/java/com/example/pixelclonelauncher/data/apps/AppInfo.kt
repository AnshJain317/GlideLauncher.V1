package com.example.pixelclonelauncher.data.apps

import android.content.ComponentName
import android.os.UserHandle
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import java.util.Locale

/**
 * Immutable metadata for a launchable app activity discovered via [android.content.pm.LauncherApps].
 * Search tokens, section letter, and uninstall capability are pre-computed off the main thread.
 */
@Immutable
data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val userHandle: UserHandle,
    val isWorkProfile: Boolean = false,
    val isSystemApp: Boolean = false,
    val isUpdatedSystemApp: Boolean = false,
    val versionCode: Long = 0L,
    val lastUpdateTime: Long = 0L,
    val componentKey: String = buildComponentKey(userHandle, packageName, activityName),
    val statsKey: String = buildStatsKey(packageName, activityName),
    val sectionLetter: String = computeSectionLetter(label),
    val normalizedLabel: String = label.lowercase(Locale.ROOT),
    val normalizedPackage: String = packageName.lowercase(Locale.ROOT),
    val canUninstall: Boolean = !isSystemApp || isUpdatedSystemApp
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)

    companion object {
        fun buildComponentKey(
            userHandle: UserHandle,
            packageName: String,
            activityName: String
        ): String = "${userHandle.hashCode()}/$packageName/$activityName"

        fun buildStatsKey(
            packageName: String,
            activityName: String
        ): String = "$packageName/$activityName"

        fun computeSectionLetter(label: String): String {
            val first = label.trim().firstOrNull() ?: return "#"
            return if (first.isLetter()) first.uppercaseChar().toString() else "#"
        }
    }
}

/**
 * Cached rendered bitmaps for a single launchable app activity.
 */
@Immutable
data class AppIconSet(
    val icon: ImageBitmap,
    val monochromeIcon: ImageBitmap? = null
)
