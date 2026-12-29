package com.example.pixelclonelauncher.data.local

import androidx.compose.runtime.Immutable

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
    val showSuggestedApps: Boolean = true,
    val drawerGridColumns: Int = 4,
    val hideAppLabels: Boolean = false,
    // Dock
    val showDock: Boolean = true,
    val dockIconCount: Int = 5,
    val showDockBackground: Boolean = false,
    val dockBackgroundOpacity: Float = LauncherPreferencesDataStore.DEFAULT_DOCK_OPACITY,
    val searchPillShortcut: SearchPillShortcut = SearchPillShortcut.GEMINI_LIVE,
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
    val defaultCoverModeHint: Boolean = false
)

/**
 * Launch frequency and recency tracking for the Suggested/Recent apps row.
 */
@Immutable
data class AppLaunchStat(
    val count: Int = 0,
    val lastLaunchedAtMs: Long = 0L
)
