package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import android.os.UserHandle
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.ui.HomeRevealEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    onSnoozeHydration15m: () -> Unit = {},
    onEmptySpaceLongPress: () -> Unit,
    onEmptySpaceDoubleTap: () -> Unit = {},
    onSearchClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onLensClick: () -> Unit,
    onShortcutClick: (SearchPillShortcut) -> Unit,
    modifier: Modifier = Modifier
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

    // Append ONE temporary empty page on the right while activeDrag != null.
    val activeDrag = dragController.activeDrag
    val lastPageItems = remember(workspaceRootItems, savedPageCount) {
        workspaceRootItems.filter { it.pageIndex == savedPageCount - 1 }
    }
    val shouldAppendVirtualPage = activeDrag != null &&
        savedPageCount < MAX_WORKSPACE_PAGES &&
        (savedPageCount == 1 || lastPageItems.any { it.id != activeDrag.itemId })

    val effectivePageCount = if (shouldAppendVirtualPage) savedPageCount + 1 else savedPageCount
    val latestEffectivePageCount by rememberUpdatedState(effectivePageCount)
    val pagerState = rememberPagerState(pageCount = { effectivePageCount })

    // Prune back to the last valid page automatically when drag ends or trailing page is empty.
    LaunchedEffect(effectivePageCount) {
        if (pagerState.currentPage >= effectivePageCount) {
            pagerState.animateScrollToPage((effectivePageCount - 1).coerceAtLeast(0))
        }
    }

    // Scroll cleanly to destination page when an app or shortcut is added from App Drawer.
    LaunchedEffect(homeRevealEvent?.token) {
        val event = homeRevealEvent ?: return@LaunchedEffect
        val targetPage = event.pageIndex.coerceIn(0, (latestEffectivePageCount - 1).coerceAtLeast(0))
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
        delay(650L)
        onRevealEventHandled()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

        // Discrete edge computed directly from activeDrag.pointerX.
        val edge = when {
            activeDrag == null -> DragEdge.NONE
            activeDrag.pointerX < screenWidthPx * 0.14f && pagerState.currentPage > 0 -> DragEdge.LEFT
            activeDrag.pointerX > screenWidthPx * 0.86f && pagerState.currentPage < effectivePageCount - 1 -> DragEdge.RIGHT
            else -> DragEdge.NONE
        }

        LaunchedEffect(activeDrag != null, edge) {
            if (dragController.activeDrag != null && edge != DragEdge.NONE) {
                delay(350L)
                while (isActive && dragController.activeDrag != null) {
                    val target = when (edge) {
                        DragEdge.LEFT -> (pagerState.currentPage - 1).coerceAtLeast(0)
                        DragEdge.RIGHT -> (pagerState.currentPage + 1)
                            .coerceAtMost((latestEffectivePageCount - 1).coerceAtLeast(0))
                        DragEdge.NONE -> pagerState.currentPage
                    }
                    if (target != pagerState.currentPage) {
                        pagerState.animateScrollToPage(target)
                        dragController.currentWorkspacePage = target
                        dragController.refreshHoveredTarget()
                    }
                    delay(600L)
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
                            if (dragController.activeDrag == null && dragController.longPressedItem == null) {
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
                    showAtAGlance = showAtAGlance,
                    useDarkAtAGlanceText = useDarkAtAGlanceText,
                    onAtAGlanceClick = onAtAGlanceClick,
                    onRefreshWeather = onRefreshWeather,
                    onRefreshChargeTime = onRefreshChargeTime,
                    onTurnOffTorch = onTurnOffTorch,
                    onAddHydrationGlass = onAddHydrationGlass,
                    onSnoozeHydration15m = onSnoozeHydration15m,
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
                        .padding(bottom = 6.dp),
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
                    isDarkTheme = isDarkTheme,
                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                    modifier = Modifier.padding(horizontal = horizontalPadding)
                )

                Spacer(modifier = Modifier.height(16.dp))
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
    }
}

private const val MAX_WORKSPACE_PAGES = 6
