package com.example.pixelclonelauncher.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.IOException

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "launcher_preferences"
)

/**
 * Jetpack Preferences DataStore backing launcher customization settings and launch stats.
 */
class LauncherPreferencesDataStore(context: Context) {

    private val dataStore: DataStore<Preferences> = context.applicationContext.launcherDataStore

    private val safeData: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    val settings: Flow<LauncherSettings> = safeData.map { prefs ->
        LauncherSettings(
            enableBackgroundBlur = prefs[KEY_ENABLE_BACKGROUND_BLUR] ?: true,
            drawerBlurRadiusPx = (prefs[KEY_DRAWER_BLUR_RADIUS_PX] ?: DEFAULT_BLUR_RADIUS_PX)
                .coerceIn(MIN_BLUR_RADIUS_PX, MAX_BLUR_RADIUS_PX),
            drawerSheetOpacity = (prefs[KEY_DRAWER_SHEET_OPACITY] ?: DEFAULT_DRAWER_OPACITY)
                .coerceIn(MIN_OPACITY, MAX_OPACITY),
            showDrawerSearchBar = prefs[KEY_SHOW_DRAWER_SEARCH_BAR] ?: true,
            showSuggestedApps = prefs[KEY_SHOW_SUGGESTED_APPS] ?: true,
            drawerGridColumns = (prefs[KEY_DRAWER_GRID_COLUMNS] ?: 4).coerceIn(4, 5),
            hideAppLabels = prefs[KEY_HIDE_APP_LABELS] ?: false,
            dockIconCount = (prefs[KEY_DOCK_ICON_COUNT] ?: 5).coerceIn(4, 6),
            showDock = prefs[KEY_SHOW_DOCK] ?: true,
            showDockBackground = prefs[KEY_SHOW_DOCK_BACKGROUND] ?: false,
            dockBackgroundOpacity = (prefs[KEY_DOCK_BACKGROUND_OPACITY] ?: DEFAULT_DOCK_OPACITY)
                .coerceIn(MIN_OPACITY, MAX_OPACITY),
            searchPillShortcut = SearchPillShortcut.fromStorageValue(prefs[KEY_SEARCH_PILL_SHORTCUT]),
            showAtAGlance = prefs[KEY_SHOW_AT_A_GLANCE] ?: true,
            hideHomeAppLabels = prefs[KEY_HIDE_HOME_APP_LABELS] ?: false,
            homeGridColumns = prefs[KEY_HOME_GRID_COLUMNS] ?: 4,
            homeGridRows = prefs[KEY_HOME_GRID_ROWS] ?: 5,
            iconSizeScale = prefs[KEY_ICON_SIZE_SCALE] ?: 1.0f,
            labelFontScale = prefs[KEY_LABEL_FONT_SCALE] ?: 1.0f,
            lockDesktopLayout = prefs[KEY_LOCK_DESKTOP_LAYOUT] ?: false,
            folderShape = prefs[KEY_FOLDER_SHAPE] ?: "Circle",
            folderInnerGrid = prefs[KEY_FOLDER_INNER_GRID] ?: "3x3",
            folderBlurEnabled = prefs[KEY_FOLDER_BLUR_ENABLED] ?: true,
            defaultCoverModeHint = prefs[KEY_DEFAULT_COVER_MODE_HINT] ?: false,
            hapticFeedbackEnabled = prefs[KEY_HAPTIC_FEEDBACK_ENABLED] ?: true,
            statusBarIconTint = prefs[KEY_STATUS_BAR_ICON_TINT] ?: "Auto"
        )
    }

    val launchStats: Flow<Map<String, AppLaunchStat>> = safeData.map { prefs ->
        decodeLaunchStats(prefs[KEY_LAUNCH_STATS_JSON])
    }

