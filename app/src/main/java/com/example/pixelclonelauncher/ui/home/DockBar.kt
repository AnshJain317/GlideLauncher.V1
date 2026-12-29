package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.theme.LocalNotificationBadgeConfig
import com.example.pixelclonelauncher.ui.theme.NotificationBadgeUiConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 100% Room-backed DockBar displaying items where container == DOCK ordered by cellX
 * from 0 until slotCount.
 *
 * - When [swipeableDockPagesEnabled] == false: renders the exact single-row Dock with zero
 *   HorizontalPager overhead (displaying `pageIndex == 0` while preserving higher-page items in Room).
 * - When [swipeableDockPagesEnabled] == true: renders Dock icon rows inside a HorizontalPager
 *   with subtle centered dot indicators, continuous DragLayer sync, and decoupled edge auto-paging
 *   with unconditional post-drag settle recovery so paging can never stall at 50%.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockBar(
    workspaceItems: List<WorkspaceItemEntity>,
    allApps: List<AppInfo>,
    slotCount: Int,
    showBackground: Boolean,
    backgroundOpacity: Float,
    folderShape: String,
    iconSizeScale: Float,
    dragController: LauncherDragController,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    modifier: Modifier = Modifier,
    swipeableDockPagesEnabled: Boolean = false,
    dockPageCount: Int = 2,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    hapticFeedbackEnabled: Boolean = true,
    onPinnedShortcutClick: ((pkg: String, shortcutId: String, userHandle: android.os.UserHandle, bounds: Rect?) -> Unit)? = null,
    drawerProgressProvider: () -> Float = { 0f },
    iconSize: Dp = if (slotCount <= 4) (56 * iconSizeScale).dp else if (slotCount == 5) (52 * iconSizeScale).dp else (48 * iconSizeScale).dp
) {
    val safePageCount = dockPageCount.coerceIn(2, 3)
    val badgeConfig = LocalNotificationBadgeConfig.current
    val glideDensity = LocalDensity.current
    val glideOffsetPx = with(glideDensity) { 24.dp.toPx() }
    val dockDrawerGlideModifier = Modifier.graphicsLayer {
        val p = drawerProgressProvider().coerceIn(0f, 1f)
        val glideT = (p / 0.55f).coerceIn(0f, 1f)
        val fadeT = (p / 0.42f).coerceIn(0f, 1f)
        val scale = 1f - 0.04f * glideT
        translationY = -glideOffsetPx * glideT
        alpha = 1f - fadeT
        scaleX = scale
        scaleY = scale
        clip = false
    }

    LaunchedEffect(slotCount, swipeableDockPagesEnabled, safePageCount) {
        dragController.dockSlotCount = slotCount
        dragController.swipeableDockPagesEnabled = swipeableDockPagesEnabled
        dragController.dockPageCount = if (swipeableDockPagesEnabled) safePageCount else 1
        if (!swipeableDockPagesEnabled) {
            dragController.currentDockPage = 0
            dragController.activeDockScrollTargetPage = null
        } else if (dragController.currentDockPage >= safePageCount) {
            dragController.currentDockPage = (safePageCount - 1).coerceAtLeast(0)
        }
        dragController.clearDockSlotsFrom(slotCount)
    }

    DisposableEffect(dragController) {
        onDispose {
            dragController.clearAllDockBounds()
        }
    }

    val allDockItems = remember(workspaceItems) {
        workspaceItems
            .filter { it.container == ContainerType.DOCK && it.folderId == null }
            .sortedBy { it.cellX }
    }

    val dockBgColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = backgroundOpacity.coerceIn(0f, 1f)
        ),
        animationSpec = tween(durationMillis = 220),
        label = "dockBgColor"
    )
    val dockBorderColor by animateColorAsState(
        targetValue = if (isDarkTheme) {
            Color.White.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "dockBorderColor"
    )

    val pillShape = RoundedCornerShape(32.dp)
    val containerModifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 560.dp)
        .heightIn(min = iconSize + 16.dp)
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                dragController.registerDockRowBounds(coords.boundsInRoot())
            }
        }
        .let { base ->
            if (showBackground) {
                base
                    .clip(pillShape)
                    .background(dockBgColor)
                    .border(
                        width = 0.75.dp,
                        color = dockBorderColor,
                        shape = pillShape
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            } else {
                base
            }
        }

    if (!swipeableDockPagesEnabled) {
        val singlePageItems = remember(allDockItems) {
            allDockItems.filter { it.pageIndex == 0 }
        }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(dockDrawerGlideModifier),
            contentAlignment = Alignment.Center
        ) {
            DockPageRow(
                pageIndex = 0,
                dockItems = singlePageItems,
                workspaceItems = workspaceItems,
                allApps = allApps,
                slotCount = slotCount,
                folderShape = folderShape,
                iconSizeScale = iconSizeScale,
                iconSize = iconSize,
                badgeConfig = badgeConfig,
                dragController = dragController,
                getCachedIcon = getCachedIcon,
                loadIcon = loadIcon,
                onAppClick = onAppClick,
                onPinnedShortcutClick = onPinnedShortcutClick,
                hapticFeedbackEnabled = hapticFeedbackEnabled,
                modifier = containerModifier
            )
        }
        return
    }

    // Swipeable Multi-Page Dock
    val density = LocalDensity.current
    val dockPagerState = rememberPagerState(pageCount = { safePageCount })
    val dockPagerScope = rememberCoroutineScope()
    var dockPageTurnJob by remember { mutableStateOf<Job?>(null) }

    val activeDrag = dragController.activeDrag
    val isAnyDragActive = activeDrag != null || dragController.activeWidgetMove != null
    val latestIsAnyDragActive by rememberUpdatedState(isAnyDragActive)
    val latestPageCount by rememberUpdatedState(safePageCount)

    val dockPageSpring = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 720f
        )
    }

    fun launchDockPageTurn(targetPage: Int): Job {
        dockPageTurnJob?.cancel()
        val job = dockPagerScope.launch {
            dragController.activeDockScrollTargetPage = targetPage
            try {
                dockPagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = dockPageSpring
                )
                dragController.currentDockPage = targetPage
                dragController.refreshHoveredTarget()
            } finally {
                if (dragController.activeDockScrollTargetPage == targetPage) {
                    dragController.activeDockScrollTargetPage = null
                }
            }
        }
        dockPageTurnJob = job
        return job
    }

    LaunchedEffect(dockPagerState.currentPage) {
        if (dragController.activeDockScrollTargetPage == null) {
            dragController.currentDockPage = dockPagerState.currentPage
            dragController.refreshHoveredTarget()
        }
    }

    // Clamp cleanly when user reduces dockPageCount (items on higher pages stay preserved in Room).
    LaunchedEffect(safePageCount) {
        if (dockPageTurnJob?.isActive != true && dockPagerState.currentPage >= safePageCount) {
            val clamped = (safePageCount - 1).coerceAtLeast(0)
            launchDockPageTurn(clamped)
        }
    }

    // Unconditional post-drag settle recovery so releasing mid-turn NEVER stalls Dock at 50%.
    LaunchedEffect(isAnyDragActive) {
        if (!isAnyDragActive) {
            dockPagerScope.launch {
                dockPageTurnJob?.join()
                val maxRealPage = (latestPageCount - 1).coerceAtLeast(0)
                val settleTarget = dockPagerState.currentPage.coerceIn(0, maxRealPage)
                if (dockPagerState.currentPage != settleTarget ||
                    abs(dockPagerState.currentPageOffsetFraction) > 0.02f
                ) {
                    launchDockPageTurn(settleTarget).join()
                }
                dragController.currentDockPage = settleTarget
                dragController.activeDockScrollTargetPage = null
            }
        }
    }

    // Idle offset safety net matching HomeScreen.
    LaunchedEffect(dockPagerState) {
        snapshotFlow {
            Triple(
                dockPagerState.isScrollInProgress,
                dockPagerState.currentPageOffsetFraction,
                latestIsAnyDragActive
            )
        }
            .distinctUntilChanged()
            .collect { (scrolling, offset, dragging) ->
                if (!scrolling && !dragging && abs(offset) > 0.02f && dockPageTurnJob?.isActive != true) {
                    delay(90L)
                    if (!dockPagerState.isScrollInProgress &&
                        !latestIsAnyDragActive &&
                        abs(dockPagerState.currentPageOffsetFraction) > 0.02f &&
                        dockPageTurnJob?.isActive != true
                    ) {
                        val maxRealPage = (latestPageCount - 1).coerceAtLeast(0)
                        val settleTarget = dockPagerState.currentPage.coerceIn(0, maxRealPage)
                        launchDockPageTurn(settleTarget)
                    }
                }
            }
    }

    // Symmetric left/right edge dwell auto-paging ONLY while dragging an icon inside Dock bounds.
    // Derived from dragPointerRoot so dragging NEVER recomposes DockBar on every touch sample!
    val edgeThresholdPx = with(density) { 48.dp.toPx() }
    val dockEdgeDirection by remember(activeDrag != null, edgeThresholdPx) {
        derivedStateOf {
            if (dragController.activeDrag == null) return@derivedStateOf 0
            val dockBounds = dragController.getDockBoundsRoot() ?: return@derivedStateOf 0
            val ptr = dragController.dragPointerRoot
            when {
                !dragController.isPointOverDock(ptr) -> 0
                ptr.x <= dockBounds.left + edgeThresholdPx -> -1
                ptr.x >= dockBounds.right - edgeThresholdPx -> 1
                else -> 0
            }
        }
    }
    val latestDockEdgeDirection by rememberUpdatedState(dockEdgeDirection)

    LaunchedEffect(dockEdgeDirection) {
        if (dockEdgeDirection == 0) return@LaunchedEffect
        delay(350L)
        while (isActive && latestDockEdgeDirection != 0 && dragController.activeDrag != null) {
            if (dockPageTurnJob?.isActive == true) {
                delay(50L)
                continue
            }
            val basePage = if (dockPagerState.isScrollInProgress) {
                dockPagerState.targetPage
            } else {
                dockPagerState.currentPage
            }
            val maxPage = (latestPageCount - 1).coerceAtLeast(0)
            val targetPage = (basePage + latestDockEdgeDirection).coerceIn(0, maxPage)
            if (targetPage != basePage) {
                val job = launchDockPageTurn(targetPage)
                job.join()
                delay(400L)
            } else {
                delay(120L)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(dockDrawerGlideModifier),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = containerModifier,
            contentAlignment = Alignment.Center
        ) {
            HorizontalPager(
                state = dockPagerState,
                userScrollEnabled = !isAnyDragActive && dragController.resizingWidgetId == null,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val pageItems = remember(allDockItems, page) {
                    allDockItems.filter { it.pageIndex == page }
                }
                DockPageRow(
                    pageIndex = page,
                    dockItems = pageItems,
                    workspaceItems = workspaceItems,
                    allApps = allApps,
                    slotCount = slotCount,
                    folderShape = folderShape,
                    iconSizeScale = iconSizeScale,
                    iconSize = iconSize,
                    badgeConfig = badgeConfig,
                    dragController = dragController,
                    getCachedIcon = getCachedIcon,
                    loadIcon = loadIcon,
                    onAppClick = onAppClick,
                    onPinnedShortcutClick = onPinnedShortcutClick,
                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Subtle centered dot indicators (4.dp dots / 10.dp active pill)
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(safePageCount) { index ->
                val isCurrent = index == dockPagerState.currentPage
                val dotWidth by animateDpAsState(
                    targetValue = if (isCurrent) 10.dp else 4.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "dockIndicatorWidth"
                )
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isCurrent) {
                                Color.White.copy(alpha = 0.92f)
                            } else {
                                Color.White.copy(alpha = 0.38f)
                            }
                        )
                )
            }
        }
    }
}

