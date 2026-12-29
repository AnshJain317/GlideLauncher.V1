package com.example.pixelclonelauncher

import android.content.Context
import android.util.TypedValue
import com.example.pixelclonelauncher.data.apps.AppIconCache
import com.example.pixelclonelauncher.data.apps.AppRepository
import com.example.pixelclonelauncher.data.local.LauncherDatabase
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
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
        iconSizePx = iconSizePx,
        iconDensityDpi = appContext.resources.displayMetrics.densityDpi
    )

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
}
