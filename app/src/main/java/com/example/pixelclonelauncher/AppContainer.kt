package com.example.pixelclonelauncher

import android.content.Context
import android.util.TypedValue
import com.example.pixelclonelauncher.data.apps.AppIconCache
import com.example.pixelclonelauncher.data.apps.AppRepository
import com.example.pixelclonelauncher.data.backup.LauncherBackupManager
import com.example.pixelclonelauncher.data.glance.AlarmMonitor
import com.example.pixelclonelauncher.data.glance.BatteryMonitor
import com.example.pixelclonelauncher.data.glance.CalendarMonitor
import com.example.pixelclonelauncher.data.glance.GlanceLiveBridge
import com.example.pixelclonelauncher.data.glance.HydrationManager
import com.example.pixelclonelauncher.data.glance.TorchMonitor
import com.example.pixelclonelauncher.data.glance.WeatherRepository
import com.example.pixelclonelauncher.util.RefreshRateController
import com.example.pixelclonelauncher.data.local.LauncherDatabase
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.search.ShortcutSearchCache
import com.example.pixelclonelauncher.data.search.UniversalSearchProvider
import com.example.pixelclonelauncher.data.widgets.WidgetHostManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.math.roundToInt

/**
 * Manual dependency container keeping Gradle builds fast and architecture cleanly decoupled.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val iconSizePx: Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        64f,
        appContext.resources.displayMetrics
    ).roundToInt().coerceAtLeast(96)

    val iconCache = AppIconCache(
        context = appContext,
        iconSizePx = iconSizePx,
        iconDensityDpi = appContext.resources.displayMetrics.densityDpi
    ).also { sharedCache ->
        GlanceLiveBridge.attachSharedIconCache(sharedCache)
    }

    val refreshRateController by lazy {
        RefreshRateController(appContext)
    }

    val appRepository = AppRepository(
        context = appContext,
        iconCache = iconCache,
        externalScope = applicationScope,
        ownsScope = false
    )

    val preferencesDataStore = LauncherPreferencesDataStore(appContext)

    val database by lazy {
        LauncherDatabase.getDatabase(appContext)
    }

    val workspaceItemDao by lazy {
        database.workspaceItemDao()
    }

    // Milestone 3: At a Glance Reactive Monitors & Managers
    val weatherRepository by lazy {
        WeatherRepository(appContext, preferencesDataStore)
    }

    val torchMonitor by lazy {
        TorchMonitor(appContext)
    }

    val calendarMonitor by lazy {
        CalendarMonitor(appContext)
    }

    val alarmMonitor by lazy {
        AlarmMonitor(appContext)
    }

    val batteryMonitor by lazy {
        BatteryMonitor(appContext)
    }

    val hydrationManager by lazy {
        HydrationManager(preferencesDataStore)
    }

    // Milestone 4A: Android AppWidget Host Manager
    val widgetHostManager by lazy {
        WidgetHostManager(appContext)
    }

    // Milestone 5: Zero-dependency JSON Backup & Restore Manager
    val backupManager by lazy {
        LauncherBackupManager(
            context = appContext,
            preferencesDataStore = preferencesDataStore,
            workspaceItemDao = workspaceItemDao,
            widgetHostManager = widgetHostManager
        )
    }

    // Drawer Fuzzy & Universal On-Device Search
    val shortcutSearchCache by lazy {
        ShortcutSearchCache(appContext)
    }

    val universalSearchProvider by lazy {
        UniversalSearchProvider(appContext, shortcutSearchCache)
    }
}
