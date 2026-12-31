package com.example.pixelclonelauncher

import android.Manifest
import android.app.Activity
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pixelclonelauncher.data.glance.LauncherNotificationListenerService
import com.example.pixelclonelauncher.data.notifications.NotificationBadgeStore
import com.example.pixelclonelauncher.data.local.AtAGlanceTextTone
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.DoubleTapGesture
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.SwipeDownGesture
import com.example.pixelclonelauncher.data.local.WorkspaceGridOccupancy
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.search.UniversalSearchProvider
import com.example.pixelclonelauncher.data.widgets.WidgetHostManager
import com.example.pixelclonelauncher.ui.LauncherViewModel
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.components.DefaultHomePromptDialog
import com.example.pixelclonelauncher.util.AppUninstallHelper
import com.example.pixelclonelauncher.util.DefaultHomeHelper
import com.example.pixelclonelauncher.util.DevicePerformanceDetector
import com.example.pixelclonelauncher.util.DevicePerformanceProfile
import com.example.pixelclonelauncher.util.DisplayRefreshProfile
import com.example.pixelclonelauncher.util.RefreshRateController
import com.example.pixelclonelauncher.util.ScreenOffController
import com.example.pixelclonelauncher.util.ScreenOffMethod
import com.example.pixelclonelauncher.ui.drawer.AppDrawerSheet
import com.example.pixelclonelauncher.ui.home.ActiveDrag
import com.example.pixelclonelauncher.ui.home.ActiveDragLayer
import com.example.pixelclonelauncher.ui.home.ActiveWidgetMove
import com.example.pixelclonelauncher.ui.home.AppContextPopup
import com.example.pixelclonelauncher.ui.home.AppCustomizeSheet
import com.example.pixelclonelauncher.ui.home.DragSource
import com.example.pixelclonelauncher.ui.home.DropTarget
import com.example.pixelclonelauncher.ui.home.FolderIcon
import com.example.pixelclonelauncher.ui.home.FolderPopup
import com.example.pixelclonelauncher.ui.home.HomeLongPressMenu
import com.example.pixelclonelauncher.ui.home.HomeScreen
import com.example.pixelclonelauncher.ui.home.LongPressContext
import com.example.pixelclonelauncher.ui.home.PinnedShortcutHelper
import com.example.pixelclonelauncher.ui.home.SearchIntents
import com.example.pixelclonelauncher.ui.home.rememberLauncherDragController
import com.example.pixelclonelauncher.ui.onboarding.CorePermissionsStatus
import com.example.pixelclonelauncher.ui.onboarding.PermissionsSetupScreen
import com.example.pixelclonelauncher.ui.onboarding.shouldShowPermissionSetup
import com.example.pixelclonelauncher.ui.settings.AtAGlanceSettingsActions
import com.example.pixelclonelauncher.ui.settings.BackupRestoreActions
import com.example.pixelclonelauncher.ui.settings.SettingsCategory
import com.example.pixelclonelauncher.ui.settings.SettingsScreen
import com.example.pixelclonelauncher.ui.theme.LauncherMotionConfig
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import com.example.pixelclonelauncher.ui.theme.LocalNotificationBadgeConfig
import com.example.pixelclonelauncher.ui.theme.LocalRawIconLoader
import com.example.pixelclonelauncher.ui.theme.LocalThemedIconConfig
import com.example.pixelclonelauncher.ui.theme.NotificationBadgeUiConfig
import com.example.pixelclonelauncher.ui.theme.PixelCloneLauncherTheme
import com.example.pixelclonelauncher.ui.theme.ThemedIconConfig
import com.example.pixelclonelauncher.ui.theme.ThemedIconRenderer
import com.example.pixelclonelauncher.ui.theme.buildLauncherTypography
import com.example.pixelclonelauncher.ui.theme.resolveLauncherFontFamily
import com.example.pixelclonelauncher.ui.theme.resolveThemedIconPalette
import com.example.pixelclonelauncher.ui.widgets.WidgetActionPopup
import com.example.pixelclonelauncher.ui.widgets.WidgetPickerSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.function.Consumer
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private var homePressSignal by mutableIntStateOf(0)
    private var paletteVersionState by mutableIntStateOf(0)
    private var lastPaletteSignature = 0
    private var isCrossWindowBlurSupported by mutableStateOf(false)
    private var lastAppliedBlurRadiusPx = -1

    private val mainHandler = Handler(Looper.getMainLooper())
    private val delayedPaletteCheckRunnable = Runnable {
        checkAndRefreshSystemPalette(scheduleFollowUp = false)
    }

    private lateinit var widgetHostManager: WidgetHostManager
    private lateinit var refreshRateController: RefreshRateController
    private var activeViewModel: LauncherViewModel? = null

    private var pendingWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingProviderInfo: AppWidgetProviderInfo? = null
    private var pendingSpanX: Int = 1
    private var pendingSpanY: Int = 1
    private var pendingPreferredPage: Int = 0
    private var pendingGridCols: Int = 4
    private var pendingGridRows: Int = 5

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val widgetId = pendingWidgetId
        val info = pendingProviderInfo
        if (result.resultCode == RESULT_OK &&
            widgetId != AppWidgetManager.INVALID_APPWIDGET_ID &&
            info != null
        ) {
            continueAfterWidgetBind(widgetId, info)
        } else {
            cancelPendingWidget()
        }
    }

    private val blurEnabledListener = Consumer<Boolean> { enabled ->
        isCrossWindowBlurSupported = enabled
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep status/navigation bar icons light over the live wallpaper & blurred strip by default.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.isNavigationBarContrastEnforced = false

        isCrossWindowBlurSupported = runCatching {
            windowManager.isCrossWindowBlurEnabled
        }.getOrDefault(false)
        runCatching {
            windowManager.addCrossWindowBlurEnabledListener(blurEnabledListener)
        }

        val appContainer = (application as PixelCloneLauncherApp).appContainer
        widgetHostManager = appContainer.widgetHostManager
        refreshRateController = appContainer.refreshRateController
        activeViewModel = ViewModelProvider(
            this,
            LauncherViewModel.factory(appContainer)
        )[LauncherViewModel::class.java]
        restorePendingWidgetState(savedInstanceState)
        lastPaletteSignature = computeSystemPaletteSignature(this)

        setContent {
            val viewModel: LauncherViewModel = viewModel(
                factory = LauncherViewModel.factory(appContainer)
            )
            activeViewModel = viewModel
            val rootUiState by viewModel.uiState.collectAsStateWithLifecycle()
            val refreshProfile by refreshRateController.profile.collectAsStateWithLifecycle()
            val performanceProfile = remember(
                rootUiState.settings.visualEffectsMode,
                isCrossWindowBlurSupported,
                refreshProfile.isPowerSaveMode,
                refreshProfile.currentRefreshRateHz
            ) {
                DevicePerformanceDetector.evaluate(
                    context = this,
                    mode = rootUiState.settings.visualEffectsMode
                )
            }
            val activeFontFamily = remember(
                rootUiState.settings.launcherFont,
                rootUiState.settings.customFonts
            ) {
                resolveLauncherFontFamily(
                    context = this,
                    fontKey = rootUiState.settings.launcherFont,
                    customFonts = rootUiState.settings.customFonts
                )
            }
            val activeTypography = remember(activeFontFamily) {
                buildLauncherTypography(activeFontFamily)
            }
            val activeMotion = remember(
                rootUiState.settings.animationSpeed,
                refreshProfile.tier
            ) {
                LauncherMotionConfig(
                    speed = rootUiState.settings.animationSpeed,
                    refreshRateTier = refreshProfile.tier
                )
            }

            LaunchedEffect(refreshProfile, rootUiState.settings.animationSpeed) {
                RefreshRateController.applyPreferredRefreshRate(
                    window = window,
                    profile = refreshProfile,
                    animationSpeed = rootUiState.settings.animationSpeed
                )
            }

            CompositionLocalProvider(LocalLauncherMotion provides activeMotion) {
                PixelCloneLauncherTheme(
                    paletteVersion = paletteVersionState,
                    typography = activeTypography
                ) {
                    LauncherRoot(
                        viewModel = viewModel,
                        homePressSignal = homePressSignal,
                        isSystemBlurSupported = isCrossWindowBlurSupported,
                        performanceProfile = performanceProfile,
                        displayRefreshProfile = refreshProfile,
                        wallpaperPaletteVersion = paletteVersionState,
                        onWallpaperPaletteChanged = {
                            checkAndRefreshSystemPalette(scheduleFollowUp = true)
                        },
                        onBlurRadiusChange = ::applyWallpaperBlur,
                        onSystemBarAppearanceChange = ::applySystemBarAppearance,
                        onRequestAddWidget = { info, page, cols, rows, cellWDp, cellHDp ->
                            startAddWidgetFlow(info, page, cols, rows, cellWDp, cellHDp)
                        },
                        onRequestReconfigureWidget = { appWidgetId ->
                            val launched = widgetHostManager.reconfigureWidget(this, appWidgetId)
                            if (!launched) {
                                Toast.makeText(this, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            outState.putInt(KEY_PENDING_WIDGET_ID, pendingWidgetId)
            pendingProviderInfo?.provider?.flattenToString()?.let { component ->
                outState.putString(KEY_PENDING_PROVIDER_COMPONENT, component)
            }
            outState.putInt(KEY_PENDING_SPAN_X, pendingSpanX)
            outState.putInt(KEY_PENDING_SPAN_Y, pendingSpanY)
            outState.putInt(KEY_PENDING_PREFERRED_PAGE, pendingPreferredPage)
            outState.putInt(KEY_PENDING_GRID_COLS, pendingGridCols)
            outState.putInt(KEY_PENDING_GRID_ROWS, pendingGridRows)
        }
    }

    private fun restorePendingWidgetState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        val restoredWidgetId = savedInstanceState.getInt(
            KEY_PENDING_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (restoredWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val component = savedInstanceState
            .getString(KEY_PENDING_PROVIDER_COMPONENT)
            ?.let { ComponentName.unflattenFromString(it) }
        val restoredProvider = component?.let { comp ->
            runCatching {
                widgetHostManager.appWidgetManager.installedProviders.firstOrNull {
                    it.provider == comp
                }
            }.getOrNull()
        } ?: widgetHostManager.getAppWidgetInfo(restoredWidgetId)

        pendingWidgetId = restoredWidgetId
        pendingProviderInfo = restoredProvider
        pendingSpanX = savedInstanceState.getInt(KEY_PENDING_SPAN_X, 1)
        pendingSpanY = savedInstanceState.getInt(KEY_PENDING_SPAN_Y, 1)
        pendingPreferredPage = savedInstanceState.getInt(KEY_PENDING_PREFERRED_PAGE, 0)
        pendingGridCols = savedInstanceState.getInt(KEY_PENDING_GRID_COLS, 4)
        pendingGridRows = savedInstanceState.getInt(KEY_PENDING_GRID_ROWS, 5)
    }

    override fun onStart() {
        super.onStart()
        widgetHostManager.startListening()
        refreshRateController.start()
    }

    override fun onResume() {
        super.onResume()
        // Defensive recovery in case process was killed while ScreenOffActivity lowered timeout.
        ScreenOffController.restoreTimeoutIfNeeded(this)
        refreshRateController.refresh()
        checkAndRefreshSystemPalette(scheduleFollowUp = true)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        checkAndRefreshSystemPalette(scheduleFollowUp = true)
    }

    override fun onStop() {
        mainHandler.removeCallbacks(delayedPaletteCheckRunnable)
        refreshRateController.stop()
        widgetHostManager.stopListening()
        super.onStop()
    }

    private fun checkAndRefreshSystemPalette(scheduleFollowUp: Boolean) {
        val signature = computeSystemPaletteSignature(this)
        if (signature != lastPaletteSignature) {
            lastPaletteSignature = signature
            mainHandler.removeCallbacks(delayedPaletteCheckRunnable)
            ThemedIconRenderer.clear()
            paletteVersionState++
            widgetHostManager.refreshDynamicColors(this)
        } else if (scheduleFollowUp) {
            mainHandler.removeCallbacks(delayedPaletteCheckRunnable)
            mainHandler.postDelayed(delayedPaletteCheckRunnable, PALETTE_RECHECK_DELAY_MS)
        }
    }

    private fun computeSystemPaletteSignature(context: Context): Int {
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        var hash = nightMask
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val resIds = intArrayOf(
                android.R.color.system_accent1_100,
                android.R.color.system_accent1_500,
                android.R.color.system_accent1_600,
                android.R.color.system_accent2_100,
                android.R.color.system_neutral1_50,
                android.R.color.system_neutral1_100,
                android.R.color.system_neutral2_100
            )
            for (resId in resIds) {
                hash = 31 * hash + runCatching { context.getColor(resId) }.getOrDefault(0)
            }
        }
        return hash
    }

    private companion object {
        const val PALETTE_RECHECK_DELAY_MS = 250L
        const val KEY_PENDING_WIDGET_ID = "pending_widget_id"
        const val KEY_PENDING_PROVIDER_COMPONENT = "pending_provider_component"
        const val KEY_PENDING_SPAN_X = "pending_span_x"
        const val KEY_PENDING_SPAN_Y = "pending_span_y"
        const val KEY_PENDING_PREFERRED_PAGE = "pending_preferred_page"
        const val KEY_PENDING_GRID_COLS = "pending_grid_cols"
        const val KEY_PENDING_GRID_ROWS = "pending_grid_rows"
    }

    @Deprecated("Required for AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == WidgetHostManager.REQUEST_CONFIGURE_WIDGET) {
            val widgetId = pendingWidgetId
            val info = pendingProviderInfo
            if (resultCode == RESULT_OK &&
                widgetId != AppWidgetManager.INVALID_APPWIDGET_ID &&
                info != null
            ) {
                commitPendingWidget(widgetId, info)
            } else {
                cancelPendingWidget()
            }
        }
    }

    private fun startAddWidgetFlow(
        info: AppWidgetProviderInfo,
        preferredPage: Int,
        cols: Int,
        rows: Int,
        cellWidthDp: Float,
        cellHeightDp: Float
    ) {
        val widgetId = widgetHostManager.allocateWidgetId()
        if (widgetId < 0) {
            Toast.makeText(this, "Unable to allocate widget", Toast.LENGTH_SHORT).show()
            return
        }
        val (spanX, spanY) = widgetHostManager.computeInitialSpan(
            info = info,
            maxCols = cols,
            maxRows = rows,
            cellWidthDp = cellWidthDp,
            cellHeightDp = cellHeightDp
        )
        val options = widgetHostManager.buildSizeOptions(
            widthDp = cellWidthDp * spanX,
            heightDp = cellHeightDp * spanY
        )

        pendingWidgetId = widgetId
        pendingProviderInfo = info
        pendingSpanX = spanX
        pendingSpanY = spanY
        pendingPreferredPage = preferredPage
        pendingGridCols = cols
        pendingGridRows = rows

        val bound = widgetHostManager.tryBindWidget(widgetId, info, options)
        if (bound) {
            continueAfterWidgetBind(widgetId, info)
        } else {
            runCatching {
                bindWidgetLauncher.launch(widgetHostManager.buildBindIntent(widgetId, info, options))
            }.onFailure {
                cancelPendingWidget()
                Toast.makeText(this, "Unable to bind widget", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun continueAfterWidgetBind(widgetId: Int, info: AppWidgetProviderInfo) {
        if (widgetHostManager.isConfigurationRequired(info)) {
            val launched = widgetHostManager.launchConfigureActivity(
                activity = this,
                appWidgetId = widgetId,
                requestCode = WidgetHostManager.REQUEST_CONFIGURE_WIDGET
            )
            if (!launched) {
                cancelPendingWidget()
                Toast.makeText(this, "Widget configuration unavailable", Toast.LENGTH_SHORT).show()
            }
        } else {
            commitPendingWidget(widgetId, info)
        }
    }

    private fun commitPendingWidget(widgetId: Int, info: AppWidgetProviderInfo) {
        val vm = activeViewModel
        val spanX = pendingSpanX
        val spanY = pendingSpanY
        val page = pendingPreferredPage
        val cols = pendingGridCols
        val rows = pendingGridRows
        clearPendingWidgetState()
        if (vm != null) {
            vm.addWidgetToHome(
                appWidgetId = widgetId,
                providerComponent = info.provider.flattenToString(),
                packageName = info.provider.packageName,
                spanX = spanX,
                spanY = spanY,
                preferredPage = page,
                columns = cols,
                rows = rows
            )
        } else {
            widgetHostManager.deleteWidgetId(widgetId)
        }
    }

    private fun cancelPendingWidget() {
        val widgetId = pendingWidgetId
        clearPendingWidgetState()
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            widgetHostManager.deleteWidgetId(widgetId)
        }
    }

    private fun clearPendingWidgetState() {
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingProviderInfo = null
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(delayedPaletteCheckRunnable)
        runCatching { windowManager.removeCrossWindowBlurEnabledListener(blurEnabledListener) }
        widgetHostManager.clearHostViewCacheForContext(this)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePressSignal++
        }
    }

    private fun applySystemBarAppearance(useLightIcons: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !useLightIcons
        controller.isAppearanceLightNavigationBars = !useLightIcons
    }

    private fun applyWallpaperBlur(radiusPx: Int) {
        val safeRadius = radiusPx.coerceIn(
            LauncherPreferencesDataStore.MIN_BLUR_RADIUS_PX,
            LauncherPreferencesDataStore.MAX_WINDOW_BLUR_RADIUS_PX
        )
        // Quantize slightly to avoid spamming window-manager IPC on every sub-pixel drag step.
        if (safeRadius != 0 && lastAppliedBlurRadiusPx != 0 &&
            safeRadius < LauncherPreferencesDataStore.MAX_WINDOW_BLUR_RADIUS_PX &&
            abs(safeRadius - lastAppliedBlurRadiusPx) < 2
        ) {
            return
        }
        if (safeRadius == lastAppliedBlurRadiusPx) return
        lastAppliedBlurRadiusPx = safeRadius

        val params = window.attributes
        if (safeRadius > 0) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = safeRadius
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            params.blurBehindRadius = 0
        }
        window.attributes = params
        window.setBackgroundBlurRadius(safeRadius)
    }
}

@Composable
private fun LauncherRoot(
    viewModel: LauncherViewModel,
    homePressSignal: Int,
    isSystemBlurSupported: Boolean,
    performanceProfile: DevicePerformanceProfile,
    displayRefreshProfile: DisplayRefreshProfile,
    wallpaperPaletteVersion: Int,
    onWallpaperPaletteChanged: () -> Unit,
    onBlurRadiusChange: (Int) -> Unit,
    onSystemBarAppearanceChange: (useLightIcons: Boolean) -> Unit,
    onRequestAddWidget: (AppWidgetProviderInfo, preferredPage: Int, cols: Int, rows: Int, cellWidthDp: Float, cellHeightDp: Float) -> Unit,
    onRequestReconfigureWidget: (appWidgetId: Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val universalSearchResults by viewModel.universalSearchResults.collectAsStateWithLifecycle()
    val homeRevealEvent by viewModel.homeRevealEvent.collectAsStateWithLifecycle()
    val badgesByPackage by NotificationBadgeStore.badgesByPackage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val rootView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDarkTheme = isSystemInDarkTheme()
    val snackbarHostState = remember { SnackbarHostState() }

    val dragController = rememberLauncherDragController()
    val drawerProgress = remember { Animatable(0f) }
    val gridState = rememberLazyGridState()
    val searchFocusRequester = remember { FocusRequester() }

    // Floating drag ghost animation state (read exclusively inside graphicsLayer).
    val ghostLiftOffsetY = remember { Animatable(0f) }
    val ghostScale = remember { Animatable(1f) }
    val ghostAlpha = remember { Animatable(1f) }
    val settleProgress = remember { Animatable(0f) }
    var settleStartCenter by remember { mutableStateOf(Offset.Zero) }
    var settleTargetCenter by remember { mutableStateOf<Offset?>(null) }
    var settleStartScale by remember { mutableFloatStateOf(1.10f) }
    var ghostPickupJob by remember { mutableStateOf<Job?>(null) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var focusSearchOnOpen by remember { mutableStateOf(false) }
    var hasAutoFocusedForCurrentOpen by remember { mutableStateOf(false) }
    var isDrawerSearchFocused by remember { mutableStateOf(false) }
    var openDrawerFolderId by remember { mutableStateOf<String?>(null) }
    var showHomeMenu by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var settingsInitialCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    var showScreenOffSetupDialog by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var widgetPickerFilterPkg by remember { mutableStateOf<String?>(null) }
    var widgetPickerFilterLabel by remember { mutableStateOf<String?>(null) }
    var currentWorkspacePage by rememberSaveable { mutableIntStateOf(0) }
    var isDefaultHome by remember { mutableStateOf(DefaultHomeHelper.isDefaultHomeLauncher(context)) }
    var showPermissionsSetup by remember { mutableStateOf(false) }
    var showDefaultHomePrompt by remember { mutableStateOf(false) }
    var hasEvaluatedFirstLaunchPrompts by remember { mutableStateOf(false) }
    var roleRequestLaunchedAtMs by remember { mutableLongStateOf(0L) }
    var topQuickLaunchBounds by remember { mutableStateOf<Rect?>(null) }

    val speechAvailable = remember(context) {
        UniversalSearchProvider.isSpeechRecognitionAvailable(context)
    }
    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                viewModel.updateSearchQuery(spoken)
            }
        }
    }

    val defaultHomeRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val elapsedMs = if (roleRequestLaunchedAtMs > 0L) {
            SystemClock.elapsedRealtime() - roleRequestLaunchedAtMs
        } else {
            Long.MAX_VALUE
        }
        roleRequestLaunchedAtMs = 0L
        val nowDefault = DefaultHomeHelper.isDefaultHomeLauncher(context)
        isDefaultHome = nowDefault
        if (result.resultCode == Activity.RESULT_CANCELED && !nowDefault && elapsedMs < 250L) {
            DefaultHomeHelper.openHomeSettingsFallback(context)
        }
    }

    val requestDefaultHome: () -> Unit = {
        val roleIntent = DefaultHomeHelper.createRoleRequestIntent(context)
        if (roleIntent != null) {
            roleRequestLaunchedAtMs = SystemClock.elapsedRealtime()
            runCatching {
                defaultHomeRoleLauncher.launch(roleIntent)
            }.onFailure {
                roleRequestLaunchedAtMs = 0L
                DefaultHomeHelper.openHomeSettingsFallback(context)
            }
        } else {
            DefaultHomeHelper.openHomeSettingsFallback(context)
        }
    }

    // Evaluate first-launch Permissions Hub & Default Home prompt exactly once after DataStore loads.
    LaunchedEffect(uiState.settingsLoaded) {
        if (uiState.settingsLoaded && !hasEvaluatedFirstLaunchPrompts) {
            hasEvaluatedFirstLaunchPrompts = true
            isDefaultHome = DefaultHomeHelper.isDefaultHomeLauncher(context)
            val permStatus = CorePermissionsStatus(
                hasLocation = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED,
                hasCalendar = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_CALENDAR
                ) == PackageManager.PERMISSION_GRANTED,
                hasNotificationAccess = LauncherNotificationListenerService.isNotificationAccessEnabled(context)
            )
            if (shouldShowPermissionSetup(uiState.settings.hasCompletedPermissionSetup, permStatus)) {
                showPermissionsSetup = true
            } else if (!isDefaultHome && !uiState.settings.hasPromptedDefaultHome) {
                showDefaultHomePrompt = true
            }
        }
    }

    // Milestone 3 & 5: Lifecycle-safe monitors pause cleanly on ON_STOP to avoid background wakeups/leaks.
    val latestSettings by rememberUpdatedState(uiState.settings)
    DisposableEffect(lifecycleOwner) {
        var monitorsActive = false
        fun startMonitors() {
            if (monitorsActive) return
            monitorsActive = true
            viewModel.torchMonitor.start()
            viewModel.batteryMonitor.start()
            viewModel.alarmMonitor.start(latestSettings.alarmShowWindowHours)
            viewModel.calendarMonitor.start {
                viewModel.refreshCalendarNow()
            }
        }
        fun stopMonitors() {
            if (!monitorsActive) return
            monitorsActive = false
            viewModel.torchMonitor.stop()
            viewModel.batteryMonitor.stop()
            viewModel.alarmMonitor.stop()
            viewModel.calendarMonitor.stop()
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            startMonitors()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startMonitors()
                Lifecycle.Event.ON_RESUME -> {
                    startMonitors()
                    isDefaultHome = DefaultHomeHelper.isDefaultHomeLauncher(context)
                    viewModel.alarmMonitor.refresh(latestSettings.alarmShowWindowHours)
                    viewModel.batteryMonitor.refreshChargeTime()
                    viewModel.pruneOrphanedWidgets()
                    LauncherNotificationListenerService.requestRebindIfEnabled(context)
                    scope.launch {
                        viewModel.hydrationManager.checkDateRollover()
                        viewModel.calendarMonitor.refreshNextEvent(latestSettings.calendarLookaheadHours)
                        viewModel.weatherRepository.refreshWeatherIfNeeded(latestSettings, force = false)
                    }
                }
                Lifecycle.Event.ON_STOP -> stopMonitors()
                else -> Unit
            }
        }
        scope.launch { viewModel.hydrationManager.checkDateRollover() }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopMonitors()
        }
    }

    // Hydrate cached weather snapshot and fetch if stale whenever weather settings change
    LaunchedEffect(
        uiState.settings.glanceWeatherEnabled,
        uiState.settings.weatherManualCity,
        uiState.settings.weatherLastUpdatedMillis
    ) {
        viewModel.weatherRepository.hydrateFromSettings(uiState.settings)
        viewModel.weatherRepository.refreshWeatherIfNeeded(uiState.settings, force = false)
    }

    LaunchedEffect(uiState.settings.calendarLookaheadHours, uiState.settings.glanceCalendarEnabled) {
        if (uiState.settings.glanceCalendarEnabled) {
            viewModel.calendarMonitor.refreshNextEvent(uiState.settings.calendarLookaheadHours)
        }
    }

    LaunchedEffect(uiState.settings.alarmShowWindowHours, uiState.settings.glanceAlarmEnabled) {
        if (uiState.settings.glanceAlarmEnabled) {
            viewModel.alarmMonitor.refresh(uiState.settings.alarmShowWindowHours)
        }
    }

    val isDrawerVisible by remember {
        derivedStateOf { drawerProgress.value > 0.001f }
    }
    val isDrawerOpenOrOpening by remember {
        derivedStateOf { drawerProgress.value > 0.02f || drawerProgress.targetValue > 0.5f }
    }

    LaunchedEffect(isDrawerVisible) {
        if (isDrawerVisible) {
            viewModel.refreshDrawerShortcuts(force = false)
        }
    }

    val blurActive = uiState.settings.enableBackgroundBlur && performanceProfile.blurAllowed

    // Right after the Home screen's first frame renders, warm ALL installed app icons
    // (Dock, Home, Suggested, then A–Z Drawer) into RAM + disk cache with bounded concurrency.
    var hasStartedPrewarm by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.allApps.isNotEmpty(), uiState.dockApps.size) {
        if (!hasStartedPrewarm && uiState.allApps.isNotEmpty()) {
            hasStartedPrewarm = true
            withFrameNanos { }
            val priority = uiState.dockApps + uiState.suggestedApps
            viewModel.prewarmAllIcons(
                priorityApps = priority,
                concurrency = performanceProfile.maxPrewarmConcurrency
            )
        }
    }
    val maxBlurRadiusPx = uiState.settings.drawerBlurRadiusPx.coerceIn(
        LauncherPreferencesDataStore.MIN_BLUR_RADIUS_PX,
        LauncherPreferencesDataStore.MAX_BLUR_RADIUS_PX
    )
    val blurIntensity = (maxBlurRadiusPx / LauncherPreferencesDataStore.MAX_BLUR_RADIUS_PX.toFloat())
        .coerceIn(0f, 1f)
    val maxWindowBlurPx = LauncherPreferencesDataStore.MAX_WINDOW_BLUR_RADIUS_PX * blurIntensity
    val isDrawerCoveringStatusBar by remember {
        derivedStateOf { drawerProgress.value > 0.25f }
    }

    // Lifecycle-safe WallpaperManager listener: adapts AUTO tone AND refreshes Material You
    // dynamic palette + ThemedIconRenderer cache immediately when Wallpaper & style changes.
    var wallpaperSupportsDarkText by remember { mutableStateOf(false) }
    val latestOnPaletteChanged by rememberUpdatedState(onWallpaperPaletteChanged)
    DisposableEffect(context, lifecycleOwner) {
        val wm = WallpaperManager.getInstance(context)
        val mainHandler = Handler(Looper.getMainLooper())
        var listenerRegistered = false

        fun readSupport(): Boolean = runCatching {
            val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            colors != null && (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        }.getOrDefault(false)

        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                wallpaperSupportsDarkText = colors != null &&
                    (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                latestOnPaletteChanged()
            }
        }

        fun registerListener() {
            if (listenerRegistered) return
            wallpaperSupportsDarkText = readSupport()
            runCatching {
                wm.addOnColorsChangedListener(listener, mainHandler)
                listenerRegistered = true
            }
        }
        fun unregisterListener() {
            if (!listenerRegistered) return
            runCatching { wm.removeOnColorsChangedListener(listener) }
            listenerRegistered = false
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            registerListener()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    val prev = wallpaperSupportsDarkText
                    registerListener()
                    if (prev != wallpaperSupportsDarkText) {
                        latestOnPaletteChanged()
                    }
                }
                Lifecycle.Event.ON_STOP -> unregisterListener()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregisterListener()
        }
    }

    val useDarkAtAGlanceText = when (uiState.settings.atAGlanceTextTone) {
        AtAGlanceTextTone.AUTO -> wallpaperSupportsDarkText
        AtAGlanceTextTone.LIGHT -> false
        AtAGlanceTextTone.DARK -> true
    }

    // Light App Drawer uses dark status bar icons; Dark App Drawer uses crisp white icons.
    // On Home, adapt status bar icons from the resolved At a Glance wallpaper tone when Auto.
    LaunchedEffect(
        showSettings,
        showPermissionsSetup,
        isDarkTheme,
        uiState.settings.statusBarIconTint,
        useDarkAtAGlanceText,
        isDrawerCoveringStatusBar
    ) {
        val useLightIcons = when {
            showPermissionsSetup -> isDarkTheme
            isDrawerCoveringStatusBar && !showSettings -> isDarkTheme
            showSettings -> isDarkTheme
            uiState.settings.statusBarIconTint == "Light" -> true
            uiState.settings.statusBarIconTint == "Dark" -> false
            else -> !useDarkAtAGlanceText
        }
        onSystemBarAppearanceChange(useLightIcons)
    }

    // Drive real-time Android 12+ wallpaper blur behind the drawer sheet and home long-press popup.
    LaunchedEffect(
        blurActive,
        showHomeMenu,
        showSettings,
        maxWindowBlurPx,
        dragController.isDrawerDragActive
    ) {
        snapshotFlow { drawerProgress.value }
            .distinctUntilChanged()
            .collect { progress ->
                val targetBlur = when {
                    !blurActive || showSettings || dragController.isDrawerDragActive -> 0
                    showHomeMenu -> (maxWindowBlurPx * 0.65f).roundToInt()
                    progress <= 0.02f -> 0
                    else -> (maxWindowBlurPx * progress.coerceIn(0f, 1f)).roundToInt()
                }
                onBlurRadiusChange(targetBlur)
            }
    }

    val latestAutoOpenKeyboard by rememberUpdatedState(uiState.settings.autoOpenKeyboardInDrawer)
    val latestShowDrawerSearch by rememberUpdatedState(uiState.settings.showDrawerSearchBar)
    val latestOpenDrawerFolderId by rememberUpdatedState(openDrawerFolderId)
    val latestShowSettingsForAutoIme by rememberUpdatedState(showSettings)
    val latestShowHomeMenuForAutoIme by rememberUpdatedState(showHomeMenu)

    LaunchedEffect(Unit) {
        var prevProgress = 0f
        snapshotFlow { drawerProgress.value }
            .distinctUntilChanged()
            .collect { progress ->
                if (progress <= 0.05f) {
                    hasAutoFocusedForCurrentOpen = false
                } else if (progress < prevProgress && progress < 0.95f) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                } else if (
                    progress >= 0.95f &&
                    !hasAutoFocusedForCurrentOpen &&
                    latestAutoOpenKeyboard &&
                    latestShowDrawerSearch &&
                    !latestShowSettingsForAutoIme &&
                    !latestShowHomeMenuForAutoIme &&
                    latestOpenDrawerFolderId == null &&
                    dragController.openFolderId == null
                ) {
                    hasAutoFocusedForCurrentOpen = true
                    runCatching { searchFocusRequester.requestFocus() }
                    keyboardController?.show()
                }
                prevProgress = progress
            }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                RefreshRateController.trySetFrameRateCategoryHigh(rootView, scrolling)
                if (scrolling && drawerProgress.value > 0f) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }
    }

    val motion = LocalLauncherMotion.current
    val drawerOpenSpring = remember(motion.speed) { motion.drawerOpenSpring() }
    val drawerCloseSpring = remember(motion.speed) { motion.drawerCloseSpring() }

    fun animationsDisabled(): Boolean = motion.isOff || runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)

    fun closeDrawer(
        clearQuery: Boolean = true,
        immediate: Boolean = false,
        useRevealSpring: Boolean = false,
        initialVelocity: Float = 0f
    ) {
        focusManager.clearFocus()
        keyboardController?.hide()
        focusSearchOnOpen = false
        hasAutoFocusedForCurrentOpen = false
        openDrawerFolderId = null
        scope.launch {
            if (immediate || animationsDisabled()) {
                drawerProgress.snapTo(0f)
            } else {
                drawerProgress.animateTo(
                    targetValue = 0f,
                    initialVelocity = initialVelocity,
                    animationSpec = drawerCloseSpring
                )
            }
            if (clearQuery) {
                viewModel.clearSearchQuery()
            }
            gridState.scrollToItem(0)
        }
    }

    fun openDrawer(
        requestSearchFocus: Boolean = false,
        initialVelocity: Float = 0f
    ) {
        showHomeMenu = false
        dragController.dismissOverlays()
        focusSearchOnOpen = requestSearchFocus && uiState.settings.showDrawerSearchBar
        scope.launch {
            if (animationsDisabled()) {
                drawerProgress.snapTo(1f)
            } else {
                drawerProgress.animateTo(
                    targetValue = 1f,
                    initialVelocity = initialVelocity,
                    animationSpec = drawerOpenSpring
                )
            }
            if (focusSearchOnOpen) {
                focusSearchOnOpen = false
                hasAutoFocusedForCurrentOpen = true
                runCatching { searchFocusRequester.requestFocus() }
                keyboardController?.show()
            }
        }
    }

    // Unified drop commit handler for Workspace, Dock, Folder, and App Drawer drags
    val handleCommitDrop: (ActiveDrag, DropTarget) -> Unit = { drag, target ->
        if (uiState.settings.hapticFeedbackEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        when (target) {
            DropTarget.Remove -> {
                drag.item?.let { viewModel.removeWorkspaceItem(it) }
            }

            is DropTarget.DockSlot -> {
                when (drag.source) {
                    DragSource.DRAWER -> {
                        drag.drawerApp?.let { app ->
                            viewModel.addAppToWorkspace(
                                app = app,
                                page = target.pageIndex,
                                cellX = target.slotIndex,
                                cellY = 0,
                                container = ContainerType.DOCK,
                                allowMerge = true
                            )
                        }
                    }

                    DragSource.WORKSPACE, DragSource.DOCK, DragSource.FOLDER -> {
                        drag.item?.let { item ->
                            viewModel.moveWorkspaceItem(
                                item = item,
                                page = target.pageIndex,
                                cellX = target.slotIndex,
                                cellY = 0,
                                container = ContainerType.DOCK,
                                allowMerge = false
                            )
                        }
                    }
                }
            }

            is DropTarget.WorkspaceCell -> {
                dragController.markPendingDropPage(target.page)
                when (drag.source) {
                    DragSource.DRAWER -> {
                        drag.drawerApp?.let { app ->
                            viewModel.addAppToWorkspace(
                                app = app,
                                page = target.page,
                                cellX = target.cellX,
                                cellY = target.cellY,
                                container = ContainerType.WORKSPACE,
                                allowMerge = false
                            )
                        }
                    }

                    DragSource.WORKSPACE, DragSource.DOCK, DragSource.FOLDER -> {
                        drag.item?.let { item ->
                            viewModel.moveWorkspaceItem(
                                item = item,
                                page = target.page,
                                cellX = target.cellX,
                                cellY = target.cellY,
                                container = ContainerType.WORKSPACE,
                                allowMerge = false
                            )
                        }
                    }
                }
            }

            is DropTarget.MergeIntoItem -> {
                dragController.markPendingDropPage(target.page)
                when (drag.source) {
                    DragSource.DRAWER -> {
                        drag.drawerApp?.let { app ->
                            viewModel.addAppToWorkspace(
                                app = app,
                                page = target.page,
                                cellX = target.cellX,
                                cellY = target.cellY,
                                container = ContainerType.WORKSPACE,
                                allowMerge = true
                            )
                        }
                    }

                    DragSource.WORKSPACE, DragSource.DOCK, DragSource.FOLDER -> {
                        drag.item?.let { item ->
                            viewModel.moveWorkspaceItem(
                                item = item,
                                page = target.page,
                                cellX = target.cellX,
                                cellY = target.cellY,
                                container = ContainerType.WORKSPACE,
                                allowMerge = true
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(homePressSignal) {
        if (homePressSignal > 0) {
            showHomeMenu = false
            showSettings = false
            showWidgetPicker = false
            widgetPickerFilterPkg = null
            widgetPickerFilterLabel = null
            ghostPickupJob?.cancel()
            settleJob?.cancel()
            dragController.clearDrag()
            dragController.dismissOverlays()
            if (isDrawerOpenOrOpening) {
                closeDrawer(clearQuery = true)
            }
        }
    }

    BackHandler(
        enabled = showHomeMenu ||
            showWidgetPicker ||
            dragController.widgetActionContext != null ||
            dragController.resizingWidgetId != null ||
            dragController.activeWidgetMove != null ||
            dragController.longPressContext != null ||
            dragController.openFolderId != null ||
            openDrawerFolderId != null ||
            (!showSettings && isDrawerOpenOrOpening)
    ) {
        when {
            showWidgetPicker -> {
                showWidgetPicker = false
                widgetPickerFilterPkg = null
                widgetPickerFilterLabel = null
            }
            dragController.activeWidgetMove != null -> dragController.activeWidgetMove = null
            dragController.resizingWidgetId != null -> dragController.resizingWidgetId = null
            dragController.widgetActionContext != null -> dragController.widgetActionContext = null
            dragController.longPressContext != null -> dragController.longPressContext = null
            openDrawerFolderId != null -> openDrawerFolderId = null
            dragController.openFolderId != null -> dragController.openFolderId = null
            showHomeMenu -> showHomeMenu = false
            uiState.searchQuery.isNotEmpty() || isDrawerSearchFocused -> {
                if (uiState.searchQuery.isNotEmpty()) viewModel.clearSearchQuery()
                focusManager.clearFocus()
                keyboardController?.hide()
                isDrawerSearchFocused = false
            }
            else -> closeDrawer(clearQuery = true)
        }
    }

    val openDrawerFolder = remember(openDrawerFolderId, uiState.settings.drawerFolders) {
        val id = openDrawerFolderId ?: return@remember null
        uiState.settings.drawerFolders.find { it.id == id }
    }

    LaunchedEffect(openDrawerFolderId, openDrawerFolder) {
        if (openDrawerFolderId != null && openDrawerFolder == null) {
            openDrawerFolderId = null
        }
    }

    val openFolderEntity = remember(dragController.openFolderId, uiState.workspaceItems) {
        val id = dragController.openFolderId ?: return@remember null
        uiState.workspaceItems.find { it.id == id && it.type == ItemType.FOLDER }
    }

    // Auto-close folder overlay if folder was unwrapped/deleted and no drag-out is active.
    LaunchedEffect(dragController.openFolderId, openFolderEntity, dragController.isFolderDragActive) {
        if (dragController.openFolderId != null &&
            openFolderEntity == null &&
            !dragController.isFolderDragActive
        ) {
            dragController.openFolderId = null
        }
    }

    val latestShowSettings by rememberUpdatedState(showSettings)
    val latestShowHomeMenu by rememberUpdatedState(showHomeMenu)
    val latestIsDrawerOpen by rememberUpdatedState(isDrawerOpenOrOpening)
    val latestLockLayout by rememberUpdatedState(uiState.settings.lockDesktopLayout)
    val latestHapticsEnabled by rememberUpdatedState(uiState.settings.hapticFeedbackEnabled)
    val latestCommitDrop by rememberUpdatedState(handleCommitDrop)
    val latestStartDrawerDrag by rememberUpdatedState {
        openDrawerFolderId = null
        closeDrawer(clearQuery = true, immediate = true)
    }
    val latestStartFolderDrag by rememberUpdatedState {
        keyboardController?.hide()
        dragController.openFolderId = null
    }
    val cancelInFlightGhostJobs: () -> Unit = {
        ghostPickupJob?.cancel()
        ghostPickupJob = null
        settleJob?.cancel()
        settleJob = null
        dragController.cancelSettleImmediately()
    }
    val startGhostPickup: () -> Unit = {
        ghostPickupJob?.cancel()
        val targetLiftPx = -with(density) { 28.dp.toPx() }
        val instant = animationsDisabled()
        ghostPickupJob = scope.launch {
            ghostLiftOffsetY.snapTo(0f)
            ghostScale.snapTo(1f)
            ghostAlpha.snapTo(1f)
            settleProgress.snapTo(0f)
            if (instant) {
                ghostLiftOffsetY.snapTo(targetLiftPx)
                dragController.updateDragLiftOffsetY(targetLiftPx)
                ghostScale.snapTo(1.10f)
            } else {
                val pickupSpring = spring<Float>(
                    dampingRatio = 0.88f,
                    stiffness = 900f
                )
                launch {
                    ghostLiftOffsetY.animateTo(
                        targetValue = targetLiftPx,
                        animationSpec = pickupSpring
                    ) {
                        dragController.updateDragLiftOffsetY(value)
                    }
                }
                launch {
                    ghostScale.animateTo(
                        targetValue = 1.10f,
                        animationSpec = pickupSpring
                    )
                }
            }
        }
    }
    val finishDragWithSettle: (ActiveDrag, DropTarget?) -> Unit = { finalDrag, finalTarget ->
        ghostPickupJob?.cancel()
        ghostPickupJob = null
        settleJob?.cancel()

        val startCenter = dragController.ghostCenterRoot
        val startScale = ghostScale.value
        val isRemove = finalTarget is DropTarget.Remove

        val baseIconDp = if (latestSettings.homeGridColumns >= 5) 50f else 56f
        val iconSizePx = with(density) { (baseIconDp * latestSettings.iconSizeScale).dp.toPx() }
        val folderSizePx = with(density) { (56f * latestSettings.iconSizeScale).dp.toPx() }
        val appTopPadPx = with(density) { 4.dp.toPx() }
        val folderTopPadPx = with(density) { 6.dp.toPx() }

        val targetCenter = if (isRemove) {
            null
        } else {
            dragController.resolveSettleTargetCenter(
                drag = finalDrag,
                target = finalTarget,
                iconSizePx = iconSizePx,
                folderSizePx = folderSizePx,
                appTopPaddingPx = appTopPadPx,
                folderTopPaddingPx = folderTopPadPx
            )
        }

        // Commit Room mutation & mark pendingDropPage synchronously BEFORE starting settle
        // so cross-page drops keep the destination page alive immediately.
        if (finalTarget != null) {
            latestCommitDrop(finalDrag, finalTarget)
        }

        settleStartCenter = startCenter
        settleTargetCenter = targetCenter
        settleStartScale = startScale
        val instant = animationsDisabled()
        dragController.beginSettling(target = finalTarget, isRemove = isRemove)

        val job = scope.launch {
            settleProgress.snapTo(0f)
            try {
                if (instant) {
                    if (isRemove || targetCenter == null) {
                        ghostAlpha.snapTo(0f)
                    } else {
                        settleProgress.snapTo(1f)
                        ghostScale.snapTo(1.0f)
                    }
                } else if (isRemove || targetCenter == null) {
                    // × Remove (or unanchored Drawer cancel): brisk shrink + fade-out (110ms).
                    val exitSpec = tween<Float>(durationMillis = 110)
                    launch { ghostScale.animateTo(0.5f, animationSpec = exitSpec) }
                    launch { ghostAlpha.animateTo(0f, animationSpec = exitSpec) }
                    settleProgress.animateTo(1f, animationSpec = exitSpec)
                } else {
                    // Workspace / Dock / Folder drop or cancel snap-back: non-bouncy spring settle.
                    val settleSpring = spring<Float>(
                        dampingRatio = 0.90f,
                        stiffness = 780f
                    )
                    launch {
                        ghostScale.animateTo(1.0f, animationSpec = settleSpring)
                    }
                    settleProgress.animateTo(1f, animationSpec = settleSpring)
                }
            } finally {
                if (settleJob == coroutineContext[Job]) {
                    dragController.finishSettling()
                    ghostAlpha.snapTo(1f)
                    ghostScale.snapTo(1f)
                    ghostLiftOffsetY.snapTo(0f)
                    settleProgress.snapTo(0f)
                    settleJob = null
                }
            }
        }
        settleJob = job
    }
    val latestCancelInFlightGhostJobs by rememberUpdatedState(cancelInFlightGhostJobs)
    val latestStartGhostPickup by rememberUpdatedState(startGhostPickup)
    val latestFinishDragWithSettle by rememberUpdatedState(finishDragWithSettle)

    val colorScheme = MaterialTheme.colorScheme
    val (themedBgArgb, themedFgArgb) = remember(colorScheme, isDarkTheme, wallpaperPaletteVersion) {
        resolveThemedIconPalette(colorScheme, isDarkTheme)
    }
    val badgeUiConfig = remember(
        badgesByPackage,
        uiState.settings.notificationBadgeStyle,
        uiState.settings.showBadgesInAppDrawer
    ) {
        NotificationBadgeUiConfig(
            badgesByPackage = badgesByPackage,
            style = uiState.settings.notificationBadgeStyle,
            showInAppDrawer = uiState.settings.showBadgesInAppDrawer
        )
    }
    val themedIconConfig = remember(
        uiState.settings.themedIconsEnabled,
        uiState.settings.themedIconsInAppDrawer,
        uiState.settings.themedIconFallbackEnabled,
        isDarkTheme,
        themedBgArgb,
        themedFgArgb
    ) {
        ThemedIconConfig(
            enabled = uiState.settings.themedIconsEnabled,
            applyInAppDrawer = uiState.settings.themedIconsInAppDrawer,
            fallbackEnabled = uiState.settings.themedIconFallbackEnabled,
            isDarkTheme = isDarkTheme,
            bgArgb = themedBgArgb,
            fgArgb = themedFgArgb
        )
    }

    CompositionLocalProvider(
        LocalNotificationBadgeConfig provides badgeUiConfig,
        LocalThemedIconConfig provides themedIconConfig,
        LocalRawIconLoader provides viewModel::getRawIconDrawable
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val dragTravelPx = screenHeightPx * 0.72f

        val handleDragDelta: (Float) -> Unit = { deltaY ->
            val current = drawerProgress.value
            val updated = (current - (deltaY / dragTravelPx)).coerceIn(0f, 1f)
            if (current >= 0.95f && updated < 0.95f) {
                focusManager.clearFocus()
                keyboardController?.hide()
            }
            scope.launch { drawerProgress.snapTo(updated) }
        }

        val handleDragStopped: (Float) -> Unit = { velocityY ->
            val current = drawerProgress.value
            val shouldOpen = when {
                velocityY < -380f -> true
                velocityY > 380f -> false
                else -> current >= 0.25f
            }
            val normalizedVelocity = (-velocityY / dragTravelPx).coerceIn(-8f, 8f)
            if (shouldOpen) {
                openDrawer(requestSearchFocus = false, initialVelocity = normalizedVelocity)
            } else {
                closeDrawer(clearQuery = true, initialVelocity = normalizedVelocity)
            }
        }

        val homeDragEnabled = !showHomeMenu &&
            !showSettings &&
            !showWidgetPicker &&
            !dragController.isDragging &&
            dragController.widgetActionContext == null &&
            dragController.resizingWidgetId == null &&
            dragController.activeWidgetMove == null &&
            dragController.longPressContext == null &&
            dragController.openFolderId == null &&
            dragController.customizeItem == null

        val swipeDownThresholdPx = with(density) { 72.dp.toPx() }
        var downwardDragAccumPx by remember { mutableFloatStateOf(0f) }

        val performSwipeDownGesture: () -> Unit = {
            when (latestSettings.swipeDownGesture) {
                SwipeDownGesture.EXPAND_NOTIFICATIONS -> {
                    val expanded = SearchIntents.tryExpandNotificationsViaStatusBar(context)
                    if (!expanded) {
                        Toast.makeText(
                            context,
                            "Unable to expand notifications on this device",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                SwipeDownGesture.OPEN_APP_SEARCH -> openDrawer(requestSearchFocus = true)
                SwipeDownGesture.NONE -> Unit
            }
        }

        val homeDragState = rememberDraggableState { deltaY ->
            if (!homeDragEnabled) return@rememberDraggableState
            if (deltaY < 0f || drawerProgress.value > 0f) {
                downwardDragAccumPx = 0f
                handleDragDelta(deltaY)
            } else if (deltaY > 0f && drawerProgress.value == 0f) {
                downwardDragAccumPx += deltaY
            }
        }

        // Single top-level full-screen root Box owning the ONE root drag pointerInput(Unit) loop.
        // Because this Box NEVER unmounts and NEVER scrolls, closing AppDrawer, closing FolderPopup,
        // or flipping HorizontalPager pages can NEVER cancel an active drag gesture.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        val downPos = down.position
                        val pointerId = down.id

                        val activeLayer = when {
                            latestShowSettings ||
                                latestShowHomeMenu ||
                                showWidgetPicker ||
                                dragController.widgetActionContext != null ||
                                dragController.resizingWidgetId != null ||
                                dragController.activeWidgetMove != null ||
                                dragController.customizeItem != null ||
                                dragController.longPressContext != null -> ActiveDragLayer.BLOCKED
                            latestOpenDrawerFolderId != null -> ActiveDragLayer.DRAWER_FOLDER
                            dragController.openFolderId != null -> ActiveDragLayer.FOLDER
                            latestIsDrawerOpen -> ActiveDragLayer.DRAWER
                            else -> ActiveDragLayer.HOME
                        }

                        val hitResult = dragController.hitTestSourceItem(downPos, activeLayer)
                            ?: return@awaitEachGesture
                        val hitItem = hitResult.info

                        val touchSlop = viewConfiguration.touchSlop
                        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

                        // Wait for longPressTimeoutMillis without consuming events so taps,
                        // HorizontalPager swipes, and AppDrawer swipes work untouched.
                        var abortedEarly = false
                        val longPressWaitResult = withTimeoutOrNull(longPressTimeoutMs) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null ||
                                    !change.pressed ||
                                    event.changes.count { it.pressed } > 1
                                ) {
                                    abortedEarly = true
                                    break
                                }
                                if ((change.position - downPos).getDistance() > touchSlop) {
                                    abortedEarly = true
                                    break
                                }
                            }
                        }
                        if (longPressWaitResult != null || abortedEarly) {
                            return@awaitEachGesture
                        }

                        // Stationary long-press triggered on ANY source (Home, Dock, Folder, Drawer):
                        // Show anchored AppContextPopup immediately without showing the top Remove pill.
                        if (latestHapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        dragController.longPressContext = LongPressContext(
                            source = hitItem.source,
                            item = hitItem.item,
                            app = hitItem.drawerApp ?: hitItem.displayApp,
                            anchorBoundsRoot = hitResult.boundsRoot
                        )

                        var startedDrag = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                                ?: return@awaitEachGesture
                            if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                // Consume Up so releasing after long-press does NOT launch the app.
                                change.consume()
                                return@awaitEachGesture
                            }
                            if ((change.position - downPos).getDistance() > touchSlop) {
                                if (hitItem.source != DragSource.DRAWER && latestLockLayout) {
                                    event.changes.forEach { it.consume() }
                                    while (true) {
                                        val lockedEvent = awaitPointerEvent(PointerEventPass.Initial)
                                        val lockedChange = lockedEvent.changes.firstOrNull { it.id == pointerId }
                                        lockedEvent.changes.forEach { it.consume() }
                                        if (lockedChange == null || !lockedChange.pressed) break
                                    }
                                    return@awaitEachGesture
                                }
                                event.changes.forEach { it.consume() }
                                dragController.longPressContext = null
                                latestCancelInFlightGhostJobs()
                                if (latestHapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (hitItem.source == DragSource.DRAWER) {
                                    latestStartDrawerDrag()
                                } else if (hitItem.source == DragSource.FOLDER) {
                                    latestStartFolderDrag()
                                }
                                val bounds = hitResult.boundsRoot
                                val isFolder = hitItem.item?.type == ItemType.FOLDER
                                val baseIconDp = if (hitItem.source == DragSource.WORKSPACE && latestSettings.homeGridColumns >= 5) {
                                    50f
                                } else {
                                    56f
                                }
                                val iconSizePx = with(density) { (baseIconDp * latestSettings.iconSizeScale).dp.toPx() }
                                val topPadPx = with(density) { (if (isFolder) 6f else 4f).dp.toPx() }
                                val visualCenterX = bounds.center.x
                                val visualCenterY = when (hitItem.source) {
                                    DragSource.DOCK -> bounds.center.y
                                    else -> (bounds.top + topPadPx + iconSizePx / 2f).coerceAtMost(bounds.bottom)
                                }
                                val rawGrab = Offset(
                                    x = (visualCenterX - downPos.x).coerceIn(-iconSizePx * 0.45f, iconSizePx * 0.45f),
                                    y = (visualCenterY - downPos.y).coerceIn(-iconSizePx * 0.45f, iconSizePx * 0.45f)
                                )
                                dragController.beginActiveDrag(
                                    info = hitItem,
                                    pointerRoot = change.position,
                                    grabOffset = if (hitItem.source == DragSource.DRAWER) Offset.Zero else rawGrab,
                                    sourceBoundsRoot = bounds
                                )
                                latestStartGhostPickup()
                                startedDrag = true
                                break
                            }
                        }
                        if (!startedDrag) return@awaitEachGesture

                        // Consume every Move/Up/Cancel event at PointerEventPass.Initial until lift.
                        // Hands off cleanly to the settle animation on normal release; clears on cancel.
                        var handedOffToSettle = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: break
                                event.changes.forEach { it.consume() }
                                if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                    dragController.updateDragPointer(change.position)
                                    val finalDrag = dragController.activeDrag
                                    val finalTarget = dragController.hoveredTarget
                                    if (finalDrag != null) {
                                        handedOffToSettle = true
                                        latestFinishDragWithSettle(finalDrag, finalTarget)
                                    }
                                    break
                                }
                                dragController.updateDragPointer(change.position)
                            }
                        } finally {
                            if (!handedOffToSettle) {
                                latestCancelInFlightGhostJobs()
                                dragController.clearDrag()
                            }
                        }
                    }
                }
                .draggable(
                    orientation = Orientation.Vertical,
                    enabled = homeDragEnabled,
                    state = homeDragState,
                    onDragStopped = { velocityY ->
                        if (drawerProgress.value > 0f) {
                            downwardDragAccumPx = 0f
                            handleDragStopped(velocityY)
                        } else if (downwardDragAccumPx >= swipeDownThresholdPx &&
                            homeDragEnabled &&
                            latestSettings.swipeDownGesture != SwipeDownGesture.NONE
                        ) {
                            downwardDragAccumPx = 0f
                            performSwipeDownGesture()
                        } else {
                            downwardDragAccumPx = 0f
                        }
                    }
                )
        ) {
            // 1. Home Screen (Workspace + Dock + Search Pill)
            HomeScreen(
                workspaceItems = uiState.workspaceItems,
                allApps = uiState.allApps,
                showDock = uiState.settings.showDock,
                dockSlotCount = uiState.settings.dockIconCount,
                showDockBackground = uiState.settings.showDockBackground,
                dockBackgroundOpacity = uiState.settings.dockBackgroundOpacity,
                showAtAGlance = uiState.settings.showAtAGlance,
                useDarkAtAGlanceText = useDarkAtAGlanceText,
                drawerProgressProvider = { drawerProgress.value },
                searchPillShortcut = uiState.settings.searchPillShortcut,
                searchBarProvider = uiState.settings.searchBarProvider,
                settings = uiState.settings,
                dragController = dragController,
                widgetHostManager = viewModel.widgetHostManager,
                onWidgetResizeCommit = { itemId, col, row, sx, sy ->
                    viewModel.resizeWidgetItem(
                        itemId = itemId,
                        newCol = col,
                        newRow = row,
                        newSpanX = sx,
                        newSpanY = sy,
                        columns = uiState.settings.homeGridColumns,
                        rows = uiState.settings.homeGridRows
                    )
                },
                onCurrentPageChange = { currentWorkspacePage = it },
                folderShape = uiState.settings.folderShape,
                hideHomeAppLabels = uiState.settings.hideHomeAppLabels,
                iconSizeScale = uiState.settings.iconSizeScale,
                labelFontScale = uiState.settings.labelFontScale,
                homeGridColumns = uiState.settings.homeGridColumns,
                homeGridRows = uiState.settings.homeGridRows,
                hapticFeedbackEnabled = uiState.settings.hapticFeedbackEnabled,
                isDarkTheme = isDarkTheme,
                homeRevealEvent = homeRevealEvent,
                onRevealEventHandled = viewModel::consumeHomeRevealEvent,
                getCachedIcon = viewModel::getCachedIcon,
                loadIcon = viewModel::loadIcon,
                onAppClick = { app, bounds -> viewModel.launchApp(app, bounds, rootView) },
                onPinnedShortcutClick = { pkg, shortcutId, userHandle, bounds ->
                    PinnedShortcutHelper.launchPinnedShortcut(
                        context = context,
                        pkg = pkg,
                        shortcutId = shortcutId,
                        userHandle = userHandle,
                        sourceBounds = bounds,
                        anchorView = rootView
                    )
                },
                onAtAGlanceClick = { SearchIntents.openCalendar(context) },
                onRefreshWeather = { viewModel.refreshWeather(force = true) },
                onRefreshChargeTime = { viewModel.batteryMonitor.refreshChargeTime() },
                onTurnOffTorch = { viewModel.turnOffTorchOrDemo() },
                onAddHydrationGlass = { viewModel.logHydrationGlass() },
                onUndoHydrationGlass = { viewModel.undoHydrationGlass() },
                onSnoozeHydration15m = { viewModel.snoozeHydration15Min() },
                onResetHydrationToday = { viewModel.resetHydrationToday() },
                onOpenHydrationSettings = {
                    settingsInitialCategory = SettingsCategory.AT_A_GLANCE
                    showSettings = true
                },
                onEmptySpaceLongPress = { showHomeMenu = true },
                onEmptySpaceDoubleTap = {
                    when (uiState.settings.doubleTapGesture) {
                        DoubleTapGesture.LOCK_SCREEN -> {
                            val triggered = ScreenOffController.triggerScreenOff(
                                context = context,
                                method = uiState.settings.screenOffMethod
                            )
                            if (!triggered) {
                                showScreenOffSetupDialog = true
                            }
                        }
                        DoubleTapGesture.OPEN_APP_SEARCH -> openDrawer(requestSearchFocus = true)
                        DoubleTapGesture.NONE -> Unit
                    }
                },
                onSearchClick = {
                    SearchIntents.openSearch(
                        context = context,
                        provider = uiState.settings.searchBarProvider,
                        fallbackOpenDrawerSearch = { openDrawer(requestSearchFocus = true) }
                    )
                },
                onVoiceClick = { SearchIntents.openVoiceSearch(context) },
                onLensClick = { SearchIntents.openVisualSearch(context) },
                onShortcutClick = { shortcut -> SearchIntents.openPillShortcut(context, shortcut) },
                modifier = Modifier
                    .graphicsLayer {
                        val isDraggingFromDrawer = dragController.isDrawerDragActive
                        val progress = if (isDraggingFromDrawer) 0f else drawerProgress.value.coerceIn(0f, 1f)
                        val menuScale = if (showHomeMenu) 0.94f else 1f
                        val scale = lerp(1f, 0.92f, progress) * menuScale
                        scaleX = scale
                        scaleY = scale
                        alpha = lerp(1f, 0f, (progress * 1.15f).coerceIn(0f, 1f))
                    }
            )

            // 2. App Drawer (root pointerInput owns active drags, so closing Drawer never cancels)
            if (isDrawerVisible && !dragController.isDrawerDragActive) {
                val statusBarHeightDp = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
                val drawerBackdropColor by animateColorAsState(
                    targetValue = when {
                        isDarkTheme && blurActive -> ComposeColor.Black.copy(alpha = 0.14f)
                        isDarkTheme -> ComposeColor(0xFF1A1E26).copy(alpha = 0.56f)
                        blurActive -> ComposeColor(0xFFE8ECF4).copy(alpha = 0.18f)
                        else -> ComposeColor(0xFFE8ECF4).copy(alpha = 0.48f)
                    },
                    animationSpec = tween(durationMillis = 220),
                    label = "drawerBackdropColor"
                )
                val statusStripTopColor by animateColorAsState(
                    targetValue = if (isDarkTheme) {
                        ComposeColor.Black.copy(alpha = 0.42f)
                    } else {
                        ComposeColor.White.copy(alpha = 0.36f)
                    },
                    animationSpec = tween(durationMillis = 220),
                    label = "statusStripTop"
                )
                val statusStripMidColor by animateColorAsState(
                    targetValue = if (isDarkTheme) {
                        ComposeColor.Black.copy(alpha = 0.14f)
                    } else {
                        ComposeColor.White.copy(alpha = 0.12f)
                    },
                    animationSpec = tween(durationMillis = 220),
                    label = "statusStripMid"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = drawerProgress.value.coerceIn(0f, 1f)
                        }
                        .background(drawerBackdropColor)
                )

                // Theme-matched translucent gradient behind the top status bar strip so icons
                // stay razor-sharp above the rounded App Drawer sheet.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarHeightDp + 28.dp)
                        .graphicsLayer {
                            alpha = drawerProgress.value.coerceIn(0f, 1f)
                        }
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    statusStripTopColor,
                                    statusStripMidColor,
                                    ComposeColor.Transparent
                                )
                            )
                        )
                )

                AppDrawerSheet(
                    apps = uiState.filteredApps,
                    suggestedApps = uiState.suggestedApps,
                    searchQuery = uiState.searchQuery,
                    isLoading = uiState.isLoading,
                    enableBlur = blurActive,
                    sheetOpacity = uiState.settings.drawerSheetOpacity,
                    showSearchBar = uiState.settings.showDrawerSearchBar,
                    showSuggestedApps = uiState.settings.showSuggestedApps,
                    gridColumns = uiState.settings.drawerGridColumns,
                    hideAppLabels = uiState.settings.hideAppLabels,
                    drawerFolders = uiState.settings.drawerFolders,
                    folderShape = uiState.settings.folderShape,
                    showSectionHeaders = uiState.settings.showDrawerSectionHeaders,
                    onDrawerFolderClick = { folder ->
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        openDrawerFolderId = folder.id
                    },
                    gridState = gridState,
                    focusRequester = searchFocusRequester,
                    progressProvider = { drawerProgress.value },
                    dragController = dragController,
                    isDarkTheme = isDarkTheme,
                    hapticFeedbackEnabled = uiState.settings.hapticFeedbackEnabled,
                    onDragDeltaPx = handleDragDelta,
                    onDragStopped = handleDragStopped,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onClearSearch = viewModel::clearSearchQuery,
                    onSearchSubmit = {
                        keyboardController?.hide()
                        val finishDrawerLaunch = {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                        val firstMatch = uiState.filteredApps.firstOrNull()
                        if (firstMatch != null) {
                            if (viewModel.launchApp(firstMatch, topQuickLaunchBounds, rootView)) {
                                finishDrawerLaunch()
                            }
                        } else {
                            val trimmed = uiState.searchQuery.trim()
                            val topShortcut = universalSearchResults.shortcuts.firstOrNull()
                            val topSetting = universalSearchResults.settings.firstOrNull()
                            val topEvent = universalSearchResults.calendarEvents.firstOrNull()
                            val topContact = universalSearchResults.contacts.firstOrNull()
                            when {
                                topShortcut != null -> {
                                    if (viewModel.shortcutSearchCache.launchShortcut(context, topShortcut, null, rootView)) {
                                        finishDrawerLaunch()
                                    }
                                }
                                topSetting != null -> {
                                    if (UniversalSearchProvider.launchSetting(context, topSetting)) {
                                        finishDrawerLaunch()
                                    }
                                }
                                topEvent != null -> {
                                    UniversalSearchProvider.launchCalendarEvent(context, topEvent)
                                    finishDrawerLaunch()
                                }
                                topContact != null -> {
                                    if (UniversalSearchProvider.openContact(context, topContact)) {
                                        finishDrawerLaunch()
                                    }
                                }
                                trimmed.isNotEmpty() -> {
                                    if (UniversalSearchProvider.launchWebSearch(context, trimmed)) {
                                        finishDrawerLaunch()
                                    }
                                }
                            }
                        }
                    },
                    onVoiceClick = {
                        if (speechAvailable) {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Search apps & more")
                            }
                            runCatching {
                                voiceSearchLauncher.launch(intent)
                            }.onFailure {
                                SearchIntents.openVoiceSearch(context)
                            }
                        }
                    },
                    universalResults = universalSearchResults,
                    showVoiceButton = speechAvailable,
                    onShortcutClick = { shortcut, bounds ->
                        if (viewModel.shortcutSearchCache.launchShortcut(context, shortcut, bounds, rootView)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onSettingClick = { setting ->
                        if (UniversalSearchProvider.launchSetting(context, setting)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onCalendarEventClick = { event ->
                        UniversalSearchProvider.launchCalendarEvent(context, event)
                        if (uiState.settings.stayInDrawerAfterAppLaunch) {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            isDrawerSearchFocused = false
                        } else {
                            closeDrawer(clearQuery = true)
                        }
                    },
                    onContactClick = { contact ->
                        if (UniversalSearchProvider.openContact(context, contact)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onContactCallClick = { number ->
                        if (UniversalSearchProvider.dialContact(context, number)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onContactMessageClick = { number ->
                        if (UniversalSearchProvider.messageContact(context, number)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onDeepLinkClick = { target ->
                        if (UniversalSearchProvider.launchDeepLink(context, target, uiState.searchQuery)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onTopMatchBoundsChanged = { bounds ->
                        topQuickLaunchBounds = bounds
                    },
                    onSearchFocusChanged = { focused ->
                        isDrawerSearchFocused = focused
                    },
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                    onAppClick = { app, bounds ->
                        if (viewModel.launchApp(app, bounds, rootView)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    }
                )
            }

            // 3. In-tree Open Folder Overlay (fades to alpha = 0f during drag-out without unmounting)
            openFolderEntity?.let { folder ->
                val folderChildren = remember(uiState.workspaceItems, folder.id) {
                    uiState.workspaceItems
                        .filter { it.folderId == folder.id.toString() }
                        .distinctBy { "${it.packageName.orEmpty()}::${it.activityName.orEmpty()}::${it.shortcutId.orEmpty()}" }
                }
                FolderPopup(
                    folderItem = folder,
                    childItems = folderChildren,
                    allApps = uiState.allApps,
                    dragController = dragController,
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                    onDismiss = { dragController.openFolderId = null },
                    onAppClick = { app, bounds -> viewModel.launchApp(app, bounds, rootView) },
                    onPinnedShortcutClick = { pkg, shortcutId, userHandle, bounds ->
                        PinnedShortcutHelper.launchPinnedShortcut(
                            context = context,
                            pkg = pkg,
                            shortcutId = shortcutId,
                            userHandle = userHandle,
                            sourceBounds = bounds,
                            anchorView = rootView
                        )
                    },
                    onTitlePersist = { folderId, newTitle ->
                        viewModel.renameFolder(folderId, newTitle)
                    },
                    blurEnabled = uiState.settings.folderBlurEnabled,
                    folderGridSetting = uiState.settings.folderInnerGrid,
                    labelFontScale = uiState.settings.labelFontScale,
                    hapticFeedbackEnabled = uiState.settings.hapticFeedbackEnabled
                )
            }

            // 3B. In-tree App Drawer Folder Overlay (reuses FolderPopup smoothly without mutating Room)
            openDrawerFolder?.let { drawerFolder ->
                val drawerFolderEntity = remember(drawerFolder.id, drawerFolder.name) {
                    WorkspaceItemEntity(
                        id = -1,
                        type = ItemType.FOLDER,
                        pageIndex = 0,
                        cellX = 0,
                        cellY = 0,
                        container = ContainerType.WORKSPACE,
                        folderName = drawerFolder.name,
                        isCoverMode = false
                    )
                }
                val drawerFolderChildren = remember(
                    drawerFolder.id,
                    drawerFolder.appComponentKeys,
                    uiState.allApps,
                    uiState.settings.hiddenAppComponentKeys
                ) {
                    val hidden = uiState.settings.hiddenAppComponentKeys
                    val appsByKey = uiState.allApps.associateBy { it.componentKey }
                    drawerFolder.appComponentKeys
                        .filter { it !in hidden }
                        .mapNotNull { appsByKey[it] }
                        .mapIndexed { idx, app ->
                            WorkspaceItemEntity(
                                id = -100 - idx,
                                type = ItemType.APP,
                                pageIndex = 0,
                                cellX = idx,
                                cellY = 0,
                                container = ContainerType.WORKSPACE,
                                packageName = app.packageName,
                                activityName = app.activityName,
                                folderId = "-1"
                            )
                        }
                }
                FolderPopup(
                    folderItem = drawerFolderEntity,
                    childItems = drawerFolderChildren,
                    allApps = uiState.allApps,
                    dragController = dragController,
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                    onDismiss = { openDrawerFolderId = null },
                    onAppClick = { app, bounds ->
                        if (viewModel.launchApp(app, bounds, rootView)) {
                            if (uiState.settings.stayInDrawerAfterAppLaunch) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                isDrawerSearchFocused = false
                            } else {
                                closeDrawer(clearQuery = true)
                            }
                        }
                    },
                    onTitlePersist = { _, newTitle ->
                        viewModel.renameDrawerFolder(drawerFolder.id, newTitle)
                    },
                    blurEnabled = uiState.settings.folderBlurEnabled,
                    folderGridSetting = uiState.settings.folderInnerGrid,
                    labelFontScale = uiState.settings.labelFontScale,
                    hapticFeedbackEnabled = uiState.settings.hapticFeedbackEnabled,
                    isDrawerFolder = true
                )
            }

            // 4. Stock Android 17 Adaptive Context Popup (1-Card vs 3-Tier Stacked Layout)
            val activeLongPress = dragController.longPressContext
            if (activeLongPress != null && !dragController.isDragging) {
                AppContextPopup(
                    contextState = activeLongPress,
                    onDismiss = { dragController.longPressContext = null },
                    onAppInfoClick = {
                        val pkg = activeLongPress.packageName
                        if (!pkg.isNullOrBlank()) {
                            AppUninstallHelper.openAppInfo(context, pkg)
                        }
                        dragController.longPressContext = null
                    },
                    onRemoveClick = {
                        activeLongPress.item?.let { viewModel.removeWorkspaceItem(it) }
                        dragController.longPressContext = null
                    },
                    onUninstallClick = {
                        val pkg = activeLongPress.packageName
                        if (!pkg.isNullOrBlank()) {
                            AppUninstallHelper.uninstallApp(
                                context = context,
                                packageName = pkg,
                                userHandle = activeLongPress.app?.userHandle,
                                knownCanUninstall = activeLongPress.app?.canUninstall
                            )
                        }
                        dragController.longPressContext = null
                    },
                    onCustomizeClick = {
                        activeLongPress.item?.let { dragController.customizeItem = it }
                        dragController.longPressContext = null
                    },
                    onCoverModeToggle = {
                        activeLongPress.item?.let { target ->
                            viewModel.updateWorkspaceItem(
                                target.copy(isCoverMode = !target.isCoverMode)
                            )
                        }
                        dragController.longPressContext = null
                    },
                    onAddToHomeClick = {
                        val app = activeLongPress.app
                        if (app != null) {
                            viewModel.addAppToHomeFirstAvailable(
                                app = app,
                                columns = uiState.settings.homeGridColumns,
                                rows = uiState.settings.homeGridRows
                            )
                            closeDrawer(clearQuery = true, useRevealSpring = true)
                        }
                        dragController.longPressContext = null
                    },
                    onPinShortcutClick = { shortcutId, label ->
                        val pkg = activeLongPress.packageName
                        if (!pkg.isNullOrBlank()) {
                            viewModel.addShortcutToHomeFirstAvailable(
                                packageName = pkg,
                                activityName = activeLongPress.app?.activityName,
                                shortcutId = shortcutId,
                                label = label,
                                columns = uiState.settings.homeGridColumns,
                                rows = uiState.settings.homeGridRows
                            )
                            if (isDrawerOpenOrOpening) {
                                closeDrawer(clearQuery = true, useRevealSpring = true)
                            }
                        }
                        dragController.longPressContext = null
                    },
                    onWidgetsClick = { providers ->
                        val pkg = activeLongPress.packageName
                        val appLabel = activeLongPress.app?.label ?: pkg.orEmpty()
                        if (!pkg.isNullOrBlank() && providers.isNotEmpty()) {
                            widgetPickerFilterPkg = pkg
                            widgetPickerFilterLabel = appLabel
                            showWidgetPicker = true
                        }
                        dragController.longPressContext = null
                    },
                    notificationBadge = NotificationBadgeStore.badgeForPackage(
                        badgesByPackage,
                        activeLongPress.packageName
                    ),
                    showNotificationPreview = uiState.settings.showNotificationPreviewInPopup,
                    hapticFeedbackEnabled = uiState.settings.hapticFeedbackEnabled,
                    blurEnabled = blurActive,
                    modifier = Modifier.zIndex(85f)
                )
            }

            // 4b. Stock Android 17 Searchable Grouped Widget Picker
            if (showWidgetPicker) {
                WidgetPickerSheet(
                    gridColumns = uiState.settings.homeGridColumns,
                    gridRows = uiState.settings.homeGridRows,
                    initialPackageFilter = widgetPickerFilterPkg,
                    initialAppLabel = widgetPickerFilterLabel,
                    onWidgetSelected = { info ->
                        val targetPage = currentWorkspacePage
                        showWidgetPicker = false
                        widgetPickerFilterPkg = null
                        widgetPickerFilterLabel = null
                        if (isDrawerOpenOrOpening) {
                            closeDrawer(clearQuery = true, immediate = true)
                        }
                        onRequestAddWidget(
                            info,
                            targetPage,
                            uiState.settings.homeGridColumns,
                            uiState.settings.homeGridRows,
                            dragController.widgetCellWidthDp,
                            dragController.widgetCellHeightDp
                        )
                    },
                    onDismissRequest = {
                        showWidgetPicker = false
                        widgetPickerFilterPkg = null
                        widgetPickerFilterLabel = null
                    }
                )
            }

            // 4c. Placed Widget Long-Press Action Menu (Resize / Configure / Move / Remove)
            val activeWidgetCtx = dragController.widgetActionContext
            if (activeWidgetCtx != null) {
                val info = remember(activeWidgetCtx.item.appWidgetId) {
                    viewModel.widgetHostManager.getAppWidgetInfo(activeWidgetCtx.item.appWidgetId)
                }
                val canResize = info != null && viewModel.widgetHostManager.getResizeLimits(
                    info = info,
                    maxCols = uiState.settings.homeGridColumns,
                    maxRows = uiState.settings.homeGridRows,
                    cellWidthDp = dragController.widgetCellWidthDp,
                    cellHeightDp = dragController.widgetCellHeightDp
                ).isResizable
                val canReconfigure = info != null && viewModel.widgetHostManager.isReconfigurable(info)

                WidgetActionPopup(
                    anchorBoundsRoot = activeWidgetCtx.anchorBoundsRoot,
                    canResize = canResize && !uiState.settings.lockDesktopLayout,
                    canReconfigure = canReconfigure,
                    onResizeClick = {
                        dragController.widgetActionContext = null
                        dragController.resizingWidgetId = activeWidgetCtx.item.id
                    },
                    onConfigureClick = {
                        dragController.widgetActionContext = null
                        onRequestReconfigureWidget(activeWidgetCtx.item.appWidgetId)
                    },
                    onMoveClick = {
                        dragController.widgetActionContext = null
                        if (uiState.settings.lockDesktopLayout) {
                            Toast.makeText(context, "Desktop layout is locked", Toast.LENGTH_SHORT).show()
                        } else {
                            dragController.activeWidgetMove = ActiveWidgetMove(
                                item = activeWidgetCtx.item,
                                targetPage = activeWidgetCtx.item.pageIndex,
                                targetCol = activeWidgetCtx.item.cellX,
                                targetRow = activeWidgetCtx.item.cellY,
                                isValidTarget = true
                            )
                        }
                    },
                    onRemoveClick = {
                        dragController.widgetActionContext = null
                        if (uiState.settings.lockDesktopLayout) {
                            Toast.makeText(context, "Desktop layout is locked", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.removeWorkspaceItem(activeWidgetCtx.item)
                        }
                    },
                    onDismiss = { dragController.widgetActionContext = null },
                    blurEnabled = blurActive,
                    modifier = Modifier.zIndex(86f)
                )
            }

            // 4d. Widget Move Mode Interactive Drag Overlay
            val widgetMove = dragController.activeWidgetMove
            if (widgetMove != null) {
                val latestItems by rememberUpdatedState(uiState.workspaceItems)
                val latestCols by rememberUpdatedState(uiState.settings.homeGridColumns)
                val latestRows by rememberUpdatedState(uiState.settings.homeGridRows)
                val latestMove by rememberUpdatedState(widgetMove)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(88f)
                        .pointerInput(widgetMove.item.id) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    dragController.activeWidgetMove = latestMove.copy(
                                        pointerRoot = startOffset
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pt = change.position
                                    val move = latestMove
                                    val overRemove = dragController.removeBoundsRoot
                                        ?.inflate(28f)
                                        ?.contains(pt) == true
                                    val activePage = dragController.activeScrollTargetPage
                                        ?: dragController.currentWorkspacePage
                                    if (overRemove) {
                                        dragController.activeWidgetMove = move.copy(
                                            pointerRoot = pt,
                                            isOverRemove = true
                                        )
                                    } else {
                                        val snapped = dragController.computeWidgetDropCell(
                                            pointRoot = pt,
                                            page = activePage,
                                            spanX = move.item.spanX,
                                            spanY = move.item.spanY
                                        )
                                        if (snapped != null) {
                                            val valid = WorkspaceGridOccupancy.canPlaceSpan(
                                                items = latestItems,
                                                page = activePage,
                                                col = snapped.first,
                                                row = snapped.second,
                                                spanX = move.item.spanX,
                                                spanY = move.item.spanY,
                                                maxCols = latestCols,
                                                maxRows = latestRows,
                                                excludeItemId = move.item.id
                                            )
                                            dragController.activeWidgetMove = move.copy(
                                                pointerRoot = pt,
                                                targetPage = activePage,
                                                targetCol = snapped.first,
                                                targetRow = snapped.second,
                                                isValidTarget = valid,
                                                isOverRemove = false
                                            )
                                        } else {
                                            dragController.activeWidgetMove = move.copy(
                                                pointerRoot = pt,
                                                targetPage = activePage,
                                                isOverRemove = false
                                            )
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val finalMove = latestMove
                                    if (finalMove.isOverRemove) {
                                        viewModel.removeWorkspaceItem(finalMove.item)
                                    } else if (finalMove.isValidTarget) {
                                        dragController.markPendingDropPage(finalMove.targetPage)
                                        viewModel.moveWidgetItem(
                                            item = finalMove.item,
                                            targetPage = finalMove.targetPage,
                                            targetCol = finalMove.targetCol,
                                            targetRow = finalMove.targetRow,
                                            columns = latestCols,
                                            rows = latestRows
                                        )
                                    }
                                    dragController.activeWidgetMove = null
                                },
                                onDragCancel = {
                                    dragController.activeWidgetMove = null
                                }
                            )
                        }
                ) {
                    // Bottom helper pill with Cancel / Done button
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 104.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(50)
                            )
                            .border(
                                width = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Drag widget to move (${widgetMove.item.spanX} × ${widgetMove.item.spanY})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { dragController.activeWidgetMove = null }
                        )
                    }
                }
            }

            // 5. Per-item Customize Bottom Sheet
            dragController.customizeItem?.let { target ->
                val liveItem = uiState.workspaceItems.find { it.id == target.id } ?: target
                AppCustomizeSheet(
                    item = liveItem,
                    onDismissRequest = { dragController.customizeItem = null },
                    onCustomLabelChange = { newLabel ->
                        if (liveItem.type == ItemType.FOLDER) {
                            viewModel.renameFolder(liveItem.id, newLabel)
                        } else {
                            viewModel.updateWorkspaceItem(
                                liveItem.copy(customLabel = newLabel.ifBlank { null })
                            )
                        }
                    },
                    onCoverModeChange = { coverMode ->
                        viewModel.updateWorkspaceItem(liveItem.copy(isCoverMode = coverMode))
                    }
                )
            }

            // 6. Empty-space Home Long-Press Menu
            HomeLongPressMenu(
                visible = showHomeMenu,
                blurEnabled = blurActive,
                onDismiss = { showHomeMenu = false },
                onWallpaperClick = { SearchIntents.openWallpaperPicker(context) },
                onWidgetsClick = {
                    widgetPickerFilterPkg = null
                    widgetPickerFilterLabel = null
                    showWidgetPicker = true
                },
                onHomeSettingsClick = {
                    settingsInitialCategory = null
                    showSettings = true
                }
            )

            // 7. Settings Hub
            val settingsAnimMs = motion.settingsTransitionDurationMs()
            AnimatedVisibility(
                visible = showSettings,
                enter = slideInVertically(
                    initialOffsetY = { it / 12 },
                    animationSpec = tween(durationMillis = settingsAnimMs)
                ) + fadeIn(animationSpec = tween(durationMillis = settingsAnimMs)),
                exit = slideOutVertically(
                    targetOffsetY = { it / 14 },
                    animationSpec = tween(durationMillis = settingsAnimMs)
                ) + fadeOut(animationSpec = tween(durationMillis = settingsAnimMs))
            ) {
                SettingsScreen(
                    settings = uiState.settings,
                    isSystemBlurSupported = isSystemBlurSupported,
                    initialCategory = settingsInitialCategory,
                    onBack = {
                        showSettings = false
                        settingsInitialCategory = null
                    },
                    onSetEnableBlur = viewModel::setEnableBackgroundBlur,
                    onSetDrawerBlurRadiusPx = viewModel::setDrawerBlurRadiusPx,
                    onSetDrawerOpacity = viewModel::setDrawerSheetOpacity,
                    onSetShowDrawerSearchBar = viewModel::setShowDrawerSearchBar,
                    onSetAutoOpenKeyboardInDrawer = viewModel::setAutoOpenKeyboardInDrawer,
                    onSetShowSuggestedApps = viewModel::setShowSuggestedApps,
                    onSetDrawerGridColumns = viewModel::setDrawerGridColumns,
                    onSetShowDrawerSectionHeaders = viewModel::setShowDrawerSectionHeaders,
                    onSetHideDrawerLabels = viewModel::setHideAppLabels,
                    onSetHiddenAppComponentKeys = viewModel::setHiddenAppComponentKeys,
                    onSetShowHiddenAppsInSearch = viewModel::setShowHiddenAppsInSearch,
                    onSaveDrawerFolder = viewModel::upsertDrawerFolder,
                    onDeleteDrawerFolder = viewModel::deleteDrawerFolder,
                    onSetSearchContactsInDrawer = viewModel::setSearchContactsInDrawer,
                    onSetStayInDrawerAfterAppLaunch = viewModel::setStayInDrawerAfterAppLaunch,
                    onSetLauncherFont = viewModel::setLauncherFont,
                    onImportCustomFont = { uri, cb -> viewModel.importCustomFont(context, uri, cb) },
                    onDeleteCustomFont = { entry -> viewModel.deleteCustomFont(context, entry) },
                    onSetAnimationSpeed = viewModel::setAnimationSpeed,
                    onSetVisualEffectsMode = viewModel::setVisualEffectsMode,
                    displayRefreshProfile = displayRefreshProfile,
                    performanceTierLabel = "${performanceProfile.tier.displayName} (${performanceProfile.reason})",
                    onSetScreenOffMethod = viewModel::setScreenOffMethod,
                    onSetShowDock = viewModel::setShowDock,
                    onSetDockIconCount = viewModel::setDockIconCount,
                    onSetShowDockBackground = viewModel::setShowDockBackground,
                    onSetDockBackgroundOpacity = viewModel::setDockBackgroundOpacity,
                    onSetSearchPillShortcut = viewModel::setSearchPillShortcut,
                    onSetSearchBarProvider = viewModel::setSearchBarProvider,
                    onSetSwipeableDockPagesEnabled = viewModel::setSwipeableDockPagesEnabled,
                    onSetDockPageCount = viewModel::setDockPageCount,
                    onSetNotificationBadgeStyle = viewModel::setNotificationBadgeStyle,
                    onSetShowBadgesInAppDrawer = viewModel::setShowBadgesInAppDrawer,
                    onSetShowNotificationPreviewInPopup = viewModel::setShowNotificationPreviewInPopup,
                    onSetThemedIconsEnabled = viewModel::setThemedIconsEnabled,
                    onSetThemedIconsInAppDrawer = viewModel::setThemedIconsInAppDrawer,
                    onSetThemedIconFallbackEnabled = viewModel::setThemedIconFallbackEnabled,
                    previewApps = remember(uiState.dockApps, uiState.allApps) {
                        uiState.dockApps.ifEmpty { uiState.allApps }.take(5)
                    },
                    allApps = uiState.allApps,
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                    onSetSwipeDownGesture = viewModel::setSwipeDownGesture,
                    onSetDoubleTapGesture = viewModel::setDoubleTapGesture,
                    onSetShowAtAGlance = viewModel::setShowAtAGlance,
                    onSetHideHomeLabels = viewModel::setHideHomeAppLabels,
                    onSetHomeGridColumns = viewModel::setHomeGridColumns,
                    onSetIconSizeScale = viewModel::setIconSizeScale,
                    onSetLabelFontScale = viewModel::setLabelFontScale,
                    onSetLockDesktopLayout = viewModel::setLockDesktopLayout,
                    onSetFolderShape = viewModel::setFolderShape,
                    onSetFolderInnerGrid = viewModel::setFolderInnerGrid,
                    onSetFolderBlurEnabled = viewModel::setFolderBlurEnabled,
                    onSetWidgetCornerRadiusDp = viewModel::setWidgetCornerRadiusDp,
                    onSetWidgetPaddingDp = viewModel::setWidgetPaddingDp,
                    onOpenWidgetPicker = {
                        showSettings = false
                        widgetPickerFilterPkg = null
                        widgetPickerFilterLabel = null
                        showWidgetPicker = true
                    },
                    onSetHapticFeedbackEnabled = viewModel::setHapticFeedbackEnabled,
                    onSetStatusBarIconTint = viewModel::setStatusBarIconTint,
                    glanceActions = remember(viewModel, context) {
                        AtAGlanceSettingsActions(
                            onSetShowAtAGlance = viewModel::setShowAtAGlance,
                            onSetWeatherEnabled = viewModel::setGlanceWeatherEnabled,
                            onSetTempUnitFahrenheit = viewModel::setGlanceTempUnitFahrenheit,
                            onSetTextTone = viewModel::setAtAGlanceTextTone,
                            onSetGreetingEnabled = viewModel::setGreetingEnabled,
                            onSetGreetingUserName = viewModel::setGreetingUserName,
                            onSetShowTimeInAtAGlance = viewModel::setShowTimeInAtAGlance,
                            onRefreshWeather = { viewModel.refreshWeather(force = true) },
                            onSaveManualCity = { city ->
                                viewModel.saveManualCityAndFetch(city) { result ->
                                    result.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "City not found",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onSuccess { w ->
                                        Toast.makeText(
                                            context,
                                            "Updated weather for ${w.city}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onClearManualCity = viewModel::clearManualCityAndFetchAuto,
                            onSetMusicEnabled = viewModel::setGlanceMusicEnabled,
                            onSetDeliveryEnabled = viewModel::setGlanceDeliveryEnabled,
                            onSetDeliverySwiggy = viewModel::setDeliverySwiggyEnabled,
                            onSetDeliveryZomato = viewModel::setDeliveryZomatoEnabled,
                            onSetDeliveryBlinkit = viewModel::setDeliveryBlinkitEnabled,
                            onSetDeliveryZepto = viewModel::setDeliveryZeptoEnabled,
                            onSetDeliveryUber = viewModel::setDeliveryUberEnabled,
                            onSetMapsEnabled = viewModel::setGlanceMapsEnabled,
                            onSetCalendarEnabled = viewModel::setGlanceCalendarEnabled,
                            onSetCalendarLookahead = viewModel::setCalendarLookaheadHours,
                            onRefreshCalendar = viewModel::refreshCalendarNow,
                            onSetAlarmEnabled = viewModel::setGlanceAlarmEnabled,
                            onSetAlarmWindow = viewModel::setAlarmShowWindowHours,
                            onSetTorchEnabled = viewModel::setGlanceTorchEnabled,
                            onSetBatteryEnabled = viewModel::setGlanceBatteryEnabled,
                            onSetLowBatteryThreshold = viewModel::setLowBatteryThreshold,
                            onSetShowChargingCard = viewModel::setShowChargingCard,
                            onSetHydrationEnabled = viewModel::setHydrationEnabled,
                            onSetHydrationDailyGoalMl = viewModel::setHydrationDailyGoalMl,
                            onSetHydrationGlassSizeMl = viewModel::setHydrationGlassSizeMl,
                            onSetHydrationIntervalMin = viewModel::setHydrationIntervalMinutes,
                            onSetHydrationStartHour = viewModel::setHydrationStartHour,
                            onSetHydrationEndHour = viewModel::setHydrationEndHour,
                            onSetHydrationAlwaysShow = viewModel::setHydrationAlwaysShowCard,
                            onLogHydrationGlass = viewModel::logHydrationGlass,
                            onResetHydrationToday = viewModel::resetHydrationToday,
                            onOpenPermissionsSetup = { showPermissionsSetup = true }
                        )
                    },
                    backupActions = remember(viewModel) {
                        BackupRestoreActions(
                            onExportBackup = viewModel::exportBackup,
                            onValidateBackup = viewModel::validateBackup,
                            onApplyBackup = viewModel::applyBackup
                        )
                    },
                    isDefaultHome = isDefaultHome,
                    onDefaultHomeClick = requestDefaultHome
                )
            }

            if (showDefaultHomePrompt && !showPermissionsSetup) {
                DefaultHomePromptDialog(
                    onSetAsDefault = {
                        viewModel.setHasPromptedDefaultHome(true)
                        showDefaultHomePrompt = false
                        requestDefaultHome()
                    },
                    onNotNow = {
                        viewModel.setHasPromptedDefaultHome(true)
                        showDefaultHomePrompt = false
                    }
                )
            }

            AnimatedVisibility(
                visible = showPermissionsSetup,
                enter = fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = fadeOut(animationSpec = tween(durationMillis = 160)),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(120f)
            ) {
                PermissionsSetupScreen(
                    onPermissionsGranted = {
                        LauncherNotificationListenerService.requestRebindIfEnabled(context)
                        viewModel.refreshCalendarNow()
                        viewModel.refreshWeather(force = false)
                    },
                    onFinished = {
                        viewModel.setHasCompletedPermissionSetup(true)
                        showPermissionsSetup = false
                        if (!showSettings && !isDefaultHome && !uiState.settings.hasPromptedDefaultHome) {
                            showDefaultHomePrompt = true
                        }
                    }
                )
            }

            if (showScreenOffSetupDialog) {
                val isAdminMode = uiState.settings.screenOffMethod == ScreenOffMethod.DEVICE_ADMIN
                AlertDialog(
                    onDismissRequest = { showScreenOffSetupDialog = false },
                    title = {
                        Text(
                            if (isAdminMode) "Enable Device Admin"
                            else "Allow Modify System Settings"
                        )
                    },
                    text = {
                        Text(
                            if (isAdminMode) {
                                "To lock instantly on double-tap, enable Device Admin. Android will require your PIN/pattern on next unlock, and Device Admin must be disabled before uninstalling Glide Launcher."
                            } else {
                                "Banking-Safe Screen Timeout temporarily lowers screen timeout to 1 second on a black screen and restores your original timeout automatically—keeping fingerprint/face unlock and banking apps like BHIM & SBI YONO working cleanly."
                            }
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showScreenOffSetupDialog = false
                                if (isAdminMode) {
                                    ScreenOffController.openDeviceAdminActivation(context)
                                } else {
                                    ScreenOffController.openWriteSettingsScreen(context)
                                }
                            }
                        ) {
                            Text(if (isAdminMode) "Enable Device Admin" else "Grant Permission")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showScreenOffSetupDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(95f)
                    .padding(bottom = 84.dp)
            )

            // 8a. Top "Remove" Pill — LAST child inside root Box (never clipped!)
            //     Uses exact same 120ms fade/scale timing as the Workspace drag border & At a Glance fade.
            val showRemovePill = (dragController.isDragging &&
                dragController.activeDrag?.source != DragSource.DRAWER) ||
                dragController.activeWidgetMove != null
            AnimatedVisibility(
                visible = showRemovePill,
                enter = fadeIn(animationSpec = tween(durationMillis = 120)) +
                    scaleIn(initialScale = 0.88f, animationSpec = tween(durationMillis = 120)),
                exit = fadeOut(animationSpec = tween(durationMillis = 120)) +
                    scaleOut(targetScale = 0.88f, animationSpec = tween(durationMillis = 120)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(90f)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            ) {
                DisposableEffect(Unit) {
                    onDispose {
                        dragController.removeBoundsRoot = null
                    }
                }
                val isHovered = dragController.isRemoveHovered() ||
                    dragController.activeWidgetMove?.isOverRemove == true
                val pillBaseColor by animateColorAsState(
                    targetValue = if (isHovered) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                    },
                    animationSpec = tween(durationMillis = 150),
                    label = "removePillBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isHovered) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    animationSpec = tween(durationMillis = 150),
                    label = "removePillContent"
                )
                val pillBorderColor by animateColorAsState(
                    targetValue = if (isHovered) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    },
                    animationSpec = tween(durationMillis = 150),
                    label = "removePillBorder"
                )

                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .background(pillBaseColor, shape = RoundedCornerShape(50))
                        .border(
                            width = 1.dp,
                            color = pillBorderColor,
                            shape = RoundedCornerShape(50)
                        )
                        .onGloballyPositioned { coords ->
                            dragController.removeBoundsRoot = coords.boundsInRoot()
                        }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Remove",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = contentColor
                    )
                }
            }

            // 8b. Unclipped Floating Dragged Icon Overlay — VERY LAST child of root Box.
            //     During active drag: tracks live `ghostCenterRoot` 1:1 with ZERO lag inside graphicsLayer.
            //     During settle: glides cleanly to exact destination cell center (or shrinks into × Remove).
            val activeDragOverlay = dragController.activeDrag
            if (activeDragOverlay != null) {
                val baseIconDp = if (activeDragOverlay.source == DragSource.WORKSPACE &&
                    uiState.settings.homeGridColumns >= 5
                ) {
                    50f
                } else {
                    56f
                }
                val iconSizeDp = (baseIconDp * uiState.settings.iconSizeScale).dp
                val maxShadowPx = with(density) { 12.dp.toPx() }
                val ghostShadowShape = when (activeDragOverlay.item?.type) {
                    ItemType.FOLDER -> when (uiState.settings.folderShape) {
                        "Squircle" -> RoundedCornerShape(16.dp)
                        "Rounded Square" -> RoundedCornerShape(10.dp)
                        "Teardrop" -> RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 6.dp
                        )
                        else -> CircleShape
                    }
                    else -> CircleShape
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(100f)
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val halfW = size.width / 2f
                            val halfH = size.height / 2f
                            val settling = dragController.isSettling
                            val targetCenter = settleTargetCenter
                            val p = settleProgress.value
                            val centerX: Float
                            val centerY: Float
                            if (settling && targetCenter != null) {
                                centerX = lerp(settleStartCenter.x, targetCenter.x, p)
                                centerY = lerp(settleStartCenter.y, targetCenter.y, p)
                            } else if (settling) {
                                centerX = settleStartCenter.x
                                centerY = settleStartCenter.y
                            } else {
                                val ghostCenter = dragController.ghostCenterRoot
                                centerX = ghostCenter.x
                                centerY = ghostCenter.y
                            }
                            val currentScale = ghostScale.value
                            val liftFraction = ((currentScale - 1f) / 0.10f).coerceIn(0f, 1f)
                            translationX = centerX - halfW
                            translationY = centerY - halfH
                            scaleX = currentScale
                            scaleY = currentScale
                            alpha = ghostAlpha.value
                            shadowElevation = maxShadowPx * liftFraction
                            shape = ghostShadowShape
                            clip = false
                            ambientShadowColor = ComposeColor.Black.copy(alpha = 0.32f)
                            spotShadowColor = ComposeColor.Black.copy(alpha = 0.42f)
                        }
                    ) {
                        val displayApp = activeDragOverlay.displayApp
                        val folderItem = activeDragOverlay.item
                        if (displayApp != null) {
                            AppIconTile(
                                app = displayApp,
                                getCachedIcon = viewModel::getCachedIcon,
                                loadIcon = viewModel::loadIcon,
                                onClick = { _, _ -> },
                                enableClick = false,
                                labelOverride = activeDragOverlay.label,
                                labelFontScale = uiState.settings.labelFontScale,
                                iconSize = iconSizeDp,
                                showLabel = false,
                                overWallpaper = true
                            )
                        } else if (folderItem != null && folderItem.type == ItemType.FOLDER) {
                            FolderIcon(
                                folderItem = folderItem,
                                childApps = activeDragOverlay.folderChildApps,
                                folderShape = uiState.settings.folderShape,
                                getCachedIcon = viewModel::getCachedIcon,
                                loadIcon = viewModel::loadIcon,
                                onClick = {},
                                enableClick = false,
                                showLabel = false,
                                overWallpaper = true,
                                iconSizeScale = uiState.settings.iconSizeScale,
                                labelFontScale = uiState.settings.labelFontScale
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
