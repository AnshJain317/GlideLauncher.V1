package com.example.pixelclonelauncher.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.pixelclonelauncher.util.ScreenOffMethod
import com.example.pixelclonelauncher.util.VisualEffectsMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "launcher_preferences"
)

/**
 * Jetpack Preferences DataStore backing launcher customization settings, launch stats,
 * At a Glance weather cache, and Hydration tracker state.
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
            autoOpenKeyboardInDrawer = prefs[KEY_AUTO_OPEN_KEYBOARD_IN_DRAWER] ?: false,
            showSuggestedApps = prefs[KEY_SHOW_SUGGESTED_APPS] ?: true,
            drawerGridColumns = (prefs[KEY_DRAWER_GRID_COLUMNS] ?: 4).coerceIn(4, 5),
            showDrawerSectionHeaders = prefs[KEY_SHOW_DRAWER_SECTION_HEADERS] ?: false,
            hideAppLabels = prefs[KEY_HIDE_APP_LABELS] ?: false,
            hiddenAppComponentKeys = prefs[KEY_HIDDEN_APP_COMPONENT_KEYS] ?: emptySet(),
            showHiddenAppsInSearch = prefs[KEY_SHOW_HIDDEN_APPS_IN_SEARCH] ?: false,
            drawerFolders = decodeDrawerFolders(prefs[KEY_DRAWER_FOLDERS_JSON]),
            searchContactsInDrawer = prefs[KEY_SEARCH_CONTACTS_IN_DRAWER] ?: false,
            stayInDrawerAfterAppLaunch = prefs[KEY_STAY_IN_DRAWER_AFTER_LAUNCH] ?: true,
            launcherFont = prefs[KEY_LAUNCHER_FONT] ?: LauncherFontOption.SYSTEM_DEFAULT.storageValue,
            customFonts = decodeCustomFonts(prefs[KEY_CUSTOM_FONTS_JSON]),
            animationSpeed = AnimationSpeed.fromStorageValue(prefs[KEY_ANIMATION_SPEED]),
            visualEffectsMode = VisualEffectsMode.fromStorageValue(prefs[KEY_VISUAL_EFFECTS_MODE]),
            dockIconCount = (prefs[KEY_DOCK_ICON_COUNT] ?: 5).coerceIn(4, 6),
            showDock = prefs[KEY_SHOW_DOCK] ?: true,
            showDockBackground = prefs[KEY_SHOW_DOCK_BACKGROUND] ?: false,
            dockBackgroundOpacity = (prefs[KEY_DOCK_BACKGROUND_OPACITY] ?: DEFAULT_DOCK_OPACITY)
                .coerceIn(MIN_OPACITY, MAX_OPACITY),
            searchPillShortcut = SearchPillShortcut.fromStorageValue(prefs[KEY_SEARCH_PILL_SHORTCUT]),
            searchBarProvider = SearchBarProvider.fromStorageValue(prefs[KEY_SEARCH_BAR_PROVIDER]),
            swipeableDockPagesEnabled = prefs[KEY_SWIPEABLE_DOCK_PAGES_ENABLED] ?: false,
            dockPageCount = (prefs[KEY_DOCK_PAGE_COUNT] ?: 2).coerceIn(2, 3),
            notificationBadgeStyle = NotificationBadgeStyle.fromStorageValue(prefs[KEY_NOTIFICATION_BADGE_STYLE]),
            showBadgesInAppDrawer = prefs[KEY_SHOW_BADGES_IN_APP_DRAWER] ?: true,
            showNotificationPreviewInPopup = prefs[KEY_SHOW_NOTIFICATION_PREVIEW_IN_POPUP] ?: true,
            themedIconsEnabled = prefs[KEY_THEMED_ICONS_ENABLED] ?: false,
            themedIconsInAppDrawer = prefs[KEY_THEMED_ICONS_IN_APP_DRAWER] ?: false,
            themedIconFallbackEnabled = prefs[KEY_THEMED_ICON_FALLBACK_ENABLED] ?: true,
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
            widgetCornerRadiusDp = (prefs[KEY_WIDGET_CORNER_RADIUS_DP] ?: 20).coerceIn(0, 40),
            widgetPaddingDp = (prefs[KEY_WIDGET_PADDING_DP] ?: 4).coerceIn(0, 12),
            hapticFeedbackEnabled = prefs[KEY_HAPTIC_FEEDBACK_ENABLED] ?: true,
            statusBarIconTint = prefs[KEY_STATUS_BAR_ICON_TINT] ?: "Auto",
            swipeDownGesture = SwipeDownGesture.fromStorageValue(prefs[KEY_SWIPE_DOWN_GESTURE]),
            doubleTapGesture = DoubleTapGesture.fromStorageValue(prefs[KEY_DOUBLE_TAP_GESTURE]),
            screenOffMethod = ScreenOffMethod.fromStorageValue(prefs[KEY_SCREEN_OFF_METHOD]),
            glanceWeatherEnabled = prefs[KEY_GLANCE_WEATHER_ENABLED] ?: true,
            glanceTempUnitFahrenheit = prefs[KEY_GLANCE_TEMP_UNIT_F] ?: false,
            atAGlanceTextTone = AtAGlanceTextTone.fromStorageValue(prefs[KEY_AT_A_GLANCE_TEXT_TONE]),
            greetingEnabled = prefs[KEY_GREETING_ENABLED] ?: true,
            greetingUserName = prefs[KEY_GREETING_USER_NAME] ?: "",
            greetingAsDefaultFirst = prefs[KEY_GREETING_AS_DEFAULT_FIRST] ?: false,
            showTimeInAtAGlance = prefs[KEY_SHOW_TIME_IN_AT_A_GLANCE] ?: true,
            weatherManualCity = prefs[KEY_WEATHER_MANUAL_CITY] ?: "",
            weatherLat = prefs[KEY_WEATHER_LAT] ?: 0.0,
            weatherLon = prefs[KEY_WEATHER_LON] ?: 0.0,
            weatherHasCoords = prefs[KEY_WEATHER_HAS_COORDS] ?: false,
            weatherCachedTempC = prefs[KEY_WEATHER_CACHED_TEMP_C] ?: Double.NaN,
            weatherCachedHighC = prefs[KEY_WEATHER_CACHED_HIGH_C] ?: Double.NaN,
            weatherCachedLowC = prefs[KEY_WEATHER_CACHED_LOW_C] ?: Double.NaN,
            weatherCachedCode = prefs[KEY_WEATHER_CACHED_CODE] ?: -1,
            weatherCachedIsDay = prefs[KEY_WEATHER_CACHED_IS_DAY] ?: true,
            weatherCachedCity = prefs[KEY_WEATHER_CACHED_CITY] ?: "",
            weatherLastUpdatedMillis = prefs[KEY_WEATHER_LAST_UPDATED_MS] ?: 0L,
            glanceMusicEnabled = prefs[KEY_GLANCE_MUSIC_ENABLED] ?: true,
            glanceDeliveryEnabled = prefs[KEY_GLANCE_DELIVERY_ENABLED] ?: true,
            deliverySwiggyEnabled = prefs[KEY_DELIVERY_SWIGGY_ENABLED] ?: true,
            deliveryZomatoEnabled = prefs[KEY_DELIVERY_ZOMATO_ENABLED] ?: true,
            deliveryBlinkitEnabled = prefs[KEY_DELIVERY_BLINKIT_ENABLED] ?: true,
            deliveryZeptoEnabled = prefs[KEY_DELIVERY_ZEPTO_ENABLED] ?: true,
            deliveryUberEnabled = prefs[KEY_DELIVERY_UBER_ENABLED] ?: true,
            glanceMapsEnabled = prefs[KEY_GLANCE_MAPS_ENABLED] ?: true,
            glanceTorchEnabled = prefs[KEY_GLANCE_TORCH_ENABLED] ?: true,
            glanceCalendarEnabled = prefs[KEY_GLANCE_CALENDAR_ENABLED] ?: true,
            calendarLookaheadHours = prefs[KEY_CALENDAR_LOOKAHEAD_HOURS] ?: 2,
            glanceAlarmEnabled = prefs[KEY_GLANCE_ALARM_ENABLED] ?: true,
            alarmShowWindowHours = prefs[KEY_ALARM_SHOW_WINDOW_HOURS] ?: 24,
            glanceBatteryEnabled = prefs[KEY_GLANCE_BATTERY_ENABLED] ?: true,
            lowBatteryThreshold = (prefs[KEY_LOW_BATTERY_THRESHOLD] ?: 20).coerceIn(10, 30),
            showChargingCard = prefs[KEY_SHOW_CHARGING_CARD] ?: true,
            hydrationEnabled = prefs[KEY_HYDRATION_ENABLED] ?: true,
            hydrationDailyGoalMl = (prefs[KEY_HYDRATION_DAILY_GOAL_ML] ?: 2500).coerceIn(1000, 4500),
            hydrationGlassSizeMl = prefs[KEY_HYDRATION_GLASS_SIZE_ML] ?: 250,
            hydrationIntervalMinutes = prefs[KEY_HYDRATION_INTERVAL_MIN] ?: 60,
            hydrationStartHour = (prefs[KEY_HYDRATION_START_HOUR] ?: 8).coerceIn(0, 23),
            hydrationEndHour = (prefs[KEY_HYDRATION_END_HOUR] ?: 22).coerceIn(0, 23),
            hydrationAlwaysShowCard = prefs[KEY_HYDRATION_ALWAYS_SHOW] ?: true,
            hydrationTodayConsumedMl = (prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] ?: 0).coerceAtLeast(0),
            hydrationLastDrinkMillis = prefs[KEY_HYDRATION_LAST_DRINK_MS] ?: 0L,
            hydrationAnchorMillis = prefs[KEY_HYDRATION_ANCHOR_MS] ?: 0L,
            hydrationSnoozeUntilMillis = prefs[KEY_HYDRATION_SNOOZE_UNTIL_MS] ?: 0L,
            hydrationLastResetDate = prefs[KEY_HYDRATION_LAST_RESET_DATE] ?: "",
            lastBackupTimestampMillis = prefs[KEY_LAST_BACKUP_TIMESTAMP_MS] ?: 0L,
            hasPromptedDefaultHome = prefs[KEY_HAS_PROMPTED_DEFAULT_HOME] ?: false,
            hasCompletedPermissionSetup = prefs[KEY_HAS_COMPLETED_PERMISSION_SETUP] ?: false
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

    suspend fun setAutoOpenKeyboardInDrawer(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_OPEN_KEYBOARD_IN_DRAWER] = enabled }
    }

    suspend fun setShowSuggestedApps(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_SUGGESTED_APPS] = show }
    }

    suspend fun setDrawerGridColumns(columns: Int) {
        dataStore.edit { it[KEY_DRAWER_GRID_COLUMNS] = columns.coerceIn(4, 5) }
    }

    suspend fun setShowDrawerSectionHeaders(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_DRAWER_SECTION_HEADERS] = show }
    }

    suspend fun setHideAppLabels(hide: Boolean) {
        dataStore.edit { it[KEY_HIDE_APP_LABELS] = hide }
    }

    suspend fun setHiddenAppComponentKeys(keys: Set<String>) {
        dataStore.edit { it[KEY_HIDDEN_APP_COMPONENT_KEYS] = keys }
    }

    suspend fun setShowHiddenAppsInSearch(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_HIDDEN_APPS_IN_SEARCH] = show }
    }

    suspend fun setDrawerFolders(folders: List<DrawerFolder>) {
        dataStore.edit { it[KEY_DRAWER_FOLDERS_JSON] = encodeDrawerFolders(folders) }
    }

    suspend fun setSearchContactsInDrawer(enabled: Boolean) {
        dataStore.edit { it[KEY_SEARCH_CONTACTS_IN_DRAWER] = enabled }
    }

    suspend fun setStayInDrawerAfterAppLaunch(stay: Boolean) {
        dataStore.edit { it[KEY_STAY_IN_DRAWER_AFTER_LAUNCH] = stay }
    }

    suspend fun setLauncherFont(fontKey: String) {
        dataStore.edit { it[KEY_LAUNCHER_FONT] = fontKey }
    }

    suspend fun setCustomFonts(fonts: List<CustomFontEntry>) {
        dataStore.edit { it[KEY_CUSTOM_FONTS_JSON] = encodeCustomFonts(fonts) }
    }

    suspend fun setAnimationSpeed(speed: AnimationSpeed) {
        dataStore.edit { it[KEY_ANIMATION_SPEED] = speed.storageValue }
    }

    suspend fun setVisualEffectsMode(mode: VisualEffectsMode) {
        dataStore.edit { it[KEY_VISUAL_EFFECTS_MODE] = mode.storageValue }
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

    suspend fun setSearchBarProvider(provider: SearchBarProvider) {
        dataStore.edit { it[KEY_SEARCH_BAR_PROVIDER] = provider.storageValue }
    }

    suspend fun setSwipeableDockPagesEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SWIPEABLE_DOCK_PAGES_ENABLED] = enabled }
    }

    suspend fun setDockPageCount(count: Int) {
        dataStore.edit { it[KEY_DOCK_PAGE_COUNT] = count.coerceIn(2, 3) }
    }

    // Notification Badges (M4B)
    suspend fun setNotificationBadgeStyle(style: NotificationBadgeStyle) {
        dataStore.edit { it[KEY_NOTIFICATION_BADGE_STYLE] = style.storageValue }
    }

    suspend fun setShowBadgesInAppDrawer(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_BADGES_IN_APP_DRAWER] = show }
    }

    suspend fun setShowNotificationPreviewInPopup(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_NOTIFICATION_PREVIEW_IN_POPUP] = show }
    }

    // Material You Themed Icons (M4B)
    suspend fun setThemedIconsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_THEMED_ICONS_ENABLED] = enabled }
    }

    suspend fun setThemedIconsInAppDrawer(enabled: Boolean) {
        dataStore.edit { it[KEY_THEMED_ICONS_IN_APP_DRAWER] = enabled }
    }

    suspend fun setThemedIconFallbackEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_THEMED_ICON_FALLBACK_ENABLED] = enabled }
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

    // Widgets
    suspend fun setWidgetCornerRadiusDp(radiusDp: Int) {
        dataStore.edit { it[KEY_WIDGET_CORNER_RADIUS_DP] = radiusDp.coerceIn(0, 40) }
    }

    suspend fun setWidgetPaddingDp(paddingDp: Int) {
        dataStore.edit { it[KEY_WIDGET_PADDING_DP] = paddingDp.coerceIn(0, 12) }
    }

    // Gestures
    suspend fun setSwipeDownGesture(gesture: SwipeDownGesture) {
        dataStore.edit { it[KEY_SWIPE_DOWN_GESTURE] = gesture.storageValue }
    }

    suspend fun setDoubleTapGesture(gesture: DoubleTapGesture) {
        dataStore.edit { it[KEY_DOUBLE_TAP_GESTURE] = gesture.storageValue }
    }

    suspend fun setScreenOffMethod(method: ScreenOffMethod) {
        dataStore.edit { it[KEY_SCREEN_OFF_METHOD] = method.storageValue }
    }

    // At a Glance & Weather
    suspend fun setGlanceWeatherEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_WEATHER_ENABLED] = enabled }
    }

    suspend fun setGlanceTempUnitFahrenheit(useFahrenheit: Boolean) {
        dataStore.edit { it[KEY_GLANCE_TEMP_UNIT_F] = useFahrenheit }
    }

    suspend fun setAtAGlanceTextTone(tone: AtAGlanceTextTone) {
        dataStore.edit { it[KEY_AT_A_GLANCE_TEXT_TONE] = tone.storageValue }
    }

    suspend fun setGreetingEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GREETING_ENABLED] = enabled }
    }

    suspend fun setGreetingUserName(name: String) {
        dataStore.edit { it[KEY_GREETING_USER_NAME] = name.trim() }
    }

    suspend fun setGreetingAsDefaultFirst(asFirst: Boolean) {
        dataStore.edit { it[KEY_GREETING_AS_DEFAULT_FIRST] = asFirst }
    }

    suspend fun setShowTimeInAtAGlance(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_TIME_IN_AT_A_GLANCE] = show }
    }

    suspend fun saveWeatherManualLocation(city: String, lat: Double, lon: Double) {
        dataStore.edit {
            it[KEY_WEATHER_MANUAL_CITY] = city
            it[KEY_WEATHER_LAT] = lat
            it[KEY_WEATHER_LON] = lon
            it[KEY_WEATHER_HAS_COORDS] = true
        }
    }

    suspend fun clearWeatherManualCity() {
        dataStore.edit {
            it[KEY_WEATHER_MANUAL_CITY] = ""
            it[KEY_WEATHER_HAS_COORDS] = false
        }
    }

    suspend fun saveWeatherCache(
        city: String,
        lat: Double,
        lon: Double,
        tempC: Double,
        highC: Double,
        lowC: Double,
        weatherCode: Int,
        isDay: Boolean,
        updatedMillis: Long
    ) {
        dataStore.edit {
            it[KEY_WEATHER_CACHED_CITY] = city
            it[KEY_WEATHER_LAT] = lat
            it[KEY_WEATHER_LON] = lon
            it[KEY_WEATHER_HAS_COORDS] = true
            it[KEY_WEATHER_CACHED_TEMP_C] = tempC
            it[KEY_WEATHER_CACHED_HIGH_C] = highC
            it[KEY_WEATHER_CACHED_LOW_C] = lowC
            it[KEY_WEATHER_CACHED_CODE] = weatherCode
            it[KEY_WEATHER_CACHED_IS_DAY] = isDay
            it[KEY_WEATHER_LAST_UPDATED_MS] = updatedMillis
        }
    }

    suspend fun setGlanceMusicEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_MUSIC_ENABLED] = enabled }
    }

    suspend fun setGlanceDeliveryEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_DELIVERY_ENABLED] = enabled }
    }

    suspend fun setDeliverySwiggyEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DELIVERY_SWIGGY_ENABLED] = enabled }
    }

    suspend fun setDeliveryZomatoEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DELIVERY_ZOMATO_ENABLED] = enabled }
    }

    suspend fun setDeliveryBlinkitEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DELIVERY_BLINKIT_ENABLED] = enabled }
    }

    suspend fun setDeliveryZeptoEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DELIVERY_ZEPTO_ENABLED] = enabled }
    }

    suspend fun setDeliveryUberEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DELIVERY_UBER_ENABLED] = enabled }
    }

    suspend fun setGlanceMapsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_MAPS_ENABLED] = enabled }
    }

    suspend fun setGlanceTorchEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_TORCH_ENABLED] = enabled }
    }

    suspend fun setGlanceCalendarEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_CALENDAR_ENABLED] = enabled }
    }

    suspend fun setCalendarLookaheadHours(hours: Int) {
        dataStore.edit { it[KEY_CALENDAR_LOOKAHEAD_HOURS] = hours }
    }

    suspend fun setGlanceAlarmEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_ALARM_ENABLED] = enabled }
    }

    suspend fun setAlarmShowWindowHours(hours: Int) {
        dataStore.edit { it[KEY_ALARM_SHOW_WINDOW_HOURS] = hours }
    }

    suspend fun setGlanceBatteryEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLANCE_BATTERY_ENABLED] = enabled }
    }

    suspend fun setLowBatteryThreshold(percent: Int) {
        dataStore.edit { it[KEY_LOW_BATTERY_THRESHOLD] = percent.coerceIn(10, 30) }
    }

    suspend fun setShowChargingCard(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_CHARGING_CARD] = show }
    }

    // Hydration
    suspend fun setHydrationEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HYDRATION_ENABLED] = enabled }
    }

    suspend fun setHydrationDailyGoalMl(goalMl: Int) {
        dataStore.edit { it[KEY_HYDRATION_DAILY_GOAL_ML] = goalMl.coerceIn(1000, 4500) }
    }

    suspend fun setHydrationGlassSizeMl(sizeMl: Int) {
        dataStore.edit { it[KEY_HYDRATION_GLASS_SIZE_ML] = sizeMl }
    }

    suspend fun setHydrationIntervalMinutes(minutes: Int) {
        dataStore.edit { it[KEY_HYDRATION_INTERVAL_MIN] = minutes }
    }

    suspend fun setHydrationStartHour(hour: Int) {
        dataStore.edit { it[KEY_HYDRATION_START_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setHydrationEndHour(hour: Int) {
        dataStore.edit { it[KEY_HYDRATION_END_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setHydrationAlwaysShowCard(alwaysShow: Boolean) {
        dataStore.edit { it[KEY_HYDRATION_ALWAYS_SHOW] = alwaysShow }
    }

    suspend fun logHydrationGlass(todayDate: String, nowMillis: Long) {
        dataStore.edit { prefs ->
            val storedDate = prefs[KEY_HYDRATION_LAST_RESET_DATE] ?: ""
            val glassSize = prefs[KEY_HYDRATION_GLASS_SIZE_ML] ?: 250
            val baseConsumed = if (storedDate == todayDate) {
                prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] ?: 0
            } else {
                0
            }
            prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] = baseConsumed + glassSize
            prefs[KEY_HYDRATION_LAST_DRINK_MS] = nowMillis
            prefs[KEY_HYDRATION_SNOOZE_UNTIL_MS] = 0L
            prefs[KEY_HYDRATION_LAST_RESET_DATE] = todayDate
        }
    }

    suspend fun snoozeHydration(todayDate: String, snoozeUntilMillis: Long) {
        dataStore.edit { prefs ->
            val storedDate = prefs[KEY_HYDRATION_LAST_RESET_DATE] ?: ""
            if (storedDate != todayDate) {
                prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] = 0
                prefs[KEY_HYDRATION_LAST_RESET_DATE] = todayDate
            }
            prefs[KEY_HYDRATION_SNOOZE_UNTIL_MS] = snoozeUntilMillis
        }
    }

    suspend fun undoHydrationGlass(todayDate: String) {
        dataStore.edit { prefs ->
            val storedDate = prefs[KEY_HYDRATION_LAST_RESET_DATE] ?: ""
            val glassSize = prefs[KEY_HYDRATION_GLASS_SIZE_ML] ?: 250
            val current = if (storedDate == todayDate) {
                prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] ?: 0
            } else {
                0
            }
            prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] = (current - glassSize).coerceAtLeast(0)
            prefs[KEY_HYDRATION_LAST_RESET_DATE] = todayDate
        }
    }

    suspend fun resetHydrationToday(todayDate: String, nowMillis: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] = 0
            prefs[KEY_HYDRATION_LAST_DRINK_MS] = 0L
            prefs[KEY_HYDRATION_ANCHOR_MS] = nowMillis
            prefs[KEY_HYDRATION_SNOOZE_UNTIL_MS] = 0L
            prefs[KEY_HYDRATION_LAST_RESET_DATE] = todayDate
        }
    }

    suspend fun checkHydrationDateRollover(todayDate: String, nowMillis: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            val storedDate = prefs[KEY_HYDRATION_LAST_RESET_DATE] ?: ""
            if (storedDate != todayDate) {
                prefs[KEY_HYDRATION_TODAY_CONSUMED_ML] = 0
                prefs[KEY_HYDRATION_LAST_DRINK_MS] = 0L
                prefs[KEY_HYDRATION_ANCHOR_MS] = nowMillis
                prefs[KEY_HYDRATION_SNOOZE_UNTIL_MS] = 0L
                prefs[KEY_HYDRATION_LAST_RESET_DATE] = todayDate
            } else if ((prefs[KEY_HYDRATION_ANCHOR_MS] ?: 0L) == 0L) {
                prefs[KEY_HYDRATION_ANCHOR_MS] = nowMillis
            }
        }
    }

    suspend fun setLastBackupTimestampMillis(timestampMillis: Long) {
        dataStore.edit { it[KEY_LAST_BACKUP_TIMESTAMP_MS] = timestampMillis }
    }

    suspend fun setHasPromptedDefaultHome(prompted: Boolean) {
        dataStore.edit { it[KEY_HAS_PROMPTED_DEFAULT_HOME] = prompted }
    }

    suspend fun setHasCompletedPermissionSetup(completed: Boolean) {
        dataStore.edit { it[KEY_HAS_COMPLETED_PERMISSION_SETUP] = completed }
    }

    /**
     * Atomically applies all restored [LauncherSettings] preferences while preserving local
     * [KEY_LAST_BACKUP_TIMESTAMP_MS] and leaving ephemeral weather/demo flags clean.
     */
    suspend fun restoreSettings(settings: LauncherSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_ENABLE_BACKGROUND_BLUR] = settings.enableBackgroundBlur
            prefs[KEY_DRAWER_BLUR_RADIUS_PX] = settings.drawerBlurRadiusPx.coerceIn(MIN_BLUR_RADIUS_PX, MAX_BLUR_RADIUS_PX)
            prefs[KEY_DRAWER_SHEET_OPACITY] = settings.drawerSheetOpacity.coerceIn(MIN_OPACITY, MAX_OPACITY)
            prefs[KEY_SHOW_DRAWER_SEARCH_BAR] = settings.showDrawerSearchBar
            prefs[KEY_AUTO_OPEN_KEYBOARD_IN_DRAWER] = settings.autoOpenKeyboardInDrawer
            prefs[KEY_SHOW_SUGGESTED_APPS] = settings.showSuggestedApps
            prefs[KEY_DRAWER_GRID_COLUMNS] = settings.drawerGridColumns.coerceIn(4, 5)
            prefs[KEY_SHOW_DRAWER_SECTION_HEADERS] = settings.showDrawerSectionHeaders
            prefs[KEY_HIDE_APP_LABELS] = settings.hideAppLabels
            prefs[KEY_HIDDEN_APP_COMPONENT_KEYS] = settings.hiddenAppComponentKeys
            prefs[KEY_SHOW_HIDDEN_APPS_IN_SEARCH] = settings.showHiddenAppsInSearch
            prefs[KEY_DRAWER_FOLDERS_JSON] = encodeDrawerFolders(settings.drawerFolders)
            prefs[KEY_SEARCH_CONTACTS_IN_DRAWER] = settings.searchContactsInDrawer
            prefs[KEY_STAY_IN_DRAWER_AFTER_LAUNCH] = settings.stayInDrawerAfterAppLaunch
            prefs[KEY_LAUNCHER_FONT] = LauncherFontOption.sanitizeForBackup(settings.launcherFont)
            prefs[KEY_ANIMATION_SPEED] = settings.animationSpeed.storageValue
            prefs[KEY_VISUAL_EFFECTS_MODE] = settings.visualEffectsMode.storageValue
            prefs[KEY_SHOW_DOCK] = settings.showDock
            prefs[KEY_DOCK_ICON_COUNT] = settings.dockIconCount.coerceIn(4, 6)
            prefs[KEY_SHOW_DOCK_BACKGROUND] = settings.showDockBackground
            prefs[KEY_DOCK_BACKGROUND_OPACITY] = settings.dockBackgroundOpacity.coerceIn(MIN_OPACITY, MAX_OPACITY)
            prefs[KEY_SEARCH_PILL_SHORTCUT] = settings.searchPillShortcut.storageValue
            prefs[KEY_SEARCH_BAR_PROVIDER] = settings.searchBarProvider.storageValue
            prefs[KEY_SWIPEABLE_DOCK_PAGES_ENABLED] = settings.swipeableDockPagesEnabled
            prefs[KEY_DOCK_PAGE_COUNT] = settings.dockPageCount.coerceIn(2, 3)
            prefs[KEY_NOTIFICATION_BADGE_STYLE] = settings.notificationBadgeStyle.storageValue
            prefs[KEY_SHOW_BADGES_IN_APP_DRAWER] = settings.showBadgesInAppDrawer
            prefs[KEY_SHOW_NOTIFICATION_PREVIEW_IN_POPUP] = settings.showNotificationPreviewInPopup
            prefs[KEY_THEMED_ICONS_ENABLED] = settings.themedIconsEnabled
            prefs[KEY_THEMED_ICONS_IN_APP_DRAWER] = settings.themedIconsInAppDrawer
            prefs[KEY_THEMED_ICON_FALLBACK_ENABLED] = settings.themedIconFallbackEnabled
            prefs[KEY_HAPTIC_FEEDBACK_ENABLED] = settings.hapticFeedbackEnabled
            prefs[KEY_STATUS_BAR_ICON_TINT] = settings.statusBarIconTint
            prefs[KEY_SHOW_AT_A_GLANCE] = settings.showAtAGlance
            prefs[KEY_HIDE_HOME_APP_LABELS] = settings.hideHomeAppLabels
            prefs[KEY_HOME_GRID_COLUMNS] = settings.homeGridColumns.coerceIn(4, 5)
            prefs[KEY_HOME_GRID_ROWS] = settings.homeGridRows.coerceIn(4, 7)
            prefs[KEY_ICON_SIZE_SCALE] = settings.iconSizeScale.coerceIn(0.8f, 1.25f)
            prefs[KEY_LABEL_FONT_SCALE] = settings.labelFontScale.coerceIn(0.8f, 1.2f)
            prefs[KEY_LOCK_DESKTOP_LAYOUT] = settings.lockDesktopLayout
            prefs[KEY_FOLDER_SHAPE] = settings.folderShape
            prefs[KEY_FOLDER_INNER_GRID] = settings.folderInnerGrid
            prefs[KEY_FOLDER_BLUR_ENABLED] = settings.folderBlurEnabled
            prefs[KEY_DEFAULT_COVER_MODE_HINT] = settings.defaultCoverModeHint
            prefs[KEY_WIDGET_CORNER_RADIUS_DP] = settings.widgetCornerRadiusDp.coerceIn(0, 40)
            prefs[KEY_WIDGET_PADDING_DP] = settings.widgetPaddingDp.coerceIn(0, 12)
            prefs[KEY_SWIPE_DOWN_GESTURE] = settings.swipeDownGesture.storageValue
            prefs[KEY_DOUBLE_TAP_GESTURE] = settings.doubleTapGesture.storageValue
            prefs[KEY_SCREEN_OFF_METHOD] = settings.screenOffMethod.storageValue
            prefs[KEY_GLANCE_WEATHER_ENABLED] = settings.glanceWeatherEnabled
            prefs[KEY_GLANCE_TEMP_UNIT_F] = settings.glanceTempUnitFahrenheit
            prefs[KEY_AT_A_GLANCE_TEXT_TONE] = settings.atAGlanceTextTone.storageValue
            prefs[KEY_GREETING_ENABLED] = settings.greetingEnabled
            prefs[KEY_GREETING_USER_NAME] = settings.greetingUserName.trim()
            prefs[KEY_GREETING_AS_DEFAULT_FIRST] = settings.greetingAsDefaultFirst
            prefs[KEY_SHOW_TIME_IN_AT_A_GLANCE] = settings.showTimeInAtAGlance
            prefs[KEY_WEATHER_MANUAL_CITY] = settings.weatherManualCity
            prefs[KEY_WEATHER_LAT] = settings.weatherLat
            prefs[KEY_WEATHER_LON] = settings.weatherLon
            prefs[KEY_WEATHER_HAS_COORDS] = settings.weatherHasCoords
            prefs[KEY_GLANCE_MUSIC_ENABLED] = settings.glanceMusicEnabled
            prefs[KEY_GLANCE_DELIVERY_ENABLED] = settings.glanceDeliveryEnabled
            prefs[KEY_DELIVERY_SWIGGY_ENABLED] = settings.deliverySwiggyEnabled
            prefs[KEY_DELIVERY_ZOMATO_ENABLED] = settings.deliveryZomatoEnabled
            prefs[KEY_DELIVERY_BLINKIT_ENABLED] = settings.deliveryBlinkitEnabled
            prefs[KEY_DELIVERY_ZEPTO_ENABLED] = settings.deliveryZeptoEnabled
            prefs[KEY_DELIVERY_UBER_ENABLED] = settings.deliveryUberEnabled
            prefs[KEY_GLANCE_MAPS_ENABLED] = settings.glanceMapsEnabled
            prefs[KEY_GLANCE_TORCH_ENABLED] = settings.glanceTorchEnabled
            prefs[KEY_GLANCE_CALENDAR_ENABLED] = settings.glanceCalendarEnabled
            prefs[KEY_CALENDAR_LOOKAHEAD_HOURS] = settings.calendarLookaheadHours
            prefs[KEY_GLANCE_ALARM_ENABLED] = settings.glanceAlarmEnabled
            prefs[KEY_ALARM_SHOW_WINDOW_HOURS] = settings.alarmShowWindowHours
            prefs[KEY_GLANCE_BATTERY_ENABLED] = settings.glanceBatteryEnabled
            prefs[KEY_LOW_BATTERY_THRESHOLD] = settings.lowBatteryThreshold.coerceIn(10, 30)
            prefs[KEY_SHOW_CHARGING_CARD] = settings.showChargingCard
            prefs[KEY_HYDRATION_ENABLED] = settings.hydrationEnabled
            prefs[KEY_HYDRATION_DAILY_GOAL_ML] = settings.hydrationDailyGoalMl.coerceIn(1000, 4500)
            prefs[KEY_HYDRATION_GLASS_SIZE_ML] = settings.hydrationGlassSizeMl
            prefs[KEY_HYDRATION_INTERVAL_MIN] = settings.hydrationIntervalMinutes
            prefs[KEY_HYDRATION_START_HOUR] = settings.hydrationStartHour.coerceIn(0, 23)
            prefs[KEY_HYDRATION_END_HOUR] = settings.hydrationEndHour.coerceIn(0, 23)
            prefs[KEY_HYDRATION_ALWAYS_SHOW] = settings.hydrationAlwaysShowCard
        }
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
        private val KEY_AUTO_OPEN_KEYBOARD_IN_DRAWER = booleanPreferencesKey("auto_open_keyboard_in_drawer")
        private val KEY_SHOW_SUGGESTED_APPS = booleanPreferencesKey("show_suggested_apps")
        private val KEY_DRAWER_GRID_COLUMNS = intPreferencesKey("drawer_grid_columns")
        private val KEY_SHOW_DRAWER_SECTION_HEADERS = booleanPreferencesKey("show_drawer_section_headers")
        private val KEY_HIDE_APP_LABELS = booleanPreferencesKey("hide_app_labels")
        private val KEY_HIDDEN_APP_COMPONENT_KEYS = stringSetPreferencesKey("hidden_app_component_keys")
        private val KEY_SHOW_HIDDEN_APPS_IN_SEARCH = booleanPreferencesKey("show_hidden_apps_in_search")
        private val KEY_DRAWER_FOLDERS_JSON = stringPreferencesKey("drawer_folders_json")
        private val KEY_SEARCH_CONTACTS_IN_DRAWER = booleanPreferencesKey("search_contacts_in_drawer")
        private val KEY_STAY_IN_DRAWER_AFTER_LAUNCH = booleanPreferencesKey("stay_in_drawer_after_app_launch")
        private val KEY_LAUNCHER_FONT = stringPreferencesKey("launcher_font")
        private val KEY_CUSTOM_FONTS_JSON = stringPreferencesKey("custom_fonts_json")
        private val KEY_ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        private val KEY_VISUAL_EFFECTS_MODE = stringPreferencesKey("visual_effects_mode")
        private val KEY_DOCK_ICON_COUNT = intPreferencesKey("dock_icon_count")
        private val KEY_SHOW_DOCK = booleanPreferencesKey("show_dock")
        private val KEY_SHOW_DOCK_BACKGROUND = booleanPreferencesKey("show_dock_background")
        private val KEY_DOCK_BACKGROUND_OPACITY = floatPreferencesKey("dock_background_opacity")
        private val KEY_SEARCH_PILL_SHORTCUT = stringPreferencesKey("search_pill_shortcut")
        private val KEY_SEARCH_BAR_PROVIDER = stringPreferencesKey("search_bar_provider")
        private val KEY_SWIPEABLE_DOCK_PAGES_ENABLED = booleanPreferencesKey("swipeable_dock_pages_enabled")
        private val KEY_DOCK_PAGE_COUNT = intPreferencesKey("dock_page_count")
        // Notification Badges (M4B)
        private val KEY_NOTIFICATION_BADGE_STYLE = stringPreferencesKey("notification_badge_style")
        private val KEY_SHOW_BADGES_IN_APP_DRAWER = booleanPreferencesKey("show_badges_in_app_drawer")
        private val KEY_SHOW_NOTIFICATION_PREVIEW_IN_POPUP = booleanPreferencesKey("show_notification_preview_in_popup")
        // Material You Themed Icons (M4B)
        private val KEY_THEMED_ICONS_ENABLED = booleanPreferencesKey("themed_icons_enabled")
        private val KEY_THEMED_ICONS_IN_APP_DRAWER = booleanPreferencesKey("themed_icons_in_app_drawer")
        private val KEY_THEMED_ICON_FALLBACK_ENABLED = booleanPreferencesKey("themed_icon_fallback_enabled")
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
        private val KEY_WIDGET_CORNER_RADIUS_DP = intPreferencesKey("widget_corner_radius_dp")
        private val KEY_WIDGET_PADDING_DP = intPreferencesKey("widget_padding_dp")
        private val KEY_HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        private val KEY_STATUS_BAR_ICON_TINT = stringPreferencesKey("status_bar_icon_tint")
        private val KEY_LAUNCH_STATS_JSON = stringPreferencesKey("app_launch_stats_json")

        // Gestures
        private val KEY_SWIPE_DOWN_GESTURE = stringPreferencesKey("swipe_down_gesture")
        private val KEY_DOUBLE_TAP_GESTURE = stringPreferencesKey("double_tap_gesture")
        private val KEY_SCREEN_OFF_METHOD = stringPreferencesKey("screen_off_method")

        // Glance & Weather
        private val KEY_GLANCE_WEATHER_ENABLED = booleanPreferencesKey("glance_weather_enabled")
        private val KEY_GLANCE_TEMP_UNIT_F = booleanPreferencesKey("glance_temp_unit_f")
        private val KEY_AT_A_GLANCE_TEXT_TONE = stringPreferencesKey("at_a_glance_text_tone")
        private val KEY_GREETING_ENABLED = booleanPreferencesKey("greeting_enabled")
        private val KEY_GREETING_USER_NAME = stringPreferencesKey("greeting_user_name")
        private val KEY_GREETING_AS_DEFAULT_FIRST = booleanPreferencesKey("greeting_as_default_first")
        private val KEY_SHOW_TIME_IN_AT_A_GLANCE = booleanPreferencesKey("show_time_in_at_a_glance")
        private val KEY_WEATHER_MANUAL_CITY = stringPreferencesKey("weather_manual_city")
        private val KEY_WEATHER_LAT = doublePreferencesKey("weather_lat")
        private val KEY_WEATHER_LON = doublePreferencesKey("weather_lon")
        private val KEY_WEATHER_HAS_COORDS = booleanPreferencesKey("weather_has_coords")
        private val KEY_WEATHER_CACHED_TEMP_C = doublePreferencesKey("weather_cached_temp_c")
        private val KEY_WEATHER_CACHED_HIGH_C = doublePreferencesKey("weather_cached_high_c")
        private val KEY_WEATHER_CACHED_LOW_C = doublePreferencesKey("weather_cached_low_c")
        private val KEY_WEATHER_CACHED_CODE = intPreferencesKey("weather_cached_code")
        private val KEY_WEATHER_CACHED_IS_DAY = booleanPreferencesKey("weather_cached_is_day")
        private val KEY_WEATHER_CACHED_CITY = stringPreferencesKey("weather_cached_city")
        private val KEY_WEATHER_LAST_UPDATED_MS = longPreferencesKey("weather_last_updated_ms")
        private val KEY_GLANCE_MUSIC_ENABLED = booleanPreferencesKey("glance_music_enabled")
        private val KEY_GLANCE_DELIVERY_ENABLED = booleanPreferencesKey("glance_delivery_enabled")
        private val KEY_DELIVERY_SWIGGY_ENABLED = booleanPreferencesKey("delivery_swiggy_enabled")
        private val KEY_DELIVERY_ZOMATO_ENABLED = booleanPreferencesKey("delivery_zomato_enabled")
        private val KEY_DELIVERY_BLINKIT_ENABLED = booleanPreferencesKey("delivery_blinkit_enabled")
        private val KEY_DELIVERY_ZEPTO_ENABLED = booleanPreferencesKey("delivery_zepto_enabled")
        private val KEY_DELIVERY_UBER_ENABLED = booleanPreferencesKey("delivery_uber_enabled")
        private val KEY_GLANCE_MAPS_ENABLED = booleanPreferencesKey("glance_maps_enabled")
        private val KEY_GLANCE_TORCH_ENABLED = booleanPreferencesKey("glance_torch_enabled")
        private val KEY_GLANCE_CALENDAR_ENABLED = booleanPreferencesKey("glance_calendar_enabled")
        private val KEY_CALENDAR_LOOKAHEAD_HOURS = intPreferencesKey("calendar_lookahead_hours")
        private val KEY_GLANCE_ALARM_ENABLED = booleanPreferencesKey("glance_alarm_enabled")
        private val KEY_ALARM_SHOW_WINDOW_HOURS = intPreferencesKey("alarm_show_window_hours")
        private val KEY_GLANCE_BATTERY_ENABLED = booleanPreferencesKey("glance_battery_enabled")
        private val KEY_LOW_BATTERY_THRESHOLD = intPreferencesKey("low_battery_threshold")
        private val KEY_SHOW_CHARGING_CARD = booleanPreferencesKey("show_charging_card")

        // Hydration
        private val KEY_HYDRATION_ENABLED = booleanPreferencesKey("hydration_enabled")
        private val KEY_HYDRATION_DAILY_GOAL_ML = intPreferencesKey("hydration_daily_goal_ml")
        private val KEY_HYDRATION_GLASS_SIZE_ML = intPreferencesKey("hydration_glass_size_ml")
        private val KEY_HYDRATION_INTERVAL_MIN = intPreferencesKey("hydration_interval_min")
        private val KEY_HYDRATION_START_HOUR = intPreferencesKey("hydration_start_hour")
        private val KEY_HYDRATION_END_HOUR = intPreferencesKey("hydration_end_hour")
        private val KEY_HYDRATION_ALWAYS_SHOW = booleanPreferencesKey("hydration_always_show")
        private val KEY_HYDRATION_TODAY_CONSUMED_ML = intPreferencesKey("hydration_today_consumed_ml")
        private val KEY_HYDRATION_LAST_DRINK_MS = longPreferencesKey("hydration_last_drink_ms")
        private val KEY_HYDRATION_ANCHOR_MS = longPreferencesKey("hydration_anchor_ms")
        private val KEY_HYDRATION_SNOOZE_UNTIL_MS = longPreferencesKey("hydration_snooze_until_ms")
        private val KEY_HYDRATION_LAST_RESET_DATE = stringPreferencesKey("hydration_last_reset_date")
        private val KEY_LAST_BACKUP_TIMESTAMP_MS = longPreferencesKey("last_backup_timestamp_ms")
        private val KEY_HAS_PROMPTED_DEFAULT_HOME = booleanPreferencesKey("has_prompted_default_home")
        private val KEY_HAS_COMPLETED_PERMISSION_SETUP = booleanPreferencesKey("has_completed_permission_setup")

        private const val FIELD_COUNT = "c"
        private const val FIELD_LAST_LAUNCHED = "t"
        private const val FIELD_FOLDER_ID = "id"
        private const val FIELD_FOLDER_NAME = "name"
        private const val FIELD_FOLDER_APPS = "appComponentKeys"

        fun encodeDrawerFoldersToJsonArray(folders: List<DrawerFolder>): JSONArray {
            val array = JSONArray()
            folders.forEach { folder ->
                val cleanName = folder.name.trim().ifEmpty { "Folder" }
                val appsArray = JSONArray()
                folder.appComponentKeys.distinct().forEach { key ->
                    if (key.isNotBlank()) appsArray.put(key)
                }
                val obj = JSONObject()
                    .put(FIELD_FOLDER_ID, folder.id)
                    .put(FIELD_FOLDER_NAME, cleanName)
                    .put(FIELD_FOLDER_APPS, appsArray)
                array.put(obj)
            }
            return array
        }

        fun encodeDrawerFolders(folders: List<DrawerFolder>): String =
            encodeDrawerFoldersToJsonArray(folders).toString()

        fun decodeDrawerFoldersFromJsonArray(array: JSONArray?): List<DrawerFolder> {
            if (array == null || array.length() == 0) return emptyList()
            val result = mutableListOf<DrawerFolder>()
            val seenIds = HashSet<String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString(FIELD_FOLDER_ID, "").trim()
                if (id.isEmpty() || !seenIds.add(id)) continue
                val name = obj.optString(FIELD_FOLDER_NAME, "Folder").trim().ifEmpty { "Folder" }
                val appsJson = obj.optJSONArray(FIELD_FOLDER_APPS)
                val appKeys = mutableListOf<String>()
                if (appsJson != null) {
                    val seenApps = HashSet<String>()
                    for (j in 0 until appsJson.length()) {
                        val key = appsJson.optString(j, "").trim()
                        if (key.isNotEmpty() && seenApps.add(key)) {
                            appKeys.add(key)
                        }
                    }
                }
                result.add(DrawerFolder(id = id, name = name, appComponentKeys = appKeys))
            }
            return result
        }

        fun decodeDrawerFolders(rawJson: String?): List<DrawerFolder> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return runCatching {
                decodeDrawerFoldersFromJsonArray(JSONArray(rawJson))
            }.getOrDefault(emptyList())
        }

        private const val FIELD_FONT_ID = "id"
        private const val FIELD_FONT_NAME = "displayName"
        private const val FIELD_FONT_FILE = "fileName"

        fun encodeCustomFonts(fonts: List<CustomFontEntry>): String {
            val array = JSONArray()
            fonts.forEach { entry ->
                if (entry.id.isNotBlank() && entry.fileName.isNotBlank()) {
                    array.put(
                        JSONObject()
                            .put(FIELD_FONT_ID, entry.id)
                            .put(FIELD_FONT_NAME, entry.displayName.trim().ifEmpty { "Custom Font" })
                            .put(FIELD_FONT_FILE, entry.fileName)
                    )
                }
            }
            return array.toString()
        }

        fun decodeCustomFonts(rawJson: String?): List<CustomFontEntry> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(rawJson)
                val result = mutableListOf<CustomFontEntry>()
                val seenIds = HashSet<String>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString(FIELD_FONT_ID, "").trim()
                    val fileName = obj.optString(FIELD_FONT_FILE, "").trim()
                    if (id.isEmpty() || fileName.isEmpty() || !seenIds.add(id)) continue
                    val name = obj.optString(FIELD_FONT_NAME, "Custom Font").trim().ifEmpty { "Custom Font" }
                    result.add(CustomFontEntry(id = id, displayName = name, fileName = fileName))
                }
                result
            }.getOrDefault(emptyList())
        }
    }
}
