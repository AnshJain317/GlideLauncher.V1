package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import android.os.UserHandle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.WorkspaceGridOccupancy
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.widgets.WidgetHostManager
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.home.glance.AtAGlanceSlot
import com.example.pixelclonelauncher.ui.widgets.WidgetResizeOverlay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkspaceGrid(
    items: List<WorkspaceItemEntity>,
    allApps: List<AppInfo>,
    pagerState: PagerState,
    dragController: LauncherDragController,
    settings: LauncherSettings,
    widgetHostManager: WidgetHostManager? = null,
    onWidgetResizeCommit: ((itemId: Int, col: Int, row: Int, spanX: Int, spanY: Int) -> Unit)? = null,
    showAtAGlance: Boolean = true,
    useDarkAtAGlanceText: Boolean = false,
    onAtAGlanceClick: () -> Unit = {},
    onRefreshWeather: () -> Unit = {},
    onRefreshChargeTime: () -> Unit = {},
    onTurnOffTorch: () -> Unit = {},
    onAddHydrationGlass: () -> Unit = {},
    onUndoHydrationGlass: () -> Unit = {},
    onSnoozeHydration15m: () -> Unit = {},
    onResetHydrationToday: () -> Unit = {},
    onOpenHydrationSettings: () -> Unit = {},
    idleHorizontalPadding: Dp = 18.dp,
    columns: Int = 4,
    rows: Int = 5,
    folderShape: String = "Circle",
    hideHomeAppLabels: Boolean = false,
    iconSizeScale: Float = 1.0f,
    labelFontScale: Float = 1.0f,
    hapticFeedbackEnabled: Boolean = true,
    revealItemId: Int? = null,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    onPinnedShortcutClick: ((pkg: String, shortcutId: String, userHandle: UserHandle, bounds: Rect?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LaunchedEffect(columns, rows) {
        dragController.gridColumns = columns
        dragController.gridRows = rows
    }

    LaunchedEffect(pagerState.currentPage, dragController.activeDrag != null) {
        if (dragController.activeScrollTargetPage == null) {
            dragController.currentWorkspacePage = pagerState.currentPage
            dragController.refreshHoveredTarget()
        }
    }

    val cardShape = RoundedCornerShape(24.dp)
    val longPressCtx = dragController.longPressContext
    var isTouchingAtAGlance by remember { mutableStateOf(false) }
    val isWidgetMoveActive = dragController.activeWidgetMove != null
    val isWidgetResizeActive = dragController.resizingWidgetId != null
    val density = LocalDensity.current
    val fallbackThemeVersion = remember { MutableStateFlow(0) }
    val widgetThemeVersion by (widgetHostManager?.themeVersion ?: fallbackThemeVersion)
        .collectAsStateWithLifecycle()

    val isWorkspaceDragChromeVisible = dragController.isDragging || isWidgetMoveActive
    val workspaceDragFrameAlpha by animateFloatAsState(
        targetValue = if (isWorkspaceDragChromeVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "workspaceDragFrameAlpha"
    )

    // Full-width HorizontalPager (0.dp contentPadding) so grid cell coordinates NEVER jump mid-drag.
    HorizontalPager(
        state = pagerState,
        userScrollEnabled = !dragController.isDragging &&
            !isWidgetMoveActive &&
            !isWidgetResizeActive &&
            !isTouchingAtAGlance,
        beyondViewportPageCount = 1,
        contentPadding = PaddingValues(0.dp),
        pageSpacing = 0.dp,
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    dragController.registerWorkspaceViewportBounds(coords.boundsInRoot())
                }
            }
    ) { page ->
        val pageItems = remember(items, page) {
            items.filter {
                it.pageIndex == page &&
                    it.container == ContainerType.WORKSPACE &&
                    it.folderId == null
            }
        }
        val folderChildrenById = remember(items) {
            items
                .filter { it.folderId != null }
                .groupBy { it.folderId!! }
        }
        val pageOccupants = remember(pageItems) {
            WorkspaceGridOccupancy.buildPageOccupantMap(pageItems)
        }
        val pageWidgetIds = remember(pageItems) {
            pageItems.filter { it.type == ItemType.WIDGET }.map { it.id }.toSet()
        }

        LaunchedEffect(page, pageOccupants, pageWidgetIds) {
            dragController.updatePageOccupants(page, pageOccupants, pageWidgetIds)
        }

        DisposableEffect(page) {
            onDispose {
                dragController.clearPageGridBounds(page)
                dragController.clearPageOccupants(page)
            }
        }

        val isDragging = isWorkspaceDragChromeVisible

        // Fixed horizontal padding applied inside each page so bounds never shift during drag.
        // clipToBounds ensures Page 0 content (including At a Glance) never bleeds onto Page 1+.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .padding(horizontal = idleHorizontalPadding)
        ) {
            // Synchronized 120ms rounded workspace drag frame (matches At a Glance & × Remove timing).
            if (workspaceDragFrameAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = workspaceDragFrameAlpha }
                        .clip(cardShape)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.14f)
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.38f),
                            shape = cardShape
                        )
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // At a Glance slot lives STRICTLY inside Page 0 so it scrolls away cleanly on Page 1+.
                // Fades out over 120ms during active drag (excluding settle fade-out) so × Remove has clean space.
                if (page == 0 && showAtAGlance) {
                    AtAGlanceSlot(
                        settings = settings,
                        isDragActive = isWorkspaceDragChromeVisible,
                        useDarkText = useDarkAtAGlanceText,
                        onDateClick = onAtAGlanceClick,
                        onRefreshWeather = onRefreshWeather,
                        onRefreshChargeTime = onRefreshChargeTime,
                        onTurnOffTorch = onTurnOffTorch,
                        onAddHydrationGlass = onAddHydrationGlass,
                        onUndoHydrationGlass = onUndoHydrationGlass,
                        onSnoozeHydration15m = onSnoozeHydration15m,
                        onResetHydrationToday = onResetHydrationToday,
                        onOpenHydrationSettings = onOpenHydrationSettings,
                        onInteractionActiveChange = { isTouchingAtAGlance = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    )
                }

                // Grid hit-test bounds registered strictly on the rows area (below At a Glance on Page 0).
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 12.dp)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                val settled = !pagerState.isScrollInProgress &&
                                    pagerState.currentPage == page &&
                                    abs(pagerState.currentPageOffsetFraction) < 0.02f
                                dragController.registerPageGridBounds(
                                    page = page,
                                    bounds = coords.boundsInRoot(),
                                    isSettled = settled
                                )
                            }
                        }
                        .then(
                            if (isWidgetResizeActive) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { dragController.resizingWidgetId = null }
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    val cellWidth = maxWidth / columns
                    val cellHeight = maxHeight / rows
                    val cellWidthDpFloat = cellWidth.value
                    val cellHeightDpFloat = cellHeight.value
                    val cellWidthPx = with(density) { cellWidth.toPx() }
                    val cellHeightPx = with(density) { cellHeight.toPx() }
                    val widgetPadPx = with(density) { settings.widgetPaddingDp.dp.toPx() }

                    LaunchedEffect(cellWidthDpFloat, cellHeightDpFloat) {
                        if (cellWidthDpFloat > 0f && cellHeightDpFloat > 0f) {
                            dragController.widgetCellWidthDp = cellWidthDpFloat
                            dragController.widgetCellHeightDp = cellHeightDpFloat
                        }
                    }

                    // Live translucent footprint preview when moving a widget
                    val widgetMove = dragController.activeWidgetMove
                    if (widgetMove != null && !widgetMove.isOverRemove && widgetMove.targetPage == page) {
                        val previewShape = RoundedCornerShape(settings.widgetCornerRadiusDp.dp)
                        val pad = settings.widgetPaddingDp.dp
                        val previewColor = if (widgetMove.isValidTarget) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (widgetMove.targetCol * cellWidthPx + widgetPadPx).roundToInt(),
                                        y = (widgetMove.targetRow * cellHeightPx + widgetPadPx).roundToInt()
                                    )
                                }
                                .size(
                                    width = (cellWidth * widgetMove.item.spanX - pad * 2).coerceAtLeast(32.dp),
                                    height = (cellHeight * widgetMove.item.spanY - pad * 2).coerceAtLeast(32.dp)
                                )
                                .zIndex(30f)
                                .clip(previewShape)
                                .background(previewColor.copy(alpha = 0.20f))
                                .border(
                                    width = 2.dp,
                                    color = previewColor.copy(alpha = 0.88f),
                                    shape = previewShape
                                )
                        )
                    }

                    // Smoothly gliding, phase-deferred drop-target outline matching the exact icon footprint.
                    val previewPage = dragController.activeScrollTargetPage ?: pagerState.currentPage
                    val activeOutlineTarget = if (isDragging && page == previewPage) {
                        when (val target = dragController.hoveredTarget) {
                            is DropTarget.WorkspaceCell -> if (target.page == page) target else null
                            is DropTarget.MergeIntoItem -> if (target.page == page) target else null
                            else -> null
                        }
                    } else {
                        null
                    }
                    val iconBaseDp = if (columns >= 5) 50f else 56f
                    val iconSizeDp = (iconBaseDp * iconSizeScale).dp
                    val iconSizePx = with(density) { iconSizeDp.toPx() }
                    val appTopPadPx = with(density) { 4.dp.toPx() }

                    val outlineX = remember(page) { Animatable(0f) }
                    val outlineY = remember(page) { Animatable(0f) }
                    val outlineAlpha = remember(page) { Animatable(0f) }
                    var lastOutlineIsMerge by remember(page) { mutableStateOf(false) }

                    LaunchedEffect(activeOutlineTarget, cellWidthPx, cellHeightPx, iconSizePx) {
                        if (activeOutlineTarget != null) {
                            val col = when (activeOutlineTarget) {
                                is DropTarget.WorkspaceCell -> activeOutlineTarget.cellX
                                is DropTarget.MergeIntoItem -> activeOutlineTarget.cellX
                                else -> 0
                            }
                            val row = when (activeOutlineTarget) {
                                is DropTarget.WorkspaceCell -> activeOutlineTarget.cellY
                                is DropTarget.MergeIntoItem -> activeOutlineTarget.cellY
                                else -> 0
                            }
                            val isMerge = activeOutlineTarget is DropTarget.MergeIntoItem
                            lastOutlineIsMerge = isMerge
                            val targetCenterX = (col + 0.5f) * cellWidthPx
                            val targetCenterY = (row * cellHeightPx + appTopPadPx + iconSizePx / 2f)
                                .coerceIn(0f, (rows * cellHeightPx).coerceAtLeast(0f))

                            if (outlineAlpha.value <= 0.02f) {
                                outlineX.snapTo(targetCenterX)
                                outlineY.snapTo(targetCenterY)
                                outlineAlpha.animateTo(1f, animationSpec = tween(durationMillis = 100))
                            } else {
                                val glideSpec = spring<Float>(
                                    dampingRatio = 0.92f,
                                    stiffness = 950f
                                )
                                launch { outlineX.animateTo(targetCenterX, animationSpec = glideSpec) }
                                launch { outlineY.animateTo(targetCenterY, animationSpec = glideSpec) }
                                if (outlineAlpha.value < 1f) {
                                    launch { outlineAlpha.animateTo(1f, animationSpec = tween(durationMillis = 100)) }
                                }
                            }
                        } else if (outlineAlpha.value > 0f) {
                            outlineAlpha.animateTo(0f, animationSpec = tween(durationMillis = 100))
                        }
                    }

                    val outlineSizeDp = if (lastOutlineIsMerge) iconSizeDp + 16.dp else iconSizeDp + 12.dp
                    val outlineSizePx = with(density) { outlineSizeDp.toPx() }
                    val outlineShape = if (lastOutlineIsMerge) CircleShape else RoundedCornerShape(20.dp)
                    Box(
                        modifier = Modifier
                            .size(outlineSizeDp)
                            .zIndex(2f)
                            .graphicsLayer {
                                translationX = outlineX.value - outlineSizePx / 2f
                                translationY = outlineY.value - outlineSizePx / 2f
                                alpha = outlineAlpha.value
                            }
                            .clip(outlineShape)
                            .background(
                                Color.White.copy(alpha = if (lastOutlineIsMerge) 0.18f else 0.12f)
                            )
                            .border(
                                width = if (lastOutlineIsMerge) 2.dp else 1.5.dp,
                                color = Color.White.copy(alpha = if (lastOutlineIsMerge) 0.90f else 0.80f),
                                shape = outlineShape
                            )
                    )

                    // Render workspace items: simple clickable + hit-test registry ONLY (zero child drag gestures).
                    for (item in pageItems) {
                        val isHidden = dragController.isItemHiddenForDragOrSettle(item)
                        val isLongPressed = longPressCtx?.item?.id == item.id
                        val shouldPopIn = revealItemId != null && item.id == revealItemId

                        if (item.type == ItemType.APP) {
                            val app = findAppForWorkspaceItem(item, allApps) ?: continue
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
                                    .size(cellWidth, cellHeight)
                                    .offset {
                                        IntOffset(
                                            x = (item.cellX * cellWidthPx).roundToInt(),
                                            y = (item.cellY * cellHeightPx).roundToInt()
                                        )
                                    }
                                    .registerDragItem(
                                        dragController = dragController,
                                        key = "ws_${item.id}",
                                        infoProvider = {
                                            DraggableItemInfo(
                                                source = DragSource.WORKSPACE,
                                                item = item,
                                                displayApp = app,
                                                label = item.customLabel?.takeIf { it.isNotBlank() } ?: app.label,
                                                pageIndex = page
                                            )
                                        }
                                    )
                                    .graphicsLayer {
                                        alpha = if (isHidden) 0f else 1f
                                    },
                                contentAlignment = Alignment.TopCenter
                            ) {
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
                                    labelOverride = item.customLabel,
                                    shortcutIconOverride = shortcutIcon,
                                    labelFontScale = labelFontScale,
                                    iconSize = ((if (columns >= 5) 50f else 56f) * iconSizeScale).dp,
                                    showLabel = !hideHomeAppLabels,
                                    overWallpaper = true,
                                    isExternalLongPressed = isLongPressed,
                                    popInTrigger = shouldPopIn,
                                    hapticFeedbackEnabled = hapticFeedbackEnabled
                                )
                            }
                        } else if (item.type == ItemType.FOLDER) {
                            val childItems = remember(folderChildrenById, item.id) {
                                folderChildrenById[item.id.toString()].orEmpty()
                                    .distinctBy { "${it.packageName.orEmpty()}::${it.activityName.orEmpty()}::${it.shortcutId.orEmpty()}" }
                            }
                            val childApps = remember(childItems, allApps) {
                                childItems.mapNotNull { findAppForWorkspaceItem(it, allApps) }
                            }

                            Box(
                                modifier = Modifier
                                    .size(cellWidth, cellHeight)
                                    .offset {
                                        IntOffset(
                                            x = (item.cellX * cellWidthPx).roundToInt(),
                                            y = (item.cellY * cellHeightPx).roundToInt()
                                        )
                                    }
                                    .registerDragItem(
                                        dragController = dragController,
                                        key = "ws_${item.id}",
                                        infoProvider = {
                                            DraggableItemInfo(
                                                source = DragSource.WORKSPACE,
                                                item = item,
                                                folderChildApps = childApps,
                                                label = item.folderName?.takeIf { it.isNotBlank() } ?: "Folder",
                                                pageIndex = page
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
                                    },
                                contentAlignment = Alignment.TopCenter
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
                                    showLabel = !hideHomeAppLabels,
                                    overWallpaper = true,
                                    iconSizeScale = iconSizeScale * (if (columns >= 5) 50f / 56f else 1f),
                                    labelFontScale = labelFontScale,
                                    isExternalLongPressed = isLongPressed,
                                    hapticFeedbackEnabled = hapticFeedbackEnabled
                                )
                            }
                        } else if (item.type == ItemType.WIDGET && widgetHostManager != null) {
                            key(item.id, item.appWidgetId, item.pageIndex, widgetThemeVersion) {
                                val providerInfo = remember(item.appWidgetId, widgetThemeVersion) {
                                    widgetHostManager.getAppWidgetInfo(item.appWidgetId)
                                }
                                if (providerInfo != null) {
                                val isBeingResized = dragController.resizingWidgetId == item.id
                                val isBeingMoved = widgetMove?.item?.id == item.id
                                val widgetShape = RoundedCornerShape(settings.widgetCornerRadiusDp.dp)
                                val padDp = settings.widgetPaddingDp.dp
                                var forceNextWidgetSize by remember { mutableStateOf(true) }

                                var liveCol by remember(item.id, item.cellX, isBeingResized) { mutableIntStateOf(item.cellX) }
                                var liveRow by remember(item.id, item.cellY, isBeingResized) { mutableIntStateOf(item.cellY) }
                                var liveSpanX by remember(item.id, item.spanX, isBeingResized) {
                                    mutableIntStateOf(item.spanX.coerceAtLeast(1))
                                }
                                var liveSpanY by remember(item.id, item.spanY, isBeingResized) {
                                    mutableIntStateOf(item.spanY.coerceAtLeast(1))
                                }

                                val renderCol = if (isBeingResized) liveCol else item.cellX
                                val renderRow = if (isBeingResized) liveRow else item.cellY
                                val renderSpanX = if (isBeingResized) liveSpanX else item.spanX.coerceAtLeast(1)
                                val renderSpanY = if (isBeingResized) liveSpanY else item.spanY.coerceAtLeast(1)

                                val innerWidthDp = (cellWidth * renderSpanX - padDp * 2).coerceAtLeast(40.dp)
                                val innerHeightDp = (cellHeight * renderSpanY - padDp * 2).coerceAtLeast(40.dp)

                                val highlightAlpha by animateFloatAsState(
                                    targetValue = if (shouldPopIn) 0.9f else 0f,
                                    animationSpec = tween(durationMillis = 360),
                                    label = "widgetRevealBorder"
                                )

                                var widgetRootBounds by remember(item.id) {
                                    mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
                                }
                                val latestItem by rememberUpdatedState(item)

                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                x = (renderCol * cellWidthPx + widgetPadPx).roundToInt(),
                                                y = (renderRow * cellHeightPx + widgetPadPx).roundToInt()
                                            )
                                        }
                                        .size(width = innerWidthDp, height = innerHeightDp)
                                        .zIndex(if (isBeingResized) 25f else 5f)
                                        .onGloballyPositioned { coords ->
                                            if (coords.isAttached) {
                                                widgetRootBounds = coords.boundsInRoot()
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = if (isBeingMoved) 0.25f else 1f
                                            scaleX = 1f
                                            scaleY = 1f
                                            translationX = 0f
                                            translationY = 0f
                                        }
                                        .clip(widgetShape)
                                        .then(
                                            if (highlightAlpha > 0.01f) {
                                                Modifier.border(
                                                    width = 2.5.dp,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = highlightAlpha),
                                                    shape = widgetShape
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            val holder = FrameLayout(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                            }
                                            val hostView = widgetHostManager.getOrCreateHostView(
                                                activityContext = ctx,
                                                appWidgetId = item.appWidgetId,
                                                info = providerInfo
                                            )
                                            widgetHostManager.attachHostView(holder, hostView)
                                            hostView.requestLayout()
                                            hostView.invalidate()
                                            holder.tag = hostView
                                            holder
                                        },
                                        update = { holder ->
                                            val hostView = widgetHostManager.getOrCreateHostView(
                                                activityContext = holder.context,
                                                appWidgetId = item.appWidgetId,
                                                info = providerInfo
                                            )
                                            val reattached = widgetHostManager.attachHostView(holder, hostView)
                                            holder.tag = hostView
                                            hostView.onWidgetLongPress = { _, _ ->
                                                if (dragController.activeDrag == null &&
                                                    dragController.activeWidgetMove == null &&
                                                    dragController.resizingWidgetId == null
                                                ) {
                                                    dragController.widgetActionContext = WidgetActionContext(
                                                        item = latestItem,
                                                        anchorBoundsRoot = widgetRootBounds
                                                    )
                                                }
                                            }
                                            val shouldForceSize = reattached || forceNextWidgetSize
                                            hostView.notifyWidgetSize(
                                                widthDp = innerWidthDp.value,
                                                heightDp = innerHeightDp.value,
                                                force = shouldForceSize
                                            )
                                            if (shouldForceSize) {
                                                forceNextWidgetSize = false
                                                hostView.requestLayout()
                                                hostView.invalidate()
                                            }
                                        },
                                        onRelease = { holder ->
                                            val cached = holder.tag as? com.example.pixelclonelauncher.data.widgets.LauncherAppWidgetHostView
                                            widgetHostManager.detachHostViewIfOwned(holder, cached)
                                            holder.tag = null
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                if (isBeingResized) {
                                    val limits = remember(providerInfo, columns, rows, cellWidthDpFloat, cellHeightDpFloat) {
                                        widgetHostManager.getResizeLimits(
                                            info = providerInfo,
                                            maxCols = columns,
                                            maxRows = rows,
                                            cellWidthDp = cellWidthDpFloat,
                                            cellHeightDp = cellHeightDpFloat
                                        )
                                    }
                                    Box(modifier = Modifier.fillMaxSize().zIndex(40f)) {
                                        WidgetResizeOverlay(
                                            widget = item,
                                            allItems = items,
                                            limits = limits,
                                            cellWidth = cellWidth,
                                            cellHeight = cellHeight,
                                            columns = columns,
                                            rows = rows,
                                            cornerRadiusDp = settings.widgetCornerRadiusDp,
                                            paddingDp = settings.widgetPaddingDp,
                                            hapticFeedbackEnabled = hapticFeedbackEnabled,
                                            onLiveBoundsChange = { col, row, sx, sy ->
                                                liveCol = col
                                                liveRow = row
                                                liveSpanX = sx
                                                liveSpanY = sy
                                            },
                                            onCommitBounds = { col, row, sx, sy ->
                                                liveCol = col
                                                liveRow = row
                                                liveSpanX = sx
                                                liveSpanY = sy
                                                onWidgetResizeCommit?.invoke(item.id, col, row, sx, sy)
                                            }
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun findAppForWorkspaceItem(item: WorkspaceItemEntity, allApps: List<AppInfo>): AppInfo? {
    val pkg = item.packageName ?: return null
    return allApps.find {
        it.packageName == pkg && (item.activityName == null || it.activityName == item.activityName)
    } ?: allApps.find { it.packageName == pkg }
}
