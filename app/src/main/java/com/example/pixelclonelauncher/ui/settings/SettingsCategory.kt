package com.example.pixelclonelauncher.ui.settings

import androidx.annotation.DrawableRes
import com.example.pixelclonelauncher.R

/**
 * Categorized Lawnchair-style Home Settings Hub structure matching PROJECT_SPEC.md.
 */
enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    @param:DrawableRes val iconRes: Int,
    val milestoneBadge: String? = null
) {
    GENERAL_THEMING(
        title = "General & Theming",
        subtitle = "Haptics, status bar icons, icon packs & shapes",
        iconRes = R.drawable.ic_palette
    ),
    HOME_SCREEN(
        title = "Home screen",
        subtitle = "Grid layout, icon size, labels & desktop lock",
        iconRes = R.drawable.ic_home
    ),
    AT_A_GLANCE(
        title = "At a Glance",
        subtitle = "Weather, live cards, hydration, battery & demo mode",
        iconRes = R.drawable.ic_glance_sparkle
    ),
    DOCK(
        title = "Dock",
        subtitle = "Visibility, icon count, search provider & shortcut",
        iconRes = R.drawable.ic_dock
    ),
    APP_DRAWER(
        title = "App drawer",
        subtitle = "Blur, opacity, search bar, suggestions & grid",
        iconRes = R.drawable.ic_apps
    ),
    FOLDERS(
        title = "Folders",
        subtitle = "Folder shapes, blur style & Cover Mode",
        iconRes = R.drawable.ic_folder
    ),
    GESTURES(
        title = "Gestures",
        subtitle = "Swipe down, double-tap lock & accessibility setup",
        iconRes = R.drawable.ic_gesture
    ),
    WIDGETS(
        title = "Widgets",
        subtitle = "Rounded corners, padding & widget picker",
        iconRes = R.drawable.ic_widgets,
        milestoneBadge = "M4"
    ),
    BACKUP_RESTORE(
        title = "Backup & restore",
        subtitle = "Export & import full JSON layout backup",
        iconRes = R.drawable.ic_backup,
        milestoneBadge = "M5"
    )
}
