package com.example.pixelclonelauncher.data.local

import androidx.compose.runtime.Immutable
import com.example.pixelclonelauncher.util.ScreenOffMethod
import com.example.pixelclonelauncher.util.VisualEffectsMode

/**
 * Available search providers for the bottom Dock Search Pill.
 */
enum class SearchBarProvider(val storageValue: String, val displayName: String) {
    GOOGLE("google", "Google"),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo"),
    BRAVE("brave", "Brave"),
    LOCAL_APP_SEARCH("local_app_search", "Local App Search");

    companion object {
        fun fromStorageValue(value: String?): SearchBarProvider =
            entries.firstOrNull { it.storageValue == value } ?: GOOGLE
    }
}

/**
 * Available actions for swiping down on the Home screen.
 */
enum class SwipeDownGesture(val storageValue: String, val displayName: String) {
    EXPAND_NOTIFICATIONS("expand_notifications", "Expand notifications"),
    OPEN_APP_SEARCH("open_app_search", "Open app search"),
    NONE("none", "None");

    companion object {
        fun fromStorageValue(value: String?): SwipeDownGesture =
            entries.firstOrNull { it.storageValue == value } ?: EXPAND_NOTIFICATIONS
    }
}

/**
 * Display style for live notification badges across Home, Dock, Folders, and App Drawer.
 */
enum class NotificationBadgeStyle(val storageValue: String, val displayName: String) {
    OFF("off", "Off"),
    DOT("dot", "Dot"),
    COUNT("count", "Count");

    companion object {
        fun fromStorageValue(value: String?): NotificationBadgeStyle =
            entries.firstOrNull { it.storageValue == value } ?: DOT
    }
}

/**
 * Text contrast tone for the borderless At a Glance Smartspace over the wallpaper.
 */
enum class AtAGlanceTextTone(val storageValue: String, val displayName: String) {
    AUTO("auto", "Auto"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromStorageValue(value: String?): AtAGlanceTextTone =
            entries.firstOrNull { it.storageValue == value } ?: AUTO
    }
}

/**
 * Available actions for double-tapping empty Home workspace space.
 */
enum class DoubleTapGesture(val storageValue: String, val displayName: String) {
    LOCK_SCREEN("lock_screen", "Lock screen"),
    OPEN_APP_SEARCH("open_app_search", "Open app search"),
    NONE("none", "None");

    companion object {
        fun fromStorageValue(value: String?): DoubleTapGesture =
            entries.firstOrNull { it.storageValue == value } ?: LOCK_SCREEN
    }
}

/**
 * Available built-in global fonts for Glide Launcher.
 * Imported custom fonts use keys prefixed with [CUSTOM_PREFIX].
 */
enum class LauncherFontOption(
    val storageValue: String,
    val displayName: String,
    val subtitle: String
) {
    SYSTEM_DEFAULT("system_default", "System Default", "Device default font"),
    GLIDE_GEOMETRIC("glide_geometric", "Glide Geometric", "Plus Jakarta Sans"),
    CLEAN_SANS("clean_sans", "Clean Sans", "Inter"),
    MODERN_ROUNDED("modern_rounded", "Modern Rounded", "Outfit"),
    CLASSIC_ROBOTO("classic_roboto", "Classic Roboto", "Android sans-serif");

    companion object {
        const val CUSTOM_PREFIX = "custom:"

        fun isCustomFontKey(value: String?): Boolean =
            !value.isNullOrBlank() && value.startsWith(CUSTOM_PREFIX)

        fun fromStorageValue(value: String?): LauncherFontOption =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM_DEFAULT

        fun sanitizeForBackup(value: String?): String =
            entries.firstOrNull { it.storageValue == value }?.storageValue
                ?: SYSTEM_DEFAULT.storageValue
    }
}

/**
 * Metadata for a user-imported `.ttf` / `.otf` font stored in app-internal storage.
 */
