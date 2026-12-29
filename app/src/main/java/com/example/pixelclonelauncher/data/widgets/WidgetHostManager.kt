package com.example.pixelclonelauncher.data.widgets

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.WorkspaceItemDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Min/max resize cell bounds computed from an [AppWidgetProviderInfo].
 */
data class WidgetResizeLimits(
    val minSpanX: Int,
    val minSpanY: Int,
    val maxSpanX: Int,
    val maxSpanY: Int,
    val canResizeHorizontal: Boolean,
    val canResizeVertical: Boolean
) {
    val isResizable: Boolean get() = canResizeHorizontal || canResizeVertical
}

/**
 * Central manager owning [LauncherAppWidgetHost], [AppWidgetManager], cached HostViews,
 * Android 14–17 safe bind/configure helpers, and orphaned widget cleanup.
 */
class WidgetHostManager(context: Context) {

    private val appContext = context.applicationContext
    val widgetHost = LauncherAppWidgetHost(appContext)
    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(appContext)

    private val hostViewCache = ConcurrentHashMap<Int, LauncherAppWidgetHostView>()
    private val hostViewThemeVersion = ConcurrentHashMap<Int, Int>()
    private val _themeVersion = MutableStateFlow(0)
    val themeVersion: StateFlow<Int> = _themeVersion.asStateFlow()

    @Volatile
    private var isListening = false

    @Volatile
    private var lastThemedContextRef: WeakReference<Context>? = null

    fun startListening() {
        try {
            widgetHost.startListening()
            isListening = true
        } catch (_: Exception) {
            // Host listening may transiently fail before binder settles; ignore safely.
        }
    }

    fun stopListening() {
        try {
            widgetHost.stopListening()
        } catch (_: Exception) {
            // Safe shutdown guard.
        } finally {
            isListening = false
        }
    }

    fun getAppWidgetInfo(appWidgetId: Int): AppWidgetProviderInfo? {
        if (appWidgetId < 0) return null
        return runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()
    }

    fun allocateWidgetId(): Int = runCatching { widgetHost.allocateAppWidgetId() }.getOrDefault(-1)

