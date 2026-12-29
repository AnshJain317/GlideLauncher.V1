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
        subtitle = "At a Glance, app labels & grid layout",
        iconRes = R.drawable.ic_home
    ),
    DOCK(
        title = "Dock",
        subtitle = "Visibility, icon count, backdrop & search shortcut",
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
    WIDGETS(
        title = "Widgets",
        subtitle = "Rounded corners, padding & widget picker",
        iconRes = R.drawable.ic_widgets,
        milestoneBadge = "M4"
    ),
    GESTURES(
        title = "Gestures",
        subtitle = "Home swipe gestures & per-icon actions",
        iconRes = R.drawable.ic_gesture,
        milestoneBadge = "M3"
    ),
    BACKUP_RESTORE(
        title = "Backup & restore",
        subtitle = "Export & import full JSON layout backup",
        iconRes = R.drawable.ic_backup,
        milestoneBadge = "M5"
    )
}