@Immutable
data class CustomFontEntry(
    val id: String,
    val displayName: String,
    val fileName: String
)

/**
 * Global launcher animation speed preset inspired by Pixel Launcher motion curves.
 */
enum class AnimationSpeed(
    val storageValue: String,
    val displayName: String,
    val subtitle: String
) {
    SNAPPY_05X("snappy_0.5x", "0.5x Snappy", "Fast Pixel-style spring motion (default)"),
    SMOOTH_10X("smooth_1.0x", "1.0x Smooth", "Relaxed natural spring motion"),
    OFF("off", "Off", "Instant transitions with no motion");

    companion object {
        fun fromStorageValue(value: String?): AnimationSpeed =
            entries.firstOrNull { it.storageValue == value } ?: SNAPPY_05X
    }
}

/**
 * User-defined folder inside the App Drawer.
 */
@Immutable
data class DrawerFolder(
    val id: String,
    val name: String,
    val appComponentKeys: List<String> = emptyList()
)

/**
 * User-configurable launcher preferences backed by Jetpack Preferences DataStore.
 */
@Immutable
data class LauncherSettings(
    // App Drawer
    val enableBackgroundBlur: Boolean = true,
    val drawerBlurRadiusPx: Int = LauncherPreferencesDataStore.DEFAULT_BLUR_RADIUS_PX,
    val drawerSheetOpacity: Float = LauncherPreferencesDataStore.DEFAULT_DRAWER_OPACITY,
    val showDrawerSearchBar: Boolean = true,
    val autoOpenKeyboardInDrawer: Boolean = false,
    val showSuggestedApps: Boolean = true,
    val drawerGridColumns: Int = 4,
    val showDrawerSectionHeaders: Boolean = false,
    val hideAppLabels: Boolean = false,
    val hiddenAppComponentKeys: Set<String> = emptySet(),
    val showHiddenAppsInSearch: Boolean = false,
    val drawerFolders: List<DrawerFolder> = emptyList(),
    val searchContactsInDrawer: Boolean = false,
    val stayInDrawerAfterAppLaunch: Boolean = true,
    // Appearance & Motion (v1.0.1 / v1.0.3)
    val launcherFont: String = LauncherFontOption.SYSTEM_DEFAULT.storageValue,
    val customFonts: List<CustomFontEntry> = emptyList(),
    val animationSpeed: AnimationSpeed = AnimationSpeed.SNAPPY_05X,
    val visualEffectsMode: VisualEffectsMode = VisualEffectsMode.AUTO,
    // Dock
    val showDock: Boolean = true,
    val dockIconCount: Int = 5,
    val showDockBackground: Boolean = false,
    val dockBackgroundOpacity: Float = LauncherPreferencesDataStore.DEFAULT_DOCK_OPACITY,
    val searchPillShortcut: SearchPillShortcut = SearchPillShortcut.GEMINI_LIVE,
    val searchBarProvider: SearchBarProvider = SearchBarProvider.GOOGLE,
    val swipeableDockPagesEnabled: Boolean = false,
    val dockPageCount: Int = 2,
    // Notification Badges (M4B)
    val notificationBadgeStyle: NotificationBadgeStyle = NotificationBadgeStyle.DOT,
    val showBadgesInAppDrawer: Boolean = true,
    val showNotificationPreviewInPopup: Boolean = true,
    // Material You Themed Icons (M4B)
    val themedIconsEnabled: Boolean = false,
    val themedIconsInAppDrawer: Boolean = false,
    val themedIconFallbackEnabled: Boolean = true,
    // General
    val hapticFeedbackEnabled: Boolean = true,
    val statusBarIconTint: String = "Auto",
    // Home Screen
    val showAtAGlance: Boolean = true,
    val hideHomeAppLabels: Boolean = false,
    val homeGridColumns: Int = 4,
    val homeGridRows: Int = 5,
    val iconSizeScale: Float = 1.0f,
    val labelFontScale: Float = 1.0f,
    val lockDesktopLayout: Boolean = false,
    val folderShape: String = "Circle",
    val folderInnerGrid: String = "3x3",
    val folderBlurEnabled: Boolean = true,
    val defaultCoverModeHint: Boolean = false,
    // Widgets (M4)
    val widgetCornerRadiusDp: Int = 20,
    val widgetPaddingDp: Int = 4,
    // Home Gestures (M3 / v1.0.3)
    val swipeDownGesture: SwipeDownGesture = SwipeDownGesture.EXPAND_NOTIFICATIONS,
    val doubleTapGesture: DoubleTapGesture = DoubleTapGesture.LOCK_SCREEN,
    val screenOffMethod: ScreenOffMethod = ScreenOffMethod.BANKING_SAFE_TIMEOUT,
    // At a Glance Cards (M3)
    val glanceWeatherEnabled: Boolean = true,
    val glanceTempUnitFahrenheit: Boolean = false,
    val atAGlanceTextTone: AtAGlanceTextTone = AtAGlanceTextTone.AUTO,
    val greetingEnabled: Boolean = true,
    val greetingUserName: String = "",
    val greetingAsDefaultFirst: Boolean = false,
    val showTimeInAtAGlance: Boolean = true,
    val weatherManualCity: String = "",
    val weatherLat: Double = 0.0,
    val weatherLon: Double = 0.0,
    val weatherHasCoords: Boolean = false,
    val weatherCachedTempC: Double = Double.NaN,
    val weatherCachedHighC: Double = Double.NaN,
    val weatherCachedLowC: Double = Double.NaN,
    val weatherCachedCode: Int = -1,
    val weatherCachedIsDay: Boolean = true,
    val weatherCachedCity: String = "",
    val weatherLastUpdatedMillis: Long = 0L,
    val glanceMusicEnabled: Boolean = true,
    val glanceDeliveryEnabled: Boolean = true,
    val deliverySwiggyEnabled: Boolean = true,
    val deliveryZomatoEnabled: Boolean = true,
    val deliveryBlinkitEnabled: Boolean = true,
    val deliveryZeptoEnabled: Boolean = true,
    val deliveryUberEnabled: Boolean = true,
    val glanceMapsEnabled: Boolean = true,
    val glanceTorchEnabled: Boolean = true,
    val glanceCalendarEnabled: Boolean = true,
    val calendarLookaheadHours: Int = 2,
    val glanceAlarmEnabled: Boolean = true,
    val alarmShowWindowHours: Int = 24,
    val glanceBatteryEnabled: Boolean = true,
    val lowBatteryThreshold: Int = 20,
    val showChargingCard: Boolean = true,
    // Hydration Tracker (M3)
    val hydrationEnabled: Boolean = true,
    val hydrationDailyGoalMl: Int = 2500,
    val hydrationGlassSizeMl: Int = 250,
    val hydrationIntervalMinutes: Int = 60,
    val hydrationStartHour: Int = 8,
    val hydrationEndHour: Int = 22,
    val hydrationAlwaysShowCard: Boolean = true,
    val hydrationTodayConsumedMl: Int = 0,
    val hydrationLastDrinkMillis: Long = 0L,
    val hydrationAnchorMillis: Long = 0L,
    val hydrationSnoozeUntilMillis: Long = 0L,
    val hydrationLastResetDate: String = "",
    // Backup & Restore (M5)
    val lastBackupTimestampMillis: Long = 0L,
    // Device-local onboarding flags (never exported/restored in backups)
    val hasPromptedDefaultHome: Boolean = false,
    val hasCompletedPermissionSetup: Boolean = false
)

/**
 * Launch frequency and recency tracking for the Suggested/Recent apps row.
 */
@Immutable
data class AppLaunchStat(
    val count: Int = 0,
    val lastLaunchedAtMs: Long = 0L
)