    suspend fun setEnableBackgroundBlur(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLE_BACKGROUND_BLUR] = enabled }
    }

    suspend fun setDrawerBlurRadiusPx(radiusPx: Int) {
        dataStore.edit {
            it[KEY_DRAWER_BLUR_RADIUS_PX] = radiusPx.coerceIn(MIN_BLUR_RADIUS_PX, MAX_BLUR_RADIUS_PX)
        }
    }

    suspend fun setDrawerSheetOpacity(opacity: Float) {
        dataStore.edit { it[KEY_DRAWER_SHEET_OPACITY] = opacity.coerceIn(MIN_OPACITY, MAX_OPACITY) }
    }

    suspend fun setShowDrawerSearchBar(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_DRAWER_SEARCH_BAR] = show }
    }

    suspend fun setShowSuggestedApps(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_SUGGESTED_APPS] = show }
    }

    suspend fun setDrawerGridColumns(columns: Int) {
        dataStore.edit { it[KEY_DRAWER_GRID_COLUMNS] = columns.coerceIn(4, 5) }
    }

    suspend fun setHideAppLabels(hide: Boolean) {
        dataStore.edit { it[KEY_HIDE_APP_LABELS] = hide }
    }

    suspend fun setDockIconCount(count: Int) {
        dataStore.edit { it[KEY_DOCK_ICON_COUNT] = count.coerceIn(4, 6) }
    }

    suspend fun setShowDock(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_DOCK] = show }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTIC_FEEDBACK_ENABLED] = enabled }
    }

    suspend fun setStatusBarIconTint(tint: String) {
        dataStore.edit { it[KEY_STATUS_BAR_ICON_TINT] = tint }
    }

    suspend fun setShowDockBackground(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_DOCK_BACKGROUND] = show }
    }

    suspend fun setDockBackgroundOpacity(opacity: Float) {
        dataStore.edit { it[KEY_DOCK_BACKGROUND_OPACITY] = opacity.coerceIn(MIN_OPACITY, MAX_OPACITY) }
    }

    suspend fun setSearchPillShortcut(shortcut: SearchPillShortcut) {
        dataStore.edit { it[KEY_SEARCH_PILL_SHORTCUT] = shortcut.storageValue }
    }

    suspend fun setShowAtAGlance(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_AT_A_GLANCE] = show }
    }

    suspend fun setHideHomeAppLabels(hide: Boolean) {
        dataStore.edit { it[KEY_HIDE_HOME_APP_LABELS] = hide }
    }

    suspend fun setHomeGridColumns(columns: Int) {
        dataStore.edit { it[KEY_HOME_GRID_COLUMNS] = columns }
    }

    suspend fun setHomeGridRows(rows: Int) {
        dataStore.edit { it[KEY_HOME_GRID_ROWS] = rows }
    }

    suspend fun setIconSizeScale(scale: Float) {
        dataStore.edit { it[KEY_ICON_SIZE_SCALE] = scale }
    }

    suspend fun setLabelFontScale(scale: Float) {
        dataStore.edit { it[KEY_LABEL_FONT_SCALE] = scale }
    }

    suspend fun setLockDesktopLayout(lock: Boolean) {
        dataStore.edit { it[KEY_LOCK_DESKTOP_LAYOUT] = lock }
    }

    suspend fun setFolderShape(shape: String) {
        dataStore.edit { it[KEY_FOLDER_SHAPE] = shape }
    }

    suspend fun setFolderInnerGrid(grid: String) {
        dataStore.edit { it[KEY_FOLDER_INNER_GRID] = grid }
    }

    suspend fun setFolderBlurEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_FOLDER_BLUR_ENABLED] = enabled }
    }

    suspend fun setDefaultCoverModeHint(hint: Boolean) {
        dataStore.edit { it[KEY_DEFAULT_COVER_MODE_HINT] = hint }
    }

    suspend fun recordAppLaunch(
        statsKey: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        dataStore.edit { prefs ->
            val current = decodeLaunchStats(prefs[KEY_LAUNCH_STATS_JSON]).toMutableMap()
            val previous = current[statsKey]
            current[statsKey] = AppLaunchStat(
                count = (previous?.count ?: 0) + 1,
                lastLaunchedAtMs = timestampMs
            )
            prefs[KEY_LAUNCH_STATS_JSON] = encodeLaunchStats(current)
        }
    }

    private fun decodeLaunchStats(rawJson: String?): Map<String, AppLaunchStat> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(rawJson)
            val result = LinkedHashMap<String, AppLaunchStat>(root.length())
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                result[key] = AppLaunchStat(
                    count = obj.optInt(FIELD_COUNT, 0),
                    lastLaunchedAtMs = obj.optLong(FIELD_LAST_LAUNCHED, 0L)
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeLaunchStats(stats: Map<String, AppLaunchStat>): String {
        val root = JSONObject()
        stats.forEach { (key, stat) ->
            val entry = JSONObject()
                .put(FIELD_COUNT, stat.count)
                .put(FIELD_LAST_LAUNCHED, stat.lastLaunchedAtMs)
            root.put(key, entry)
        }
        return root.toString()
    }

    companion object {
        const val MIN_OPACITY = 0.0f
        const val MAX_OPACITY = 1.0f
        const val DEFAULT_DRAWER_OPACITY = 0.48f
        const val DEFAULT_DOCK_OPACITY = 0.65f
        const val LOW_OPACITY_CONTRAST_THRESHOLD = 0.35f

        const val MIN_BLUR_RADIUS_PX = 0
        const val MAX_BLUR_RADIUS_PX = 150
        const val MAX_WINDOW_BLUR_RADIUS_PX = 110
        const val DEFAULT_BLUR_RADIUS_PX = 123 // 0.82f * 150f

        private val KEY_ENABLE_BACKGROUND_BLUR = booleanPreferencesKey("enable_background_blur")
        private val KEY_DRAWER_BLUR_RADIUS_PX = intPreferencesKey("drawer_blur_radius_px")
        private val KEY_DRAWER_SHEET_OPACITY = floatPreferencesKey("drawer_sheet_opacity")
        private val KEY_SHOW_DRAWER_SEARCH_BAR = booleanPreferencesKey("show_drawer_search_bar")
        private val KEY_SHOW_SUGGESTED_APPS = booleanPreferencesKey("show_suggested_apps")
        private val KEY_DRAWER_GRID_COLUMNS = intPreferencesKey("drawer_grid_columns")
        private val KEY_HIDE_APP_LABELS = booleanPreferencesKey("hide_app_labels")
        private val KEY_DOCK_ICON_COUNT = intPreferencesKey("dock_icon_count")
        private val KEY_SHOW_DOCK = booleanPreferencesKey("show_dock")
        private val KEY_SHOW_DOCK_BACKGROUND = booleanPreferencesKey("show_dock_background")
        private val KEY_DOCK_BACKGROUND_OPACITY = floatPreferencesKey("dock_background_opacity")
        private val KEY_SEARCH_PILL_SHORTCUT = stringPreferencesKey("search_pill_shortcut")
        private val KEY_SHOW_AT_A_GLANCE = booleanPreferencesKey("show_at_a_glance")
        private val KEY_HIDE_HOME_APP_LABELS = booleanPreferencesKey("hide_home_app_labels")
        private val KEY_HOME_GRID_COLUMNS = intPreferencesKey("home_grid_columns")
        private val KEY_HOME_GRID_ROWS = intPreferencesKey("home_grid_rows")
        private val KEY_ICON_SIZE_SCALE = floatPreferencesKey("icon_size_scale")
        private val KEY_LABEL_FONT_SCALE = floatPreferencesKey("label_font_scale")
        private val KEY_LOCK_DESKTOP_LAYOUT = booleanPreferencesKey("lock_desktop_layout")
        private val KEY_FOLDER_SHAPE = stringPreferencesKey("folder_shape")
        private val KEY_FOLDER_INNER_GRID = stringPreferencesKey("folder_inner_grid")
        private val KEY_FOLDER_BLUR_ENABLED = booleanPreferencesKey("folder_blur_enabled")
        private val KEY_DEFAULT_COVER_MODE_HINT = booleanPreferencesKey("default_cover_mode_hint")
        private val KEY_HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        private val KEY_STATUS_BAR_ICON_TINT = stringPreferencesKey("status_bar_icon_tint")
        private val KEY_LAUNCH_STATS_JSON = stringPreferencesKey("app_launch_stats_json")

        private const val FIELD_COUNT = "c"
        private const val FIELD_LAST_LAUNCHED = "t"
    }
}
