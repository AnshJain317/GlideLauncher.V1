package com.example.pixelclonelauncher.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ItemType {
    APP, FOLDER, SHORTCUT, WIDGET
}

enum class ContainerType {
    WORKSPACE, DOCK
}

@Entity(tableName = "workspace_items")
data class WorkspaceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: ItemType,
    val pageIndex: Int = 0,
    val cellX: Int,
    val cellY: Int,
    val container: ContainerType,

    // For APP type (or pinned shortcut when shortcutId != null)
    val packageName: String? = null,
    val activityName: String? = null,
    val customLabel: String? = null,
    val swipeUpPackageName: String? = null,
    val shortcutId: String? = null,

    // For FOLDER type
    val folderId: String? = null,
    val folderName: String? = null,
    val isCoverMode: Boolean = false,

    // For WIDGET type
    val appWidgetId: Int = -1,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val widgetProviderClass: String? = null
)