    fun deleteWidgetId(appWidgetId: Int) {
        if (appWidgetId < 0) return
        hostViewThemeVersion.remove(appWidgetId)
        hostViewCache.remove(appWidgetId)?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
        }
        runCatching { widgetHost.deleteAppWidgetId(appWidgetId) }
    }

    /**
     * Returns a cached [LauncherAppWidgetHostView] for [appWidgetId] matching the current
     * [themeVersion], inflating with the freshest themed [activityContext] whenever missing
     * or stale. Use [attachHostView] to safely move it into a per-slot [FrameLayout] holder.
     */
    fun getOrCreateHostView(
        activityContext: Context,
        appWidgetId: Int,
        info: AppWidgetProviderInfo
    ): LauncherAppWidgetHostView {
        val currentVersion = _themeVersion.value
        val existing = hostViewCache[appWidgetId]
        val existingVersion = hostViewThemeVersion[appWidgetId]
        val view = if (existing != null && existingVersion == currentVersion) {
            existing
        } else {
            if (existing != null) {
                existing.clearColorOverrides()
                (existing.parent as? ViewGroup)?.removeView(existing)
                hostViewCache.remove(appWidgetId)
                hostViewThemeVersion.remove(appWidgetId)
            }
            val inflateContext = lastThemedContextRef?.get()
                ?.takeIf { it === activityContext }
                ?: activityContext
            val created = widgetHost.createView(inflateContext, appWidgetId, info)
                as? LauncherAppWidgetHostView
                ?: LauncherAppWidgetHostView(inflateContext)
            created.clearColorOverrides()
            created.invalidateReportedSize()
            hostViewCache[appWidgetId] = created
            hostViewThemeVersion[appWidgetId] = currentVersion
            created
        }
        view.resetVisualState()
        return view
    }

    /**
     * Forces every cached widget host view across all workspace pages to re-inflate with
     * fresh Material You dynamic system colors without deleting any `appWidgetId` bindings.
     */
    fun refreshDynamicColors(activityContext: Context) {
        lastThemedContextRef = WeakReference(activityContext)

        val snapshot = hostViewCache.values.toList()
        hostViewCache.clear()
        hostViewThemeVersion.clear()
        for (view in snapshot) {
            view.clearColorOverrides()
            (view.parent as? ViewGroup)?.removeView(view)
        }

        if (isListening) {
            stopListening()
            startListening()
        }

        _themeVersion.value = _themeVersion.value + 1
    }

    /**
     * Safely attaches [hostView] into [container], detaching ONLY if currently attached to a
     * different parent. Returns `true` if a re-attachment occurred.
     */
    fun attachHostView(
        container: FrameLayout,
        hostView: LauncherAppWidgetHostView
    ): Boolean {
        val currentParent = hostView.parent as? ViewGroup
        var reattached = false
        if (currentParent !== container) {
            currentParent?.removeView(hostView)
            if (container.childCount > 0) {
                container.removeAllViews()
            }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            container.addView(hostView, lp)
            reattached = true
        }
        hostView.resetVisualState()
        if (reattached || hostView.measuredWidth == 0 || hostView.measuredHeight == 0) {
            hostView.invalidate()
            hostView.requestLayout()
            container.invalidate()
            container.requestLayout()
        }
        return reattached
    }

    /**
     * Releases [hostView] from [container] strictly if [container] is still its current parent,
     * preventing an old page's `onRelease` from stripping a widget out from under a new page.
     */
    fun detachHostViewIfOwned(
        container: FrameLayout,
        hostView: LauncherAppWidgetHostView?
    ) {
        if (hostView != null && hostView.parent === container) {
            container.removeView(hostView)
        }
    }

    fun clearHostViewCache() {
        hostViewCache.values.forEach { view ->
            view.clearColorOverrides()
            (view.parent as? ViewGroup)?.removeView(view)
        }
        hostViewCache.clear()
        hostViewThemeVersion.clear()
    }

    /**
     * Releases cached host views inflated with [activityContext] when that Activity is destroyed,
     * preventing Activity context leaks without deleting any `appWidgetId` bindings.
     */
    fun clearHostViewCacheForContext(activityContext: Context) {
        if (lastThemedContextRef?.get() === activityContext) {
            lastThemedContextRef = null
        }
        val iterator = hostViewCache.entries.iterator()
        while (iterator.hasNext()) {
            val (widgetId, view) = iterator.next()
            if (view.context === activityContext) {
                view.clearColorOverrides()
                (view.parent as? ViewGroup)?.removeView(view)
                iterator.remove()
                hostViewThemeVersion.remove(widgetId)
            }
        }
    }

    fun buildSizeOptions(widthDp: Float, heightDp: Float): Bundle = Bundle().apply {
        val w = widthDp.roundToInt().coerceAtLeast(1)
        val h = heightDp.roundToInt().coerceAtLeast(1)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
    }

    fun tryBindWidget(
        appWidgetId: Int,
        info: AppWidgetProviderInfo,
        options: Bundle? = null
    ): Boolean {
        return runCatching {
            appWidgetManager.bindAppWidgetIdIfAllowed(
                appWidgetId,
                info.profile,
                info.provider,
                options
            )
        }.getOrDefault(false)
    }

    fun buildBindIntent(
        appWidgetId: Int,
        info: AppWidgetProviderInfo,
        options: Bundle? = null
    ): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        if (options != null) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options)
        }
    }

    /**
     * Android 14–17 safe BAL (Background Activity Launch) opt-in options bundle for
     * starting widget configuration activities.
     */
    fun buildBalOptions(): Bundle? {
        return when {
            Build.VERSION.SDK_INT >= 36 -> {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
                    )
                    .toBundle()
            }

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                @Suppress("DEPRECATION")
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
            }

            else -> null
        }
    }

    fun isConfigurationRequired(info: AppWidgetProviderInfo): Boolean {
        if (info.configure == null) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val isOptional = (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0 &&
                (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0
            return !isOptional
        }
        return true
    }

    fun isReconfigurable(info: AppWidgetProviderInfo): Boolean {
        if (info.configure == null) return false
        return (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0
    }

    fun launchConfigureActivity(
        activity: Activity,
        appWidgetId: Int,
        requestCode: Int = REQUEST_CONFIGURE_WIDGET
    ): Boolean {
        return try {
            widgetHost.startAppWidgetConfigureActivityForResult(
                activity,
                appWidgetId,
                0,
                requestCode,
                buildBalOptions()
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun reconfigureWidget(activity: Activity, appWidgetId: Int): Boolean {
        return launchConfigureActivity(
            activity = activity,
            appWidgetId = appWidgetId,
            requestCode = REQUEST_RECONFIGURE_WIDGET
        )
    }

    /**
     * Removes any `WIDGET` rows in Room whose provider no longer exists (e.g. uninstalled app),
     * freeing their allocated widget IDs.
     */
    suspend fun pruneOrphanedWidgets(dao: WorkspaceItemDao): Int {
        val allItems = dao.getAllItemsOnce()
        var pruned = 0
        for (item in allItems) {
            if (item.type != ItemType.WIDGET) continue
            val isOrphan = item.appWidgetId < 0 || getAppWidgetInfo(item.appWidgetId) == null
            if (isOrphan) {
                dao.deleteItem(item)
                if (item.appWidgetId >= 0) {
                    deleteWidgetId(item.appWidgetId)
                }
                pruned++
            }
        }
        return pruned
    }

    /**
     * Computes initial `(spanX, spanY)` clamped to grid bounds.
     */
    fun computeInitialSpan(
        info: AppWidgetProviderInfo,
        maxCols: Int,
        maxRows: Int,
        cellWidthDp: Float = DEFAULT_CELL_WIDTH_DP,
        cellHeightDp: Float = DEFAULT_CELL_HEIGHT_DP
    ): Pair<Int, Int> {
        val cols = maxCols.coerceAtLeast(1)
        val rows = maxRows.coerceAtLeast(1)
        val density = appContext.resources.displayMetrics.density.coerceAtLeast(1f)

        val rawSpanX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellWidth > 0) {
            info.targetCellWidth
        } else {
            val minWidthDp = info.minWidth / density
            ceil(((minWidthDp + 8f) / cellWidthDp.coerceAtLeast(48f)).toDouble()).toInt()
        }

        val rawSpanY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellHeight > 0) {
            info.targetCellHeight
        } else {
            val minHeightDp = info.minHeight / density
            ceil(((minHeightDp + 8f) / cellHeightDp.coerceAtLeast(48f)).toDouble()).toInt()
        }

        return rawSpanX.coerceIn(1, cols) to rawSpanY.coerceIn(1, rows)
    }

    /**
     * Computes min/max resize cell bounds and resize directions for [info].
     */
    fun getResizeLimits(
        info: AppWidgetProviderInfo,
        maxCols: Int,
        maxRows: Int,
        cellWidthDp: Float = DEFAULT_CELL_WIDTH_DP,
        cellHeightDp: Float = DEFAULT_CELL_HEIGHT_DP
    ): WidgetResizeLimits {
        val cols = maxCols.coerceAtLeast(1)
        val rows = maxRows.coerceAtLeast(1)
        val density = appContext.resources.displayMetrics.density.coerceAtLeast(1f)
        val safeCellW = cellWidthDp.coerceAtLeast(48f)
        val safeCellH = cellHeightDp.coerceAtLeast(48f)

        val canH = (info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0
        val canV = (info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL) != 0

        val minResizeWidthDp = info.minResizeWidth / density
        val minResizeHeightDp = info.minResizeHeight / density
        val minSpanX = if (minResizeWidthDp > 0f) {
            ceil(((minResizeWidthDp) / safeCellW).toDouble()).toInt().coerceIn(1, cols)
        } else {
            1
        }
        val minSpanY = if (minResizeHeightDp > 0f) {
            ceil(((minResizeHeightDp) / safeCellH).toDouble()).toInt().coerceIn(1, rows)
        } else {
            1
        }

        var maxSpanX = cols
        var maxSpanY = rows
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (info.maxResizeWidth > 0) {
                val maxWidthDp = info.maxResizeWidth / density
                maxSpanX = floor((maxWidthDp / safeCellW).toDouble()).toInt().coerceIn(minSpanX, cols)
            }
            if (info.maxResizeHeight > 0) {
                val maxHeightDp = info.maxResizeHeight / density
                maxSpanY = floor((maxHeightDp / safeCellH).toDouble()).toInt().coerceIn(minSpanY, rows)
            }
        }

        return WidgetResizeLimits(
            minSpanX = minSpanX,
            minSpanY = minSpanY,
            maxSpanX = maxSpanX,
            maxSpanY = maxSpanY,
            canResizeHorizontal = canH,
            canResizeVertical = canV
        )
    }

    companion object {
        const val REQUEST_CONFIGURE_WIDGET = 4101
        const val REQUEST_RECONFIGURE_WIDGET = 4102
        const val DEFAULT_CELL_WIDTH_DP = 76f
        const val DEFAULT_CELL_HEIGHT_DP = 92f
    }
}
