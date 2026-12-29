package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.ui.components.AppIconTile

/**
 * 100% Room-backed DockBar displaying items where container == DOCK ordered by cellX
 * from 0 until slotCount. Theme-aware tonal pill background/border wrapped in animateColorAsState.
 */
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
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    hapticFeedbackEnabled: Boolean = true,
    onPinnedShortcutClick: ((pkg: String, shortcutId: String, userHandle: android.os.UserHandle, bounds: Rect?) -> Unit)? = null,
    iconSize: Dp = if (slotCount <= 4) (58 * iconSizeScale).dp else (54 * iconSizeScale).dp
) {
    val context = LocalContext.current

    LaunchedEffect(slotCount) {
        dragController.dockSlotCount = slotCount
        dragController.clearDockSlotsFrom(slotCount)
    }

    DisposableEffect(dragController) {
        onDispose {
            dragController.clearAllDockBounds()
        }
    }

    val dockItems = remember(workspaceItems) {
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

    val longPressCtx = dragController.longPressContext

    val pillShape = RoundedCornerShape(32.dp)
    val rowModifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 560.dp)
        .heightIn(min = iconSize + 14.dp)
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

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until slotCount) {
                val item = dockItems.find { it.cellX == index }
                val isHovered = dragController.isDockSlotHovered(index)
                val isHidden = item != null && dragController.activeDrag?.itemId == item.id
                val showMergeRing = isHovered &&
                    item != null &&
                    !isHidden &&
                    dragController.activeDrag?.source == DragSource.DRAWER &&
                    dragController.activeDrag?.item?.type != ItemType.FOLDER

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = iconSize + 12.dp)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                dragController.registerDockSlotBounds(index, coords.boundsInRoot())
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isHovered) {
                        if (showMergeRing) {
                            Box(
                                modifier = Modifier
                                    .size(iconSize + 14.dp)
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
                                                    label = item.customLabel?.takeIf { it.isNotBlank() } ?: app.label
                                                )
                                            }
                                        )
                                        .graphicsLayer {
                                            alpha = if (isHidden) 0f else 1f
                                        },
                                    contentAlignment = Alignment.Center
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
                                        shortcutIconOverride = shortcutIcon,
                                        iconSize = iconSize,
                                        showLabel = false,
                                        overWallpaper = true,
                                        isExternalLongPressed = isLongPressed,
                                        hapticFeedbackEnabled = hapticFeedbackEnabled
                                    )
                                }
                            }
                        } else if (item.type == ItemType.FOLDER) {
                            val childItems = workspaceItems
                                .filter { it.folderId == item.id.toString() }
                                .distinctBy { "${it.packageName.orEmpty()}::${it.activityName.orEmpty()}::${it.shortcutId.orEmpty()}" }
                            val childApps = childItems.mapNotNull { findAppForWorkspaceItem(it, allApps) }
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
                                                label = item.folderName?.takeIf { it.isNotBlank() } ?: "Folder"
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
