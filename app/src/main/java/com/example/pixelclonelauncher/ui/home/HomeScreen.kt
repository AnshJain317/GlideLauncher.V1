package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import android.os.Build
import android.os.UserHandle
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.widgets.WidgetHostManager
import com.example.pixelclonelauncher.ui.HomeRevealEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DragEdge {
    NONE,
    LEFT,
    RIGHT
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    workspaceItems: List<WorkspaceItemEntity>,
    allApps: List<AppInfo>,
    showDock: Boolean,
    dockSlotCount: Int,
    showDockBackground: Boolean,
    dockBackgroundOpacity: Float,
    showAtAGlance: Boolean,
    useDarkAtAGlanceText: Boolean = false,
    searchPillShortcut: SearchPillShortcut,
    searchBarProvider: SearchBarProvider = SearchBarProvider.GOOGLE,
    settings: LauncherSettings,
    dragController: LauncherDragController,
    widgetHostManager: WidgetHostManager? = null,
    onWidgetResizeCommit: ((itemId: Int, col: Int, row: Int, spanX: Int, spanY: Int) -> Unit)? = null,
    onCurrentPageChange: ((Int) -> Unit)? = null,
    folderShape: String = "Circle",
    hideHomeAppLabels: Boolean = false,
    iconSizeScale: Float = 1.0f,
    labelFontScale: Float = 1.0f,
    homeGridColumns: Int = 4,
    homeGridRows: Int = 5,
    hapticFeedbackEnabled: Boolean = true,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    homeRevealEvent: HomeRevealEvent? = null,
    onRevealEventHandled: () -> Unit = {},
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    onPinnedShortcutClick: ((pkg: String, shortcutId: String, userHandle: UserHandle, bounds: Rect?) -> Unit)? = null,
    onAtAGlanceClick: () -> Unit,
    onRefreshWeather: () -> Unit = {},
    onRefreshChargeTime: () -> Unit = {},
    onTurnOffTorch: () -> Unit = {},
    onAddHydrationGlass: () -> Unit = {},
    onUndoHydrationGlass: () -> Unit = {},
    onSnoozeHydration15m: () -> Unit = {},
    onResetHydrationToday: () -> Unit = {},
    onOpenHydrationSettings: () -> Unit = {},
    onEmptySpaceLongPress: () -> Unit,
    onEmptySpaceDoubleTap: () -> Unit = {},
    onSearchClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onLensClick: () -> Unit,
    onShortcutClick: (SearchPillShortcut) -> Unit,
    modifier: Modifier = Modifier,
    drawerProgressProvider: () -> Float = { 0f }
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Saved page count derived directly from Room items (trailing empty pages auto-pruned when idle).
    val workspaceRootItems = remember(workspaceItems) {
        workspaceItems.filter { it.container == ContainerType.WORKSPACE && it.folderId == null }
    }
    val maxOccupiedPage = remember(workspaceRootItems) {
        workspaceRootItems.maxOfOrNull { it.pageIndex } ?: 0
    }
    val savedPageCount = (maxOccupiedPage + 1).coerceAtLeast(1)

    // Append ONE temporary empty page on the right while activeDrag or activeWidgetMove != null.
    val activeDrag = dragController.activeDrag
    val activeWidgetMove = dragController.activeWidgetMove
    val isAnyDragActive = activeDrag != null || activeWidgetMove != null
    val activeDraggedItemId = activeDrag?.itemId ?: activeWidgetMove?.item?.id
    val lastPageItems = remember(workspaceRootItems, savedPageCount) {
        workspaceRootItems.filter { it.pageIndex == savedPageCount - 1 }
    }
    val shouldAppendVirtualPage = isAnyDragActive &&
        savedPageCount < MAX_WORKSPACE_PAGES &&
        (savedPageCount == 1 || lastPageItems.any { it.id != activeDraggedItemId })

    val effectivePageCount = if (shouldAppendVirtualPage) savedPageCount + 1 else savedPageCount
    val latestEffectivePageCount by rememberUpdatedState(effectivePageCount)
    val latestSavedPageCount by rememberUpdatedState(savedPageCount)
    val latestIsAnyDragActive by rememberUpdatedState(isAnyDragActive)
    val pagerState = rememberPagerState(pageCount = { effectivePageCount })
    val pagerScope = rememberCoroutineScope()
    var pageTurnJob by remember { mutableStateOf<Job?>(null) }

    val pageTurnSpring = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 720f
        )
    }

    LaunchedEffect(pagerState.currentPage) {
        onCurrentPageChange?.invoke(pagerState.currentPage)
    }

    // Prune back to the last valid page automatically when drag ends or trailing page is empty,
    // without fighting an in-flight programmatic page turn.
    LaunchedEffect(effectivePageCount) {
        if (pageTurnJob?.isActive != true && pagerState.currentPage >= effectivePageCount) {
            val clamped = (effectivePageCount - 1).coerceAtLeast(0)
            pagerScope.launch {
                pagerState.animateScrollToPage(clamped, animationSpec = pageTurnSpring)
            }
        }
    }

    // Unconditional post-drag / post-move snap-settle recovery so releasing mid-turn NEVER strands the pager.
    LaunchedEffect(isAnyDragActive) {
        if (!isAnyDragActive) {
            pagerScope.launch {
                pageTurnJob?.join()
                val maxRealPage = (latestSavedPageCount - 1).coerceAtLeast(0)
                val settleTarget = pagerState.currentPage.coerceIn(0, maxRealPage)
                if (pagerState.currentPage != settleTarget ||
                    abs(pagerState.currentPageOffsetFraction) > 0.01f
                ) {
                    pagerState.animateScrollToPage(settleTarget, animationSpec = pageTurnSpring)
                }
                dragController.currentWorkspacePage = settleTarget
                dragController.activeScrollTargetPage = null
            }
        }
    }

    // Safety net: if scrolling is idle with no drag active and offset is still non-zero, settle cleanly.
    LaunchedEffect(pagerState) {
        snapshotFlow {
            Triple(
                pagerState.isScrollInProgress,
                pagerState.currentPageOffsetFraction,
                latestIsAnyDragActive
            )
        }
            .distinctUntilChanged()
            .collect { (scrolling, offset, dragging) ->
                if (!scrolling && !dragging && abs(offset) > 0.01f && pageTurnJob?.isActive != true) {
                    delay(60L)
                    if (!pagerState.isScrollInProgress &&
                        !latestIsAnyDragActive &&
                        abs(pagerState.currentPageOffsetFraction) > 0.01f &&
                        pageTurnJob?.isActive != true
                    ) {
                        val maxRealPage = (latestSavedPageCount - 1).coerceAtLeast(0)
                        val settleTarget = pagerState.currentPage.coerceIn(0, maxRealPage)
                        pagerScope.launch {
                            pagerState.animateScrollToPage(settleTarget, animationSpec = pageTurnSpring)
                        }
                    }
                }
            }
    }

    // Scroll cleanly to destination page when an app, shortcut, or widget is added.
    LaunchedEffect(homeRevealEvent?.token, effectivePageCount) {
        val event = homeRevealEvent ?: return@LaunchedEffect
        if (event.pageIndex >= latestEffectivePageCount) return@LaunchedEffect
        val targetPage = event.pageIndex.coerceIn(0, (latestEffectivePageCount - 1).coerceAtLeast(0))
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage, animationSpec = pageTurnSpring)
        }
        delay(650L)
        onRevealEventHandled()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val edgeThresholdPx = with(density) { 48.dp.toPx() }

        // Symmetric edge direction decoupled from pagerState.currentPage so crossing offset = 0.5f
        // NEVER flips edgeDirection to 0 or cancels an in-flight animateScrollToPage!
        val activePointerRoot = activeDrag?.pointerRoot
            ?: activeWidgetMove?.pointerRoot?.takeIf { it != Offset.Zero }
        val isOverSwipeableDock = settings.swipeableDockPagesEnabled &&
            activePointerRoot != null &&
            dragController.isPointOverDock(activePointerRoot)
        val activePointerX = activePointerRoot?.x
        val edgeDirection = when {
            !isAnyDragActive || activePointerX == null || isOverSwipeableDock -> 0
            activePointerX <= edgeThresholdPx -> -1
            activePointerX >= screenWidthPx - edgeThresholdPx -> 1
            else -> 0
        }
        val latestEdgeDirection by rememberUpdatedState(edgeDirection)

        // Dwell timer runs independently of the scroll animation, which is launched on pagerScope.
        LaunchedEffect(edgeDirection) {
            if (edgeDirection == 0) return@LaunchedEffect
            delay(350L)
            while (isActive && latestEdgeDirection != 0 && latestIsAnyDragActive) {
                if (pageTurnJob?.isActive == true) {
                    delay(50L)
                    continue
                }
                val basePage = if (pagerState.isScrollInProgress) {
                    pagerState.targetPage
                } else {
                    pagerState.currentPage
                }
                val maxPage = (latestEffectivePageCount - 1).coerceAtLeast(0)
                val targetPage = (basePage + latestEdgeDirection).coerceIn(0, maxPage)
                if (targetPage != basePage) {
                    dragController.activeScrollTargetPage = targetPage
                    val job = pagerScope.launch {
                        try {
                            pagerState.animateScrollToPage(
                                page = targetPage,
                                animationSpec = pageTurnSpring
                            )
                            dragController.currentWorkspacePage = targetPage
                            dragController.refreshHoveredTarget()
                            dragController.activeWidgetMove?.let { move ->
                                dragController.activeWidgetMove = move.copy(targetPage = targetPage)
                            }
                        } finally {
                            dragController.activeScrollTargetPage = null
                        }
                    }
                    pageTurnJob = job
                    // Canceling this dwell loop (e.g. finger leaves edge) does NOT cancel `job`.
                    job.join()
                    delay(400L)
                } else {
                    delay(120L)
                }
            }
        }

        val horizontalPadding = if (maxWidth >= 600.dp) 36.dp else 18.dp
        val topScrimHeight = 128.dp

        // Smooth top-edge scrim behind status bar & At a Glance so text pops over bright corners
        // without darkening the center of the wallpaper.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topScrimHeight)
                .align(Alignment.TopCenter)
                .background(
                    if (useDarkAtAGlanceText) {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.14f),
                            0.55f to Color.White.copy(alpha = 0.05f),
                            1f to Color.Transparent
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.30f),
                            0.55f to Color.Black.copy(alpha = 0.14f),
                            1f to Color.Transparent
                        )
                    }
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.26f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Full-width workspace canvas. At a Glance lives strictly inside Page 0 of WorkspaceGrid.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onDoubleClick = {
                            if (dragController.activeDrag == null && dragController.longPressedItem == null) {
                                onEmptySpaceDoubleTap()
                            }
                        },
                        onLongClick = {
                            if (dragController.activeDrag == null &&
                                dragController.activeWidgetMove == null &&
                                dragController.resizingWidgetId == null &&
                                dragController.widgetActionContext == null &&
                                dragController.longPressedItem == null
                            ) {
                                if (hapticFeedbackEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onEmptySpaceLongPress()
                            }
                        }
                    )
            ) {
                WorkspaceGrid(
                    items = workspaceItems,
                    allApps = allApps,
                    pagerState = pagerState,
                    dragController = dragController,
                    settings = settings,
                    widgetHostManager = widgetHostManager,
                    onWidgetResizeCommit = onWidgetResizeCommit,
                    showAtAGlance = showAtAGlance,
                    useDarkAtAGlanceText = useDarkAtAGlanceText,
                    onAtAGlanceClick = onAtAGlanceClick,
                    onRefreshWeather = onRefreshWeather,
                    onRefreshChargeTime = onRefreshChargeTime,
                    onTurnOffTorch = onTurnOffTorch,
                    onAddHydrationGlass = onAddHydrationGlass,
                    onUndoHydrationGlass = onUndoHydrationGlass,
                    onSnoozeHydration15m = onSnoozeHydration15m,
                    onResetHydrationToday = onResetHydrationToday,
                    onOpenHydrationSettings = onOpenHydrationSettings,
                    idleHorizontalPadding = horizontalPadding,
                    columns = homeGridColumns,
                    rows = homeGridRows,
                    folderShape = folderShape,
                    hideHomeAppLabels = hideHomeAppLabels,
                    iconSizeScale = iconSizeScale,
                    labelFontScale = labelFontScale,
                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                    revealItemId = homeRevealEvent?.itemId,
                    getCachedIcon = getCachedIcon,
                    loadIcon = loadIcon,
                    onAppClick = onAppClick,
                    onPinnedShortcutClick = onPinnedShortcutClick
                )
            }

            // Live page indicator dots synced to effectivePageCount and pagerState.currentPage
            if (effectivePageCount > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                        .padding(top = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(effectivePageCount) { index ->
                        val isCurrent = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (isCurrent) 8.dp else 6.dp)
                                .background(
                                    if (isCurrent) Color.White else Color.White.copy(alpha = 0.42f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            if (showDock) {
                DockBar(
                    workspaceItems = workspaceItems,
                    allApps = allApps,
                    slotCount = dockSlotCount,
                    showBackground = showDockBackground,
                    backgroundOpacity = dockBackgroundOpacity,
                    folderShape = folderShape,
                    iconSizeScale = iconSizeScale,
                    dragController = dragController,
                    getCachedIcon = getCachedIcon,
                    loadIcon = loadIcon,
                    onAppClick = onAppClick,
                    onPinnedShortcutClick = onPinnedShortcutClick,
                    swipeableDockPagesEnabled = settings.swipeableDockPagesEnabled,
                    dockPageCount = settings.dockPageCount,
                    isDarkTheme = isDarkTheme,
                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                    drawerProgressProvider = drawerProgressProvider,
                    modifier = Modifier.padding(horizontal = horizontalPadding)
                )

                Spacer(modifier = Modifier.height(if (settings.swipeableDockPagesEnabled) 10.dp else 16.dp))
            }

            SearchPill(
                shortcut = searchPillShortcut,
                provider = searchBarProvider,
                onSearchClick = onSearchClick,
                onVoiceClick = onVoiceClick,
                onLensClick = onLensClick,
                onShortcutClick = onShortcutClick,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.padding(horizontal = horizontalPadding)
            )

            Spacer(modifier = Modifier.height(14.dp))
        }

        // Edge drag system-gesture-back protection (API 29+, <= 200.dp per edge limit)
        if (isAnyDragActive && activePointerRoot != null) {
            val bandHeightDp = 180.dp
            val bandHeightPx = with(density) { bandHeightDp.toPx() }
            val topPx = (activePointerRoot.y - bandHeightPx / 2f)
                .coerceIn(0f, (screenHeightPx - bandHeightPx).coerceAtLeast(0f))
                .roundToInt()

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(0, topPx) }
                    .width(48.dp)
                    .height(bandHeightDp)
                    .safeSystemGestureExclusion()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, topPx) }
                    .width(48.dp)
                    .height(bandHeightDp)
                    .safeSystemGestureExclusion()
            )
        }
    }
}

private fun Modifier.safeSystemGestureExclusion(): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        this.systemGestureExclusion()
    } else {
        this
    }

private const val MAX_WORKSPACE_PAGES = 6
