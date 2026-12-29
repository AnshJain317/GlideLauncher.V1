package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import android.os.UserHandle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.home.glance.AtAGlanceSlot

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkspaceGrid(
    items: List<WorkspaceItemEntity>,
    allApps: List<AppInfo>,
    pagerState: PagerState,
    dragController: LauncherDragController,
    settings: LauncherSettings,
    showAtAGlance: Boolean = true,
    useDarkAtAGlanceText: Boolean = false,
    onAtAGlanceClick: () -> Unit = {},
    onRefreshWeather: () -> Unit = {},
    onRefreshChargeTime: () -> Unit = {},
    onTurnOffTorch: () -> Unit = {},
    onAddHydrationGlass: () -> Unit = {},
    onSnoozeHydration15m: () -> Unit = {},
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
        dragController.currentWorkspacePage = pagerState.currentPage
        dragController.refreshHoveredTarget()
    }

    val cardShape = RoundedCornerShape(24.dp)
    val longPressCtx = dragController.longPressContext
    var isTouchingAtAGlance by remember { mutableStateOf(false) }

    // Full-width HorizontalPager (0.dp contentPadding) so grid cell coordinates NEVER jump mid-drag.
    HorizontalPager(
        state = pagerState,
        userScrollEnabled = dragController.activeDrag == null && !isTouchingAtAGlance,
        beyondViewportPageCount = 1,
        contentPadding = PaddingValues(0.dp),
        pageSpacing = 0.dp,
        modifier = modifier.fillMaxSize()
    ) { page ->
        val pageItems = remember(items, page) {
            items.filter {
                it.pageIndex == page &&
                    it.container == ContainerType.WORKSPACE &&
                    it.folderId == null
            }
        }
        val pageOccupants = remember(pageItems) {
            pageItems.associate { (it.cellX to it.cellY) to it.id }
        }

        LaunchedEffect(page, pageOccupants) {
            dragController.updatePageOccupants(page, pageOccupants)
        }

        DisposableEffect(page) {
            onDispose {
                dragController.clearPageGridBounds(page)
                dragController.clearPageOccupants(page)
            }
        }

        val isDragging = dragController.activeDrag != null

        // Fixed horizontal padding applied inside each page so bounds never shift during drag.
        // clipToBounds ensures Page 0 content (including At a Glance) never bleeds onto Page 1+.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .padding(horizontal = idleHorizontalPadding)
                .then(
                    if (isDragging) {
                        Modifier
                            .clip(cardShape)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.14f)
                            )
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.38f),
                                shape = cardShape
                            )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // At a Glance slot lives STRICTLY inside Page 0 so it scrolls away cleanly on Page 1+.
                if (page == 0 && showAtAGlance) {
                    AtAGlanceSlot(
                        settings = settings,
                        isDragActive = dragController.isDragging,
                        useDarkText = useDarkAtAGlanceText,
                        onDateClick = onAtAGlanceClick,
                        onRefreshWeather = onRefreshWeather,
                        onRefreshChargeTime = onRefreshChargeTime,
                        onTurnOffTorch = onTurnOffTorch,
                        onAddHydrationGlass = onAddHydrationGlass,
                        onSnoozeHydration15m = onSnoozeHydration15m,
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
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                dragController.registerPageGridBounds(page, coords.boundsInRoot())
                            }
                        }
                ) {
                    val cellWidth = maxWidth / columns
                    val cellHeight = maxHeight / rows

                    // Crisp drop preview strictly on the active target cell.
                    if (isDragging && page == pagerState.currentPage) {
                        when (val target = dragController.hoveredTarget) {
                            is DropTarget.WorkspaceCell -> {
                                if (target.page == page) {
                                    Box(
                                        modifier = Modifier
                                            .size(cellWidth, cellHeight)
                                            .offset(
                                                x = cellWidth * target.cellX,
                                                y = cellHeight * target.cellY
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size((56 * iconSizeScale + 12).dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Color.White.copy(alpha = 0.12f))
                                                .border(
                                                    width = 1.5.dp,
                                                    color = Color.White.copy(alpha = 0.80f),
                                                    shape = RoundedCornerShape(20.dp)
                                                )
                                        )
                                    }
                                }
                            }

                            is DropTarget.MergeIntoItem -> {
                                if (target.page == page) {
                                    Box(
                                        modifier = Modifier
                                            .size(cellWidth, cellHeight)
                                            .offset(
                                                x = cellWidth * target.cellX,
                                                y = cellHeight * target.cellY
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size((56 * iconSizeScale + 16).dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.18f))
                                                .border(
                                                    width = 2.dp,
                                                    color = Color.White.copy(alpha = 0.90f),
                                                    shape = CircleShape
                                                )
                                        )
                                    }
                                }
                            }

                            else -> Unit
                        }
                    }

                    // Render workspace items: simple clickable + hit-test registry ONLY (zero child drag gestures).
                    for (item in pageItems) {
                        val isHidden = dragController.activeDrag?.itemId == item.id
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
                                    .offset(x = cellWidth * item.cellX, y = cellHeight * item.cellY)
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
                                    iconSize = (56 * iconSizeScale).dp,
                                    showLabel = !hideHomeAppLabels,
                                    overWallpaper = true,
                                    isExternalLongPressed = isLongPressed,
                                    popInTrigger = shouldPopIn,
                                    hapticFeedbackEnabled = hapticFeedbackEnabled
                                )
                            }
                        } else if (item.type == ItemType.FOLDER) {
                            val childItems = items
                                .filter { it.folderId == item.id.toString() }
                                .distinctBy { "${it.packageName.orEmpty()}::${it.activityName.orEmpty()}::${it.shortcutId.orEmpty()}" }
                            val childApps = childItems.mapNotNull { findAppForWorkspaceItem(it, allApps) }

                            Box(
                                modifier = Modifier
                                    .size(cellWidth, cellHeight)
                                    .offset(x = cellWidth * item.cellX, y = cellHeight * item.cellY)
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
                                    iconSizeScale = iconSizeScale,
                                    labelFontScale = labelFontScale,
                                    isExternalLongPressed = isLongPressed,
                                    hapticFeedbackEnabled = hapticFeedbackEnabled
                                )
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
