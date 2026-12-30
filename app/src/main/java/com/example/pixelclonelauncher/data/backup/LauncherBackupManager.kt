package com.example.pixelclonelauncher.data.backup

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.AtAGlanceTextTone
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.DoubleTapGesture
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.LauncherFontOption
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut
import com.example.pixelclonelauncher.data.local.SwipeDownGesture
import com.example.pixelclonelauncher.data.local.WorkspaceItemDao
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.widgets.WidgetHostManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WidgetPlaceholder(
    val providerComponent: String,
    val packageName: String,
    val pageIndex: Int,
    val col: Int,
    val row: Int,
    val spanX: Int,
    val spanY: Int
)

data class BackupSummary(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val appVersion: String,
    val iconCount: Int,
    val folderCount: Int,
    val dockItemCount: Int,
    val widgetPlaceholderCount: Int,
    val skippedMissingApps: Int
)

data class ParsedBackup(
    val settings: LauncherSettings,
    val topLevelItems: List<WorkspaceItemEntity>,
    val folderTempKeyByIndex: Map<Int, String>,
    val childrenByFolderTempKey: Map<String, List<WorkspaceItemEntity>>,
    val widgetPlaceholders: List<WidgetPlaceholder>,
    val summary: BackupSummary
)

sealed interface BackupValidationResult {
    data class Valid(val backup: ParsedBackup) : BackupValidationResult
    data class Invalid(val errorMessage: String) : BackupValidationResult
}

data class BackupRestoreResult(
    val restoredIcons: Int,
    val restoredFolders: Int,
    val restoredDockItems: Int,
    val skippedMissingApps: Int,
    val skippedWidgets: Int
) {
    fun formatSummaryMessage(): String {
        val parts = mutableListOf<String>()
        parts.add(
            "Restored $restoredIcons ${if (restoredIcons == 1) "icon" else "icons"}"
        )
        parts.add(
            "$restoredFolders ${if (restoredFolders == 1) "folder" else "folders"}"
        )
        parts.add(
            "$restoredDockItems Dock ${if (restoredDockItems == 1) "item" else "items"}"
        )
        val notes = mutableListOf<String>()
        if (skippedMissingApps > 0) {
            notes.add("$skippedMissingApps uninstalled ${if (skippedMissingApps == 1) "app" else "apps"} skipped")
        }
        if (skippedWidgets > 0) {
            notes.add("$skippedWidgets ${if (skippedWidgets == 1) "widget needs" else "widgets need"} manual re-adding")
        }
        return if (notes.isEmpty()) {
            parts.joinToString(", ")
        } else {
            "${parts.joinToString(", ")} • ${notes.joinToString(", ")}"
        }
    }
}

/**
 * Zero-dependency JSON Backup & Restore engine using Android's built-in `org.json` and
 * Storage Access Framework URIs (zero storage permissions required).
 *
 * Schema v1 stores:
 * - All user-configurable [LauncherSettings] preferences (excluding ephemeral Demo Mode flags)
 * - All Room workspace items (Workspace apps, folders + remapped children, Dock items with `pageIndex`)
 * - Widget metadata placeholders (explicitly noting raw `appWidgetId` bindings cannot transfer)
 */
