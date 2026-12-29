package com.example.pixelclonelauncher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.ui.LauncherViewModel
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.drawer.AppDrawerSheet
import com.example.pixelclonelauncher.ui.home.ActiveDrag
import com.example.pixelclonelauncher.ui.home.ActiveDragLayer
import com.example.pixelclonelauncher.ui.home.AppContextPopup
import com.example.pixelclonelauncher.ui.home.AppCustomizeSheet
import com.example.pixelclonelauncher.ui.home.AppWidgetsBottomSheet
import com.example.pixelclonelauncher.ui.home.DragSource
import com.example.pixelclonelauncher.ui.home.DropTarget
import com.example.pixelclonelauncher.ui.home.FolderIcon
import com.example.pixelclonelauncher.ui.home.FolderPopup
import com.example.pixelclonelauncher.ui.home.HomeLongPressMenu
import com.example.pixelclonelauncher.ui.home.HomeScreen
import com.example.pixelclonelauncher.ui.home.LongPressContext
import com.example.pixelclonelauncher.ui.home.PinnedShortcutHelper
import com.example.pixelclonelauncher.ui.home.SearchIntents
import com.example.pixelclonelauncher.ui.home.WidgetPickerTarget
import com.example.pixelclonelauncher.ui.home.rememberLauncherDragController
import com.example.pixelclonelauncher.ui.settings.SettingsScreen
import com.example.pixelclonelauncher.ui.theme.PixelCloneLauncherTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.function.Consumer
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private var homePressSignal by mutableIntStateOf(0)
    private var isCrossWindowBlurSupported by mutableStateOf(false)
    private var lastAppliedBlurRadiusPx = -1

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

        setContent {
            PixelCloneLauncherTheme {
                val viewModel: LauncherViewModel = viewModel(
                    factory = LauncherViewModel.factory(appContainer)
                )
                LauncherRoot(
                    viewModel = viewModel,
                    homePressSignal = homePressSignal,
                    isSystemBlurSupported = isCrossWindowBlurSupported,
                    onBlurRadiusChange = ::applyWallpaperBlur,
                    onSystemBarAppearanceChange = ::applySystemBarAppearance
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { windowManager.removeCrossWindowBlurEnabledListener(blurEnabledListener) }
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
    onBlurRadiusChange: (Int) -> Unit,
    onSystemBarAppearanceChange: (useLightIcons: Boolean) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val homeRevealEvent by viewModel.homeRevealEvent.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDarkTheme = isSystemInDarkTheme()

    val dragController = rememberLauncherDragController()
    val drawerProgress = remember { Animatable(0f) }
    val gridState = rememberLazyGridState()
    val searchFocusRequester = remember { FocusRequester() }
    var focusSearchOnOpen by remember { mutableStateOf(false) }
    var showHomeMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var widgetPickerTarget by remember { mutableStateOf<WidgetPickerTarget?>(null) }

    val isDrawerVisible by remember {
        derivedStateOf { drawerProgress.value > 0.001f }
    }
    val isDrawerOpenOrOpening by remember {
        derivedStateOf { drawerProgress.value > 0.02f || drawerProgress.targetValue > 0.5f }
    }

    val blurActive = uiState.settings.enableBackgroundBlur && isSystemBlurSupported
    val maxBlurRadiusPx = uiState.settings.drawerBlurRadiusPx.coerceIn(
        LauncherPreferencesDataStore.MIN_BLUR_RADIUS_PX,
        LauncherPreferencesDataStore.MAX_BLUR_RADIUS_PX
    )
    val blurIntensity = (maxBlurRadiusPx / LauncherPreferencesDataStore.MAX_BLUR_RADIUS_PX.toFloat())
        .coerceIn(0f, 1f)
    val maxWindowBlurPx = LauncherPreferencesDataStore.MAX_WINDOW_BLUR_RADIUS_PX * blurIntensity
    val maxHomeBlurDp = 44f * blurIntensity
    val isDrawerCoveringStatusBar by remember {
        derivedStateOf { drawerProgress.value > 0.25f }
    }

    // Light App Drawer uses dark status bar icons; Dark App Drawer uses crisp white icons.
    LaunchedEffect(
        showSettings,
        isDarkTheme,
        uiState.settings.statusBarIconTint,
        isDrawerCoveringStatusBar
    ) {
        val useLightIcons = when {
            isDrawerCoveringStatusBar && !showSettings -> isDarkTheme
            showSettings -> isDarkTheme
            uiState.settings.statusBarIconTint == "Light" -> true
            uiState.settings.statusBarIconTint == "Dark" -> false
            else -> true // Auto: crisp white icons over live wallpaper & subtle top scrim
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

    val drawerSpring = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    }
    val drawerRevealCloseSpring = remember {
        spring<Float>(
            dampingRatio = 0.85f,
            stiffness = 420f
        )
    }

    fun closeDrawer(
        clearQuery: Boolean = true,
        immediate: Boolean = false,
        useRevealSpring: Boolean = false
    ) {
        keyboardController?.hide()
        focusSearchOnOpen = false
        scope.launch {
            if (immediate) {
                drawerProgress.snapTo(0f)
            } else {
                drawerProgress.animateTo(
                    0f,
                    animationSpec = if (useRevealSpring) drawerRevealCloseSpring else drawerSpring
                )
            }
            if (clearQuery) {
                viewModel.clearSearchQuery()
            }
            gridState.scrollToItem(0)
        }
    }

    fun openDrawer(requestSearchFocus: Boolean = false) {
        showHomeMenu = false
        dragController.dismissOverlays()
        focusSearchOnOpen = requestSearchFocus && uiState.settings.showDrawerSearchBar
        scope.launch {
            drawerProgress.animateTo(1f, animationSpec = drawerSpring)
            if (focusSearchOnOpen) {
                focusSearchOnOpen = false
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
                                page = 0,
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
                                page = 0,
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
            widgetPickerTarget = null
            dragController.clearDrag()
            dragController.dismissOverlays()
            if (isDrawerOpenOrOpening) {
                closeDrawer(clearQuery = true)
            }
        }
    }

    BackHandler(
        enabled = showHomeMenu ||
            widgetPickerTarget != null ||
            dragController.longPressContext != null ||
            dragController.openFolderId != null ||
            (!showSettings && isDrawerOpenOrOpening)
    ) {
        when {
            widgetPickerTarget != null -> widgetPickerTarget = null
            dragController.longPressContext != null -> dragController.longPressContext = null
            dragController.openFolderId != null -> dragController.openFolderId = null
            showHomeMenu -> showHomeMenu = false
            uiState.searchQuery.isNotEmpty() -> viewModel.clearSearchQuery()
            else -> closeDrawer(clearQuery = true)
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
        closeDrawer(clearQuery = true, immediate = true)
    }
    val latestStartFolderDrag by rememberUpdatedState {
        keyboardController?.hide()
        dragController.openFolderId = null
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val dragTravelPx = screenHeightPx * 0.72f

        val handleDragDelta: (Float) -> Unit = { deltaY ->
            val current = drawerProgress.value
            val updated = (current - (deltaY / dragTravelPx)).coerceIn(0f, 1f)
            if (current >= 0.98f && updated < 0.98f) {
                keyboardController?.hide()
            }
            scope.launch { drawerProgress.snapTo(updated) }
        }

        val handleDragStopped: (Float) -> Unit = { velocityY ->
            val current = drawerProgress.value
            val shouldOpen = when {
                velocityY < -700f -> true
                velocityY > 700f -> false
                else -> current >= 0.32f
            }
            if (shouldOpen) {
                openDrawer(requestSearchFocus = false)
            } else {
                closeDrawer(clearQuery = true)
            }
        }

        val homeDragEnabled = !showHomeMenu &&
            !showSettings &&
            !dragController.isDragging &&
            dragController.longPressContext == null &&
            dragController.openFolderId == null &&
            dragController.customizeItem == null

        val homeDragState = rememberDraggableState { deltaY ->
            if (homeDragEnabled && (deltaY < 0f || drawerProgress.value > 0f)) {
                handleDragDelta(deltaY)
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
                                widgetPickerTarget != null ||
                                dragController.customizeItem != null ||
                                dragController.longPressContext != null -> ActiveDragLayer.BLOCKED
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
                                if (latestHapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (hitItem.source == DragSource.DRAWER) {
                                    latestStartDrawerDrag()
                                } else if (hitItem.source == DragSource.FOLDER) {
                                    latestStartFolderDrag()
                                }
                                dragController.beginActiveDrag(hitItem, change.position)
                                startedDrag = true
                                break
                            }
                        }
                        if (!startedDrag) return@awaitEachGesture

                        // Consume every Move/Up/Cancel event at PointerEventPass.Initial until lift.
                        // Wrapped in try/finally so an icon can NEVER get stuck on screen.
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
                                    if (finalDrag != null && finalTarget != null) {
                                        latestCommitDrop(finalDrag, finalTarget)
                                    }
                                    break
                                }
                                dragController.updateDragPointer(change.position)
                            }
                        } finally {
                            dragController.clearDrag()
                        }
                    }
                }
                .draggable(
                    orientation = Orientation.Vertical,
                    enabled = homeDragEnabled,
                    state = homeDragState,
                    onDragStopped = { velocityY ->
                        if (drawerProgress.value > 0f) {
                            handleDragStopped(velocityY)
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
                searchPillShortcut = uiState.settings.searchPillShortcut,
                dragController = dragController,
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
                onAppClick = { app, bounds -> viewModel.launchApp(app, bounds) },
                onPinnedShortcutClick = { pkg, shortcutId, userHandle, bounds ->
                    PinnedShortcutHelper.launchPinnedShortcut(
                        context = context,
                        pkg = pkg,
                        shortcutId = shortcutId,
                        userHandle = userHandle,
                        sourceBounds = bounds
                    )
                },
                onAtAGlanceClick = { SearchIntents.openCalendar(context) },
                onEmptySpaceLongPress = { showHomeMenu = true },
                onSearchClick = {
                    SearchIntents.openSearch(
                        context = context,
                        fallbackOpenDrawerSearch = { openDrawer(requestSearchFocus = true) }
                    )
                },
                onVoiceClick = { SearchIntents.openVoiceSearch(context) },
                onLensClick = { SearchIntents.openVisualSearch(context) },
                onShortcutClick = { shortcut -> SearchIntents.openPillShortcut(context, shortcut) },
                modifier = Modifier
                    .then(
                        if (blurActive && !dragController.isDrawerDragActive && drawerProgress.value > 0.02f) {
                            Modifier.blur(
                                radius = (maxHomeBlurDp * drawerProgress.value.coerceIn(0f, 1f)).dp,
                                edgeTreatment = BlurredEdgeTreatment.Unbounded
                            )
                        } else {
                            Modifier
                        }
                    )
                    .graphicsLayer {
                        val isDraggingFromDrawer = dragController.isDrawerDragActive
                        val progress = if (isDraggingFromDrawer) 0f else drawerProgress.value.coerceIn(0f, 1f)
                        val menuScale = if (showHomeMenu) 0.94f else 1f
                        val scale = lerp(1f, 0.96f, progress) * menuScale
                        scaleX = scale
                        scaleY = scale
                        alpha = lerp(1f, 0.55f, progress)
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
                        val firstMatch = uiState.filteredApps.firstOrNull()
                        if (firstMatch != null && viewModel.launchApp(firstMatch, null)) {
                            closeDrawer(clearQuery = true)
                        }
                    },
                    onVoiceClick = { SearchIntents.openVoiceSearch(context) },
                    onLensClick = { SearchIntents.openVisualSearch(context) },
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                    onAppClick = { app, bounds ->
                        if (viewModel.launchApp(app, bounds)) {
                            closeDrawer(clearQuery = true)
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
                    onAppClick = { app, bounds -> viewModel.launchApp(app, bounds) },
                    onTitlePersist = { folderId, newTitle ->
                        viewModel.renameFolder(folderId, newTitle)
                    },
                    blurEnabled = uiState.settings.folderBlurEnabled,
                    folderGridSetting = uiState.settings.folderInnerGrid,
                    labelFontScale = uiState.settings.labelFontScale,
                    hapticFeedbackEnabled = uiState.settings.hapticFeedbackEnabled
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
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", pkg, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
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
                            val intent = Intent(Intent.ACTION_DELETE).apply {
                                data = Uri.fromParts("package", pkg, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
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
                            widgetPickerTarget = WidgetPickerTarget(
                                appLabel = appLabel,
                                packageName = pkg,
                                providers = providers
                            )
                        }
                        dragController.longPressContext = null
                    },
                    modifier = Modifier.zIndex(85f)
                )
            }

            // 4b. Themed Per-App Widgets Bottom Sheet (ready for Milestone 4 widget hosting)
            widgetPickerTarget?.let { target ->
                AppWidgetsBottomSheet(
                    target = target,
                    onDismissRequest = { widgetPickerTarget = null }
                )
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
                    Toast.makeText(context, R.string.widgets_coming_soon, Toast.LENGTH_SHORT).show()
                },
                onHomeSettingsClick = { showSettings = true }
            )

            // 7. Settings Hub
            AnimatedVisibility(
                visible = showSettings,
                enter = slideInVertically(
                    initialOffsetY = { it / 10 },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(),
                exit = slideOutVertically(
                    targetOffsetY = { it / 12 },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                ) + fadeOut()
            ) {
                SettingsScreen(
                    settings = uiState.settings,
                    isSystemBlurSupported = isSystemBlurSupported,
                    onBack = { showSettings = false },
                    onSetEnableBlur = viewModel::setEnableBackgroundBlur,
                    onSetDrawerBlurRadiusPx = viewModel::setDrawerBlurRadiusPx,
                    onSetDrawerOpacity = viewModel::setDrawerSheetOpacity,
                    onSetShowDrawerSearchBar = viewModel::setShowDrawerSearchBar,
                    onSetShowSuggestedApps = viewModel::setShowSuggestedApps,
                    onSetDrawerGridColumns = viewModel::setDrawerGridColumns,
                    onSetHideDrawerLabels = viewModel::setHideAppLabels,
                    onSetShowDock = viewModel::setShowDock,
                    onSetDockIconCount = viewModel::setDockIconCount,
                    onSetShowDockBackground = viewModel::setShowDockBackground,
                    onSetDockBackgroundOpacity = viewModel::setDockBackgroundOpacity,
                    onSetSearchPillShortcut = viewModel::setSearchPillShortcut,
                    onSetShowAtAGlance = viewModel::setShowAtAGlance,
                    onSetHideHomeLabels = viewModel::setHideHomeAppLabels,
                    onSetHomeGridColumns = viewModel::setHomeGridColumns,
                    onSetIconSizeScale = viewModel::setIconSizeScale,
                    onSetLabelFontScale = viewModel::setLabelFontScale,
                    onSetLockDesktopLayout = viewModel::setLockDesktopLayout,
                    onSetFolderShape = viewModel::setFolderShape,
                    onSetFolderInnerGrid = viewModel::setFolderInnerGrid,
                    onSetFolderBlurEnabled = viewModel::setFolderBlurEnabled,
                    onSetHapticFeedbackEnabled = viewModel::setHapticFeedbackEnabled,
                    onSetStatusBarIconTint = viewModel::setStatusBarIconTint
                )
            }

            // 8a. Top "Remove" Pill — LAST child inside root Box (never clipped!)
            val showRemovePill = dragController.isDragging &&
                dragController.activeDrag?.source != DragSource.DRAWER
            AnimatedVisibility(
                visible = showRemovePill,
                enter = slideInVertically(
                    initialOffsetY = { -it },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(),
                exit = slideOutVertically(
                    targetOffsetY = { -it },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                ) + fadeOut(),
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
                val isHovered = dragController.isRemoveHovered()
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

            // 8b. Unclipped Floating Dragged Icon Overlay — VERY LAST child of root Box
            //     Positioned directly at (pointerRoot.x - halfW, pointerRoot.y - halfH) with zero lag.
            val activeDragOverlay = dragController.activeDrag
            if (activeDragOverlay != null) {
                val iconSizeDp = (56 * uiState.settings.iconSizeScale).dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(100f)
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val halfW = size.width / 2f
                            val halfH = size.height / 2f
                            translationX = activeDragOverlay.pointerRoot.x - halfW
                            translationY = activeDragOverlay.pointerRoot.y - halfH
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