@Composable
private fun DockPageRow(
    pageIndex: Int,
    dockItems: List<WorkspaceItemEntity>,
    workspaceItems: List<WorkspaceItemEntity>,
    allApps: List<AppInfo>,
    slotCount: Int,
    folderShape: String,
    iconSizeScale: Float,
    iconSize: Dp,
    badgeConfig: NotificationBadgeUiConfig,
    dragController: LauncherDragController,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    onPinnedShortcutClick: ((pkg: String, shortcutId: String, userHandle: android.os.UserHandle, bounds: Rect?) -> Unit)?,
    hapticFeedbackEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val longPressCtx = dragController.longPressContext
    val folderChildrenById = remember(workspaceItems) {
        workspaceItems
            .filter { it.folderId != null }
            .groupBy { it.folderId!! }
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (index in 0 until slotCount) {
            val item = dockItems.find { it.cellX == index }
            val isHovered = dragController.isDockSlotHovered(index, pageIndex)
            val isHidden = item != null && dragController.isItemHiddenForDragOrSettle(item)
            val showMergeRing = isHovered &&
                item != null &&
                !isHidden &&
                dragController.activeDrag?.source == DragSource.DRAWER &&
                dragController.activeDrag?.item?.type != ItemType.FOLDER
            val hoverAlpha by animateFloatAsState(
                targetValue = if (isHovered) 1f else 0f,
                animationSpec = tween(durationMillis = 100),
                label = "dockHoverOutlineAlpha"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = iconSize + 14.dp)
                    .graphicsLayer { clip = false }
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            dragController.registerDockSlotBounds(
                                slotIndex = index,
                                bounds = coords.boundsInRoot(),
                                pageIndex = pageIndex
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (hoverAlpha > 0.01f) {
                    if (showMergeRing) {
                        Box(
                            modifier = Modifier
                                .size(iconSize + 14.dp)
                                .graphicsLayer { alpha = hoverAlpha }
                                .clip(CircleShape)
                                .border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    shape = CircleShape
                                )
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(iconSize + 10.dp)
                                .graphicsLayer { alpha = hoverAlpha }
                                .clip(RoundedCornerShape(20.dp))
                                .border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
                                )
                        )
                    }
                }

                if (item != null) {
                    val isLongPressed = longPressCtx?.item?.id == item.id
                    if (item.type == ItemType.APP) {
                        val app = findAppForWorkspaceItem(item, allApps)
                        if (app != null) {
                            val shortcutId = item.shortcutId
                            var shortcutIcon by remember(item.id, shortcutId, item.packageName) {
                                mutableStateOf(
                                    if (!shortcutId.isNullOrBlank() && !item.packageName.isNullOrBlank()) {
                                        PinnedShortcutHelper.getCachedIcon(
                                            item.packageName,
                                            shortcutId,
                                            app.userHandle
                                        )
                                    } else {
                                        null
                                    }
                                )
                            }
                            LaunchedEffect(item.id, shortcutId, item.packageName) {
                                if (!shortcutId.isNullOrBlank() &&
                                    !item.packageName.isNullOrBlank() &&
                                    shortcutIcon == null
                                ) {
                                    shortcutIcon = PinnedShortcutHelper.loadShortcutIcon(
                                        context = context,
                                        pkg = item.packageName,
                                        shortcutId = shortcutId,
                                        userHandle = app.userHandle
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .registerDragItem(
                                        dragController = dragController,
                                        key = "dock_${item.id}",
                                        infoProvider = {
                                            DraggableItemInfo(
                                                source = DragSource.DOCK,
                                                item = item,
                                                displayApp = app,
                                                label = item.customLabel?.takeIf { it.isNotBlank() } ?: app.label,
                                                pageIndex = pageIndex
                                            )
                                        }
                                    )
                                    .graphicsLayer {
                                        alpha = if (isHidden) 0f else 1f
                                        clip = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                val appBadgeCount = badgeConfig.countForPackage(
                                    packageName = app.packageName,
                                    isAppDrawer = false
                                )
                                AppIconTile(
                                    app = app,
                                    getCachedIcon = getCachedIcon,
                                    loadIcon = loadIcon,
                                    onClick = { appInfo, rect ->
                                        if (dragController.activeDrag == null && dragController.longPressedItem == null) {
                                            if (!shortcutId.isNullOrBlank() && !item.packageName.isNullOrBlank()) {
                                                if (onPinnedShortcutClick != null) {
                                                    onPinnedShortcutClick(item.packageName, shortcutId, appInfo.userHandle, rect)
                                                } else {
                                                    PinnedShortcutHelper.launchPinnedShortcut(
                                                        context,
                                                        item.packageName,
                                                        shortcutId,
                                                        appInfo.userHandle,
                                                        rect
                                                    )
                                                }
                                            } else {
                                                onAppClick(appInfo, rect)
                                            }
                                        }
                                    },
                                    shortcutIconOverride = shortcutIcon,
                                    iconSize = iconSize,
                                    showLabel = false,
                                    overWallpaper = true,
                                    isExternalLongPressed = isLongPressed,
                                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                                    badgeCountOverride = appBadgeCount,
                                    badgeStyleOverride = badgeConfig.style
                                )
                            }
                        }
                    } else if (item.type == ItemType.FOLDER) {
                        val childItems = folderChildrenById[item.id.toString()].orEmpty()
                            .distinctBy { "${it.packageName.orEmpty()}::${it.activityName.orEmpty()}::${it.shortcutId.orEmpty()}" }
                        val childApps = childItems.mapNotNull { findAppForWorkspaceItem(it, allApps) }
                        val folderBadgeCount = badgeConfig.countForFolder(childApps.map { it.packageName })
                        Box(
                            modifier = Modifier
                                .registerDragItem(
                                    dragController = dragController,
                                    key = "dock_${item.id}",
                                    infoProvider = {
                                        DraggableItemInfo(
                                            source = DragSource.DOCK,
                                            item = item,
                                            folderChildApps = childApps,
                                            label = item.folderName?.takeIf { it.isNotBlank() } ?: "Folder",
                                            pageIndex = pageIndex
                                        )
                                    }
                                )
                                .then(
                                    if (item.isCoverMode) {
                                        Modifier.pointerInput(item.id) {
                                            var totalDragY = 0f
                                            detectVerticalDragGestures(
                                                onDragStart = { totalDragY = 0f },
                                                onVerticalDrag = { change, dragAmount ->
                                                    totalDragY += dragAmount
                                                    if (totalDragY < -42f && dragController.activeDrag == null) {
                                                        change.consume()
                                                        dragController.openFolderId = item.id
                                                        totalDragY = 0f
                                                    }
                                                }
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .graphicsLayer {
                                    alpha = if (isHidden) 0f else 1f
                                    clip = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            FolderIcon(
                                folderItem = item,
                                childApps = childApps,
                                folderShape = folderShape,
                                getCachedIcon = getCachedIcon,
                                loadIcon = loadIcon,
                                onClick = {
                                    if (dragController.activeDrag == null && dragController.longPressedItem == null) {
                                        if (item.isCoverMode && childApps.isNotEmpty()) {
                                            onAppClick(childApps.first(), null)
                                        } else {
                                            dragController.openFolderId = item.id
                                        }
                                    }
                                },
                                showLabel = false,
                                overWallpaper = true,
                                iconSizeScale = iconSizeScale,
                                isExternalLongPressed = isLongPressed,
                                hapticFeedbackEnabled = hapticFeedbackEnabled,
                                badgeCountOverride = folderBadgeCount,
                                badgeStyleOverride = badgeConfig.style
                            )
                        }
                    }
                }
            }
        }
    }
}