class LauncherBackupManager(
    context: Context,
    private val preferencesDataStore: LauncherPreferencesDataStore,
    private val workspaceItemDao: WorkspaceItemDao,
    private val widgetHostManager: WidgetHostManager
) {
    private val appContext = context.applicationContext

    suspend fun exportToUri(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val settings = preferencesDataStore.settings.first()
            val allItems = workspaceItemDao.getAllItemsOnce()
            val json = buildBackupJson(settings, allItems, now)

            val outputStream = appContext.contentResolver.openOutputStream(uri, "wt")
                ?: return@withContext Result.failure(IOException("Unable to open destination file"))
            outputStream.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
                writer.write(json.toString(2))
            }

            preferencesDataStore.setLastBackupTimestampMillis(now)
            Result.success(now)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun readAndValidate(uri: Uri): BackupValidationResult = withContext(Dispatchers.IO) {
        try {
            val inputStream = appContext.contentResolver.openInputStream(uri)
                ?: return@withContext BackupValidationResult.Invalid("Unable to open selected backup file.")
            val raw = inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            if (raw.isBlank()) {
                return@withContext BackupValidationResult.Invalid("Selected file is empty.")
            }
            parseAndValidateJson(raw)
        } catch (_: SecurityException) {
            BackupValidationResult.Invalid("Permission denied while reading backup file.")
        } catch (e: IOException) {
            BackupValidationResult.Invalid(e.message ?: "Unable to read backup file.")
        } catch (e: Exception) {
            BackupValidationResult.Invalid(e.message ?: "Invalid backup file.")
        }
    }

    suspend fun applyBackup(backup: ParsedBackup): Result<BackupRestoreResult> =
        withContext(Dispatchers.IO) {
            try {
                // 1. Snapshot existing appWidgetIds so we only free them after Room succeeds.
                val oldWidgetIds = workspaceItemDao.getAllItemsOnce()
                    .filter { it.type == ItemType.WIDGET && it.appWidgetId >= 0 }
                    .map { it.appWidgetId }

                // 2. Atomically replace Workspace, Dock, and Folder items in a single Room transaction.
                workspaceItemDao.replaceAllFromBackup(
                    topLevelItems = backup.topLevelItems,
                    folderTempKeyByIndex = backup.folderTempKeyByIndex,
                    childrenByFolderTempKey = backup.childrenByFolderTempKey
                )

                // 3. Only after Room succeeds, free old widget IDs and restore preferences
                //    (Demo Mode is never persisted or enabled by backups).
                for (widgetId in oldWidgetIds) {
                    widgetHostManager.deleteWidgetId(widgetId)
                }
                preferencesDataStore.restoreSettings(backup.settings)

                Result.success(
                    BackupRestoreResult(
                        restoredIcons = backup.summary.iconCount,
                        restoredFolders = backup.summary.folderCount,
                        restoredDockItems = backup.summary.dockItemCount,
                        skippedMissingApps = backup.summary.skippedMissingApps,
                        skippedWidgets = backup.summary.widgetPlaceholderCount
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    internal fun buildBackupJson(
        settings: LauncherSettings,
        allItems: List<WorkspaceItemEntity>,
        exportedAtMillis: Long
    ): JSONObject {
        val root = JSONObject()
        root.put(KEY_SCHEMA_VERSION, SCHEMA_VERSION)
        root.put(KEY_EXPORTED_AT, exportedAtMillis)
        root.put(KEY_APP_VERSION, resolveAppVersionName())
        root.put(KEY_DEMO_MODE_INCLUDED, false)
        root.put(
            KEY_WIDGET_NOTE,
            "Raw appWidgetId bindings cannot transfer across app installs or devices. " +
                "Widget placeholders record layout metadata for manual re-adding."
        )

        root.put(KEY_SETTINGS, encodeSettings(settings))

        val itemsArray = JSONArray()
        val widgetsArray = JSONArray()

        // Map Room folder IDs -> stable string backup keys so parent-child relations survive restore.
        val folderKeyById = HashMap<String, String>()
        allItems
            .filter { it.type == ItemType.FOLDER && it.folderId == null }
            .sortedBy { it.id }
            .forEachIndexed { idx, folder ->
                folderKeyById[folder.id.toString()] = "folder_$idx"
            }

        for (item in allItems.sortedBy { it.id }) {
            if (item.type == ItemType.WIDGET) {
                widgetsArray.put(
                    JSONObject()
                        .put("providerComponent", item.widgetProviderClass.orEmpty())
                        .put("packageName", item.packageName.orEmpty())
                        .put("pageIndex", item.pageIndex)
                        .put("col", item.cellX)
                        .put("row", item.cellY)
                        .put("spanX", item.spanX.coerceAtLeast(1))
                        .put("spanY", item.spanY.coerceAtLeast(1))
                )
                continue
            }

            val obj = JSONObject()
                .put("type", item.type.name)
                .put("container", item.container.name)
                .put("pageIndex", item.pageIndex)
                .put("cellX", item.cellX)
                .put("cellY", item.cellY)

            if (item.type == ItemType.FOLDER) {
                obj.put("folderKey", folderKeyById[item.id.toString()] ?: "folder_${item.id}")
                obj.put("folderName", item.folderName ?: "Folder")
                obj.put("isCoverMode", item.isCoverMode)
            } else {
                item.packageName?.let { obj.put("packageName", it) }
                item.activityName?.let { obj.put("activityName", it) }
                item.customLabel?.let { obj.put("customLabel", it) }
                item.swipeUpPackageName?.let { obj.put("swipeUpPackageName", it) }
                item.shortcutId?.let { obj.put("shortcutId", it) }
                val rawFid = item.folderId
                if (rawFid != null) {
                    val mappedKey = folderKeyById[rawFid] ?: continue // skip orphaned folder child
                    obj.put("parentFolderKey", mappedKey)
                }
            }
            itemsArray.put(obj)
        }

        root.put(KEY_ITEMS, itemsArray)
        root.put(KEY_WIDGET_PLACEHOLDERS, widgetsArray)
        return root
    }

    internal fun parseAndValidateJson(rawJson: String): BackupValidationResult {
        val root = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return BackupValidationResult.Invalid("Backup file is corrupted or not valid JSON.")
        }

        if (!root.has(KEY_SCHEMA_VERSION) || !root.has(KEY_SETTINGS) || !root.has(KEY_ITEMS)) {
            return BackupValidationResult.Invalid(
                "Backup file is missing required keys (schemaVersion, settings, or items)."
            )
        }

        val version = root.optInt(KEY_SCHEMA_VERSION, -1)
        if (version != SCHEMA_VERSION) {
            return BackupValidationResult.Invalid(
                "Unsupported backup schemaVersion: $version (expected $SCHEMA_VERSION)."
            )
        }

        val settingsObj = root.optJSONObject(KEY_SETTINGS)
            ?: return BackupValidationResult.Invalid("Backup settings block is invalid.")
        val itemsArray = root.optJSONArray(KEY_ITEMS)
            ?: return BackupValidationResult.Invalid("Backup items list is invalid.")

        val decodedSettings = decodeSettings(settingsObj)
        val installedPackages = loadInstalledPackages()

        val rawFolders = mutableListOf<Pair<String, WorkspaceItemEntity>>()
        val rawTopLevelApps = mutableListOf<WorkspaceItemEntity>()
        val rawChildrenByFolderKey = LinkedHashMap<String, MutableList<WorkspaceItemEntity>>()
        var skippedMissingApps = 0

        for (i in 0 until itemsArray.length()) {
            val obj = itemsArray.optJSONObject(i) ?: continue
            val typeName = obj.optString("type", "")
            val type = runCatching { ItemType.valueOf(typeName) }.getOrNull() ?: continue
            if (type == ItemType.WIDGET) continue

            val container = runCatching {
                ContainerType.valueOf(obj.optString("container", ContainerType.WORKSPACE.name))
            }.getOrDefault(ContainerType.WORKSPACE)
            val pageIndex = obj.optInt("pageIndex", 0).coerceAtLeast(0)
            val cellX = obj.optInt("cellX", 0).coerceAtLeast(0)
            val cellY = obj.optInt("cellY", 0).coerceAtLeast(0)

            if (type == ItemType.FOLDER) {
                val folderKey = obj.optString("folderKey", "").ifBlank { "folder_imp_$i" }
                val folderEntity = WorkspaceItemEntity(
                    id = 0,
                    type = ItemType.FOLDER,
                    pageIndex = pageIndex,
                    cellX = cellX,
                    cellY = cellY,
                    container = container,
                    folderName = obj.optString("folderName", "Folder").ifBlank { "Folder" },
                    isCoverMode = obj.optBoolean("isCoverMode", false)
                )
                rawFolders.add(folderKey to folderEntity)
            } else {
                val pkg = obj.optString("packageName", "").takeIf { it.isNotBlank() }
                if (pkg == null || pkg !in installedPackages) {
                    skippedMissingApps++
                    continue
                }
                val entity = WorkspaceItemEntity(
                    id = 0,
                    type = type,
                    pageIndex = pageIndex,
                    cellX = cellX,
                    cellY = cellY,
                    container = container,
                    packageName = pkg,
                    activityName = obj.optString("activityName", "").takeIf { it.isNotBlank() },
                    customLabel = obj.optString("customLabel", "").takeIf { it.isNotBlank() },
                    swipeUpPackageName = obj.optString("swipeUpPackageName", "").takeIf { it.isNotBlank() },
                    shortcutId = obj.optString("shortcutId", "").takeIf { it.isNotBlank() }
                )
                val parentFolderKey = obj.optString("parentFolderKey", "").takeIf { it.isNotBlank() }
                if (parentFolderKey != null) {
                    rawChildrenByFolderKey.getOrPut(parentFolderKey) { mutableListOf() }.add(entity)
                } else {
                    rawTopLevelApps.add(entity)
                }
            }
        }

        val topLevelItems = mutableListOf<WorkspaceItemEntity>()
        val folderTempKeyByIndex = LinkedHashMap<Int, String>()
        val validChildrenByKey = LinkedHashMap<String, List<WorkspaceItemEntity>>()

        var restoredIcons = 0
        var restoredFolders = 0
        var restoredDockItems = 0

        // Add top-level apps & dock apps first.
        for (app in rawTopLevelApps) {
            topLevelItems.add(app)
            if (app.container == ContainerType.DOCK) {
                restoredDockItems++
            } else {
                restoredIcons++
            }
        }

        // Preserve folders with >= 2 installed children; unwrap single-survivor folders cleanly.
        for ((folderKey, folderEntity) in rawFolders) {
            val children = rawChildrenByFolderKey[folderKey].orEmpty()
            when {
                children.isEmpty() -> Unit
                children.size == 1 -> {
                    val survivor = children.first().copy(
                        id = 0,
                        folderId = null,
                        pageIndex = folderEntity.pageIndex,
                        cellX = folderEntity.cellX,
                        cellY = folderEntity.cellY,
                        container = folderEntity.container
                    )
                    topLevelItems.add(survivor)
                    if (survivor.container == ContainerType.DOCK) {
                        restoredDockItems++
                    } else {
                        restoredIcons++
                    }
                }
                else -> {
                    val idx = topLevelItems.size
                    topLevelItems.add(folderEntity)
                    folderTempKeyByIndex[idx] = folderKey
                    validChildrenByKey[folderKey] = children
                    restoredFolders++
                    if (folderEntity.container == ContainerType.DOCK) {
                        restoredDockItems++
                    }
                    restoredIcons += children.size
                }
            }
        }

        // Parse widget metadata placeholders (never inserted as live broken widgets).
        val placeholders = mutableListOf<WidgetPlaceholder>()
        val widgetsArray = root.optJSONArray(KEY_WIDGET_PLACEHOLDERS)
        if (widgetsArray != null) {
            for (i in 0 until widgetsArray.length()) {
                val obj = widgetsArray.optJSONObject(i) ?: continue
                placeholders.add(
                    WidgetPlaceholder(
                        providerComponent = obj.optString("providerComponent", ""),
                        packageName = obj.optString("packageName", ""),
                        pageIndex = obj.optInt("pageIndex", 0).coerceAtLeast(0),
                        col = obj.optInt("col", 0).coerceAtLeast(0),
                        row = obj.optInt("row", 0).coerceAtLeast(0),
                        spanX = obj.optInt("spanX", 1).coerceAtLeast(1),
                        spanY = obj.optInt("spanY", 1).coerceAtLeast(1)
                    )
                )
            }
        }

        val summary = BackupSummary(
            schemaVersion = version,
            exportedAtMillis = root.optLong(KEY_EXPORTED_AT, 0L),
            appVersion = root.optString(KEY_APP_VERSION, "1.0"),
            iconCount = restoredIcons,
            folderCount = restoredFolders,
            dockItemCount = restoredDockItems,
            widgetPlaceholderCount = placeholders.size,
            skippedMissingApps = skippedMissingApps
        )

        return BackupValidationResult.Valid(
            ParsedBackup(
                settings = decodedSettings,
                topLevelItems = topLevelItems,
                folderTempKeyByIndex = folderTempKeyByIndex,
                childrenByFolderTempKey = validChildrenByKey,
                widgetPlaceholders = placeholders,
                summary = summary
            )
        )
    }

    private fun encodeSettings(s: LauncherSettings): JSONObject = JSONObject().apply {
        // App Drawer
        put("enableBackgroundBlur", s.enableBackgroundBlur)
        put("drawerBlurRadiusPx", s.drawerBlurRadiusPx)
        put("drawerSheetOpacity", s.drawerSheetOpacity.toDouble())
        put("showDrawerSearchBar", s.showDrawerSearchBar)
        put("autoOpenKeyboardInDrawer", s.autoOpenKeyboardInDrawer)
        put("showSuggestedApps", s.showSuggestedApps)
        put("drawerGridColumns", s.drawerGridColumns)
        put("showDrawerSectionHeaders", s.showDrawerSectionHeaders)
        put("hideAppLabels", s.hideAppLabels)
        put("hiddenAppComponentKeys", JSONArray().apply {
            s.hiddenAppComponentKeys.sorted().forEach { put(it) }
        })
        put("showHiddenAppsInSearch", s.showHiddenAppsInSearch)
        put("drawerFolders", LauncherPreferencesDataStore.encodeDrawerFoldersToJsonArray(s.drawerFolders))
        put("searchContactsInDrawer", s.searchContactsInDrawer)
        put("stayInDrawerAfterAppLaunch", s.stayInDrawerAfterAppLaunch)
        // Appearance & Motion (only export built-in font choice for portability)
        put("launcherFont", LauncherFontOption.sanitizeForBackup(s.launcherFont))
        put("animationSpeed", s.animationSpeed.storageValue)
        // Dock
        put("showDock", s.showDock)
        put("dockIconCount", s.dockIconCount)
        put("showDockBackground", s.showDockBackground)
        put("dockBackgroundOpacity", s.dockBackgroundOpacity.toDouble())
        put("searchPillShortcut", s.searchPillShortcut.storageValue)
        put("searchBarProvider", s.searchBarProvider.storageValue)
        put("swipeableDockPagesEnabled", s.swipeableDockPagesEnabled)
        put("dockPageCount", s.dockPageCount)
        // Badges
        put("notificationBadgeStyle", s.notificationBadgeStyle.storageValue)
        put("showBadgesInAppDrawer", s.showBadgesInAppDrawer)
        put("showNotificationPreviewInPopup", s.showNotificationPreviewInPopup)
        // Themed Icons
        put("themedIconsEnabled", s.themedIconsEnabled)
        put("themedIconsInAppDrawer", s.themedIconsInAppDrawer)
        put("themedIconFallbackEnabled", s.themedIconFallbackEnabled)
        // General
        put("hapticFeedbackEnabled", s.hapticFeedbackEnabled)
        put("statusBarIconTint", s.statusBarIconTint)
        // Home Screen
        put("showAtAGlance", s.showAtAGlance)
        put("hideHomeAppLabels", s.hideHomeAppLabels)
        put("homeGridColumns", s.homeGridColumns)
        put("homeGridRows", s.homeGridRows)
        put("iconSizeScale", s.iconSizeScale.toDouble())
        put("labelFontScale", s.labelFontScale.toDouble())
        put("lockDesktopLayout", s.lockDesktopLayout)
        put("folderShape", s.folderShape)
        put("folderInnerGrid", s.folderInnerGrid)
        put("folderBlurEnabled", s.folderBlurEnabled)
        put("defaultCoverModeHint", s.defaultCoverModeHint)
        // Widgets
        put("widgetCornerRadiusDp", s.widgetCornerRadiusDp)
        put("widgetPaddingDp", s.widgetPaddingDp)
        // Gestures
        put("swipeDownGesture", s.swipeDownGesture.storageValue)
        put("doubleTapGesture", s.doubleTapGesture.storageValue)
        // At a Glance Preferences (no ephemeral Demo Mode flags exported)
        put("glanceWeatherEnabled", s.glanceWeatherEnabled)
        put("glanceTempUnitFahrenheit", s.glanceTempUnitFahrenheit)
        put("atAGlanceTextTone", s.atAGlanceTextTone.storageValue)
        put("greetingEnabled", s.greetingEnabled)
        put("greetingUserName", s.greetingUserName)
        put("greetingAsDefaultFirst", s.greetingAsDefaultFirst)
        put("showTimeInAtAGlance", s.showTimeInAtAGlance)
        put("weatherManualCity", s.weatherManualCity)
        put("weatherLat", s.weatherLat)
        put("weatherLon", s.weatherLon)
        put("weatherHasCoords", s.weatherHasCoords)
        put("glanceMusicEnabled", s.glanceMusicEnabled)
        put("glanceDeliveryEnabled", s.glanceDeliveryEnabled)
        put("deliverySwiggyEnabled", s.deliverySwiggyEnabled)
        put("deliveryZomatoEnabled", s.deliveryZomatoEnabled)
        put("deliveryBlinkitEnabled", s.deliveryBlinkitEnabled)
        put("deliveryZeptoEnabled", s.deliveryZeptoEnabled)
        put("deliveryUberEnabled", s.deliveryUberEnabled)
        put("glanceMapsEnabled", s.glanceMapsEnabled)
        put("glanceTorchEnabled", s.glanceTorchEnabled)
        put("glanceCalendarEnabled", s.glanceCalendarEnabled)
        put("calendarLookaheadHours", s.calendarLookaheadHours)
        put("glanceAlarmEnabled", s.glanceAlarmEnabled)
        put("alarmShowWindowHours", s.alarmShowWindowHours)
        put("glanceBatteryEnabled", s.glanceBatteryEnabled)
        put("lowBatteryThreshold", s.lowBatteryThreshold)
        put("showChargingCard", s.showChargingCard)
        // Hydration preferences
        put("hydrationEnabled", s.hydrationEnabled)
        put("hydrationDailyGoalMl", s.hydrationDailyGoalMl)
        put("hydrationGlassSizeMl", s.hydrationGlassSizeMl)
        put("hydrationIntervalMinutes", s.hydrationIntervalMinutes)
        put("hydrationStartHour", s.hydrationStartHour)
        put("hydrationEndHour", s.hydrationEndHour)
        put("hydrationAlwaysShowCard", s.hydrationAlwaysShowCard)
    }

    private fun decodeSettings(obj: JSONObject): LauncherSettings {
        val d = LauncherSettings()
        return d.copy(
            enableBackgroundBlur = obj.optBoolean("enableBackgroundBlur", d.enableBackgroundBlur),
            drawerBlurRadiusPx = obj.optInt("drawerBlurRadiusPx", d.drawerBlurRadiusPx)
                .coerceIn(LauncherPreferencesDataStore.MIN_BLUR_RADIUS_PX, LauncherPreferencesDataStore.MAX_BLUR_RADIUS_PX),
            drawerSheetOpacity = obj.optDouble("drawerSheetOpacity", d.drawerSheetOpacity.toDouble())
                .toFloat().coerceIn(LauncherPreferencesDataStore.MIN_OPACITY, LauncherPreferencesDataStore.MAX_OPACITY),
            showDrawerSearchBar = obj.optBoolean("showDrawerSearchBar", d.showDrawerSearchBar),
            autoOpenKeyboardInDrawer = obj.optBoolean("autoOpenKeyboardInDrawer", d.autoOpenKeyboardInDrawer),
            showSuggestedApps = obj.optBoolean("showSuggestedApps", d.showSuggestedApps),
            drawerGridColumns = obj.optInt("drawerGridColumns", d.drawerGridColumns).coerceIn(4, 5),
            showDrawerSectionHeaders = obj.optBoolean("showDrawerSectionHeaders", d.showDrawerSectionHeaders),
            hideAppLabels = obj.optBoolean("hideAppLabels", d.hideAppLabels),
            hiddenAppComponentKeys = decodeStringSet(obj.optJSONArray("hiddenAppComponentKeys")),
            showHiddenAppsInSearch = obj.optBoolean("showHiddenAppsInSearch", d.showHiddenAppsInSearch),
            drawerFolders = when {
                obj.optJSONArray("drawerFolders") != null ->
                    LauncherPreferencesDataStore.decodeDrawerFoldersFromJsonArray(obj.optJSONArray("drawerFolders"))
                obj.has("drawerFolders") ->
                    LauncherPreferencesDataStore.decodeDrawerFolders(obj.optString("drawerFolders", ""))
                else -> emptyList()
            },
            searchContactsInDrawer = obj.optBoolean("searchContactsInDrawer", d.searchContactsInDrawer),
            stayInDrawerAfterAppLaunch = obj.optBoolean("stayInDrawerAfterAppLaunch", d.stayInDrawerAfterAppLaunch),
            launcherFont = LauncherFontOption.sanitizeForBackup(
                obj.optString("launcherFont", d.launcherFont)
            ),
            animationSpeed = AnimationSpeed.fromStorageValue(
                obj.optString("animationSpeed", d.animationSpeed.storageValue)
            ),
            showDock = obj.optBoolean("showDock", d.showDock),
            dockIconCount = obj.optInt("dockIconCount", d.dockIconCount).coerceIn(4, 6),
            showDockBackground = obj.optBoolean("showDockBackground", d.showDockBackground),
            dockBackgroundOpacity = obj.optDouble("dockBackgroundOpacity", d.dockBackgroundOpacity.toDouble())
                .toFloat().coerceIn(LauncherPreferencesDataStore.MIN_OPACITY, LauncherPreferencesDataStore.MAX_OPACITY),
            searchPillShortcut = SearchPillShortcut.fromStorageValue(obj.optString("searchPillShortcut", d.searchPillShortcut.storageValue)),
            searchBarProvider = SearchBarProvider.fromStorageValue(obj.optString("searchBarProvider", d.searchBarProvider.storageValue)),
            swipeableDockPagesEnabled = obj.optBoolean("swipeableDockPagesEnabled", d.swipeableDockPagesEnabled),
            dockPageCount = obj.optInt("dockPageCount", d.dockPageCount).coerceIn(2, 3),
            notificationBadgeStyle = NotificationBadgeStyle.fromStorageValue(obj.optString("notificationBadgeStyle", d.notificationBadgeStyle.storageValue)),
            showBadgesInAppDrawer = obj.optBoolean("showBadgesInAppDrawer", d.showBadgesInAppDrawer),
            showNotificationPreviewInPopup = obj.optBoolean("showNotificationPreviewInPopup", d.showNotificationPreviewInPopup),
            themedIconsEnabled = obj.optBoolean("themedIconsEnabled", d.themedIconsEnabled),
            themedIconsInAppDrawer = obj.optBoolean("themedIconsInAppDrawer", d.themedIconsInAppDrawer),
            themedIconFallbackEnabled = obj.optBoolean("themedIconFallbackEnabled", d.themedIconFallbackEnabled),
            hapticFeedbackEnabled = obj.optBoolean("hapticFeedbackEnabled", d.hapticFeedbackEnabled),
            statusBarIconTint = obj.optString("statusBarIconTint", d.statusBarIconTint),
            showAtAGlance = obj.optBoolean("showAtAGlance", d.showAtAGlance),
            hideHomeAppLabels = obj.optBoolean("hideHomeAppLabels", d.hideHomeAppLabels),
            homeGridColumns = obj.optInt("homeGridColumns", d.homeGridColumns).coerceIn(4, 5),
            homeGridRows = obj.optInt("homeGridRows", d.homeGridRows).coerceIn(4, 7),
            iconSizeScale = obj.optDouble("iconSizeScale", d.iconSizeScale.toDouble()).toFloat().coerceIn(0.8f, 1.25f),
            labelFontScale = obj.optDouble("labelFontScale", d.labelFontScale.toDouble()).toFloat().coerceIn(0.8f, 1.2f),
            lockDesktopLayout = obj.optBoolean("lockDesktopLayout", d.lockDesktopLayout),
            folderShape = obj.optString("folderShape", d.folderShape),
            folderInnerGrid = obj.optString("folderInnerGrid", d.folderInnerGrid),
            folderBlurEnabled = obj.optBoolean("folderBlurEnabled", d.folderBlurEnabled),
            defaultCoverModeHint = obj.optBoolean("defaultCoverModeHint", d.defaultCoverModeHint),
            widgetCornerRadiusDp = obj.optInt("widgetCornerRadiusDp", d.widgetCornerRadiusDp).coerceIn(0, 40),
            widgetPaddingDp = obj.optInt("widgetPaddingDp", d.widgetPaddingDp).coerceIn(0, 12),
            swipeDownGesture = SwipeDownGesture.fromStorageValue(obj.optString("swipeDownGesture", d.swipeDownGesture.storageValue)),
            doubleTapGesture = DoubleTapGesture.fromStorageValue(obj.optString("doubleTapGesture", d.doubleTapGesture.storageValue)),
            glanceWeatherEnabled = obj.optBoolean("glanceWeatherEnabled", d.glanceWeatherEnabled),
            glanceTempUnitFahrenheit = obj.optBoolean("glanceTempUnitFahrenheit", d.glanceTempUnitFahrenheit),
            atAGlanceTextTone = AtAGlanceTextTone.fromStorageValue(obj.optString("atAGlanceTextTone", d.atAGlanceTextTone.storageValue)),
            greetingEnabled = obj.optBoolean("greetingEnabled", d.greetingEnabled),
            greetingUserName = obj.optString("greetingUserName", d.greetingUserName),
            greetingAsDefaultFirst = obj.optBoolean("greetingAsDefaultFirst", d.greetingAsDefaultFirst),
            showTimeInAtAGlance = obj.optBoolean("showTimeInAtAGlance", d.showTimeInAtAGlance),
            weatherManualCity = obj.optString("weatherManualCity", d.weatherManualCity),
            weatherLat = obj.optDouble("weatherLat", d.weatherLat),
            weatherLon = obj.optDouble("weatherLon", d.weatherLon),
            weatherHasCoords = obj.optBoolean("weatherHasCoords", d.weatherHasCoords),
            glanceMusicEnabled = obj.optBoolean("glanceMusicEnabled", d.glanceMusicEnabled),
            glanceDeliveryEnabled = obj.optBoolean("glanceDeliveryEnabled", d.glanceDeliveryEnabled),
            deliverySwiggyEnabled = obj.optBoolean("deliverySwiggyEnabled", d.deliverySwiggyEnabled),
            deliveryZomatoEnabled = obj.optBoolean("deliveryZomatoEnabled", d.deliveryZomatoEnabled),
            deliveryBlinkitEnabled = obj.optBoolean("deliveryBlinkitEnabled", d.deliveryBlinkitEnabled),
            deliveryZeptoEnabled = obj.optBoolean("deliveryZeptoEnabled", d.deliveryZeptoEnabled),
            deliveryUberEnabled = obj.optBoolean("deliveryUberEnabled", d.deliveryUberEnabled),
            glanceMapsEnabled = obj.optBoolean("glanceMapsEnabled", d.glanceMapsEnabled),
            glanceTorchEnabled = obj.optBoolean("glanceTorchEnabled", d.glanceTorchEnabled),
            glanceCalendarEnabled = obj.optBoolean("glanceCalendarEnabled", d.glanceCalendarEnabled),
            calendarLookaheadHours = obj.optInt("calendarLookaheadHours", d.calendarLookaheadHours),
            glanceAlarmEnabled = obj.optBoolean("glanceAlarmEnabled", d.glanceAlarmEnabled),
            alarmShowWindowHours = obj.optInt("alarmShowWindowHours", d.alarmShowWindowHours),
            glanceBatteryEnabled = obj.optBoolean("glanceBatteryEnabled", d.glanceBatteryEnabled),
            lowBatteryThreshold = obj.optInt("lowBatteryThreshold", d.lowBatteryThreshold).coerceIn(10, 30),
            showChargingCard = obj.optBoolean("showChargingCard", d.showChargingCard),
            hydrationEnabled = obj.optBoolean("hydrationEnabled", d.hydrationEnabled),
            hydrationDailyGoalMl = obj.optInt("hydrationDailyGoalMl", d.hydrationDailyGoalMl).coerceIn(1000, 4500),
            hydrationGlassSizeMl = obj.optInt("hydrationGlassSizeMl", d.hydrationGlassSizeMl),
            hydrationIntervalMinutes = obj.optInt("hydrationIntervalMinutes", d.hydrationIntervalMinutes),
            hydrationStartHour = obj.optInt("hydrationStartHour", d.hydrationStartHour).coerceIn(0, 23),
            hydrationEndHour = obj.optInt("hydrationEndHour", d.hydrationEndHour).coerceIn(0, 23),
            hydrationAlwaysShowCard = obj.optBoolean("hydrationAlwaysShowCard", d.hydrationAlwaysShowCard)
        )
    }

    private fun decodeStringSet(array: JSONArray?): Set<String> {
        if (array == null || array.length() == 0) return emptySet()
        val result = LinkedHashSet<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i, "").trim()
            if (value.isNotEmpty()) {
                result.add(value)
            }
        }
        return result
    }

    private fun loadInstalledPackages(): Set<String> {
        val pm = appContext.packageManager
        val list = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())
        return list.map { it.packageName }.toSet()
    }

    private fun resolveAppVersionName(): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
            info.versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    companion object {
        const val SCHEMA_VERSION = 1
        private const val KEY_SCHEMA_VERSION = "schemaVersion"
        private const val KEY_EXPORTED_AT = "exportedAt"
        private const val KEY_APP_VERSION = "appVersion"
        private const val KEY_DEMO_MODE_INCLUDED = "demoModeIncluded"
        private const val KEY_WIDGET_NOTE = "widgetNote"
        private const val KEY_SETTINGS = "settings"
        private const val KEY_ITEMS = "items"
        private const val KEY_WIDGET_PLACEHOLDERS = "widgetPlaceholders"

        fun suggestedFileName(nowMillis: Long = System.currentTimeMillis()): String {
            val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
            return "glide_launcher_backup_$dateTag.json"
        }

        fun formatTimestamp(timestampMillis: Long): String {
            if (timestampMillis <= 0L) return "Never backed up"
            return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMillis))
        }
    }
}
