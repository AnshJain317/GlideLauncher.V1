package com.example.pixelclonelauncher.ui.drawer

import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.home.DragSource
import com.example.pixelclonelauncher.ui.home.DraggableItemInfo
import com.example.pixelclonelauncher.ui.home.LauncherDragController
import com.example.pixelclonelauncher.ui.home.registerDragItem

/**
 * Continuous, uniform app grid matching stock Android 17 Pixel Launcher in both Light and Dark
 * themes: suggested apps row directly beneath search (no header), centered short divider,
 * and automatic high-contrast white labels with drop shadow when drawer opacity drops below 35%.
 */
@Composable
fun AppGrid(
    apps: List<AppInfo>,
    suggestedApps: List<AppInfo>,
    searchQuery: String,
    isLoading: Boolean,
    hideAppLabels: Boolean,
    showSuggestedApps: Boolean,
    lowOpacityContrast: Boolean,
    columnCount: Int,
    iconSize: Dp,
    gridState: LazyGridState,
    bottomContentPadding: Dp,
    dragController: LauncherDragController,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    hapticFeedbackEnabled: Boolean = true
) {
    val isSearching = searchQuery.isNotBlank()
    val showSuggestedHeader = !isSearching && showSuggestedApps && suggestedApps.isNotEmpty()
    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val contrastShadow = if (lowOpacityContrast) {
        Shadow(
            color = Color.Black.copy(alpha = 0.60f),
            offset = Offset(0f, 1.5f),
            blurRadius = 5f
        )
    } else {
        null
    }

    val labelColor = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.onSurface
    val dividerColor by animateColorAsState(
        targetValue = if (useWhiteLabels) {
            Color.White.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerDividerColor"
    )
    val emptyTextColor by animateColorAsState(
        targetValue = if (useWhiteLabels) {
            Color.White.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerEmptyTextColor"
    )
    val scrollThumbColor by animateColorAsState(
        targetValue = if (useWhiteLabels) {
            Color.White
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerScrollThumbColor"
    )
    val longPressCtx = dragController.longPressContext

    DisposableEffect(dragController) {
        onDispose {
            dragController.drawerGridBoundsRoot = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            isLoading && apps.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = if (lowOpacityContrast) Color.White else MaterialTheme.colorScheme.primary
                    )
                }
            }

            isSearching && apps.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = stringResource(R.string.no_apps_found, searchQuery.trim()),
                        style = MaterialTheme.typography.bodyLarge.copy(shadow = contrastShadow),
                        color = emptyTextColor,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columnCount),
                    userScrollEnabled = dragController.activeDrag == null,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = bottomContentPadding + 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(if (hideAppLabels) 14.dp else 10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                dragController.drawerGridBoundsRoot = coords.boundsInRoot()
                            }
                        }
                ) {
                    if (showSuggestedHeader) {
                        item(
                            key = "suggested_apps_row",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            SuggestedAppsRow(
                                suggestedApps = suggestedApps,
                                slotCount = columnCount,
                                hideAppLabels = hideAppLabels,
                                lowOpacityContrast = lowOpacityContrast,
                                dragController = dragController,
                                getCachedIcon = getCachedIcon,
                                loadIcon = loadIcon,
                                onAppClick = onAppClick,
                                iconSize = iconSize,
                                isDarkTheme = isDarkTheme,
                                hapticFeedbackEnabled = hapticFeedbackEnabled,
                                modifier = Modifier.padding(top = 0.dp, bottom = 2.dp)
                            )
                        }
                    }

                    if (!isSearching && showSuggestedHeader) {
                        item(
                            key = "all_apps_divider",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(112.dp)
                                        .height(1.5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(dividerColor)
                                )
                            }
                        }
                    }

                    items(
                        items = apps,
                        key = { if (isSearching) "search_${it.componentKey}" else it.componentKey }
                    ) { app ->
                        val itemKey = if (isSearching) "drawer_search_${app.componentKey}" else "drawer_${app.componentKey}"
                        val isLongPressed = longPressCtx?.source == DragSource.DRAWER &&
                            longPressCtx.item == null &&
                            longPressCtx.app?.componentKey == app.componentKey
                        Box(
                            modifier = Modifier.registerDragItem(
                                dragController = dragController,
                                key = itemKey,
                                infoProvider = {
                                    DraggableItemInfo(
                                        source = DragSource.DRAWER,
                                        drawerApp = app,
                                        displayApp = app,
                                        label = app.label
                                    )
                                }
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIconTile(
                                app = app,
                                getCachedIcon = getCachedIcon,
                                loadIcon = loadIcon,
                                onClick = { clicked, bounds ->
                                    if (dragController.activeDrag == null) {
                                        onAppClick(clicked, bounds)
                                    }
                                },
                                iconSize = iconSize,
                                showLabel = !hideAppLabels,
                                overWallpaper = lowOpacityContrast,
                                labelColorOverride = labelColor,
                                useLabelShadow = lowOpacityContrast,
                                isExternalLongPressed = isLongPressed,
                                hapticFeedbackEnabled = hapticFeedbackEnabled,
                                isAppDrawer = true
                            )
                        }
                    }
                }

                // Slim stock Android 17 vertical scrollbar thumb on the right edge.
                DrawerScrollThumb(
                    gridState = gridState,
                    columnCount = columnCount,
                    bottomInset = bottomContentPadding + 24.dp,
                    thumbColor = scrollThumbColor,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 5.dp, top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun DrawerScrollThumb(
    gridState: LazyGridState,
    columnCount: Int,
    bottomInset: Dp,
    thumbColor: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val thumbAlpha by animateFloatAsState(
        targetValue = if (gridState.isScrollInProgress) 0.78f else 0.38f,
        animationSpec = tween(durationMillis = if (gridState.isScrollInProgress) 90 else 420),
        label = "drawerScrollThumbAlpha"
    )
    val thumbMetrics by remember(gridState, columnCount, bottomInset) {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleItems = layoutInfo.visibleItemsInfo
            val viewportHeight = layoutInfo.viewportSize.height.toFloat()
            val bottomPaddingPx = with(density) { bottomInset.toPx() }
            val trackHeight = (viewportHeight - bottomPaddingPx - with(density) { 16.dp.toPx() })
                .coerceAtLeast(0f)

            if (totalItems == 0 || visibleItems.isEmpty() || trackHeight <= 0f) {
                return@derivedStateOf null
            }

            val avgItemHeight = visibleItems.map { it.size.height }.average().toFloat()
                .coerceAtLeast(1f)
            val estimatedRows = ((totalItems + columnCount - 1) / columnCount).coerceAtLeast(1)
            val estimatedContentHeight = estimatedRows * avgItemHeight
            if (estimatedContentHeight <= viewportHeight * 1.05f) {
                return@derivedStateOf null
            }

            val minThumbPx = with(density) { 36.dp.toPx() }
            val thumbHeightPx = ((viewportHeight / estimatedContentHeight) * trackHeight)
                .coerceIn(minThumbPx, trackHeight * 0.45f)

            val firstVisibleRow = gridState.firstVisibleItemIndex / columnCount
            val maxScrollPx = (estimatedContentHeight - viewportHeight).coerceAtLeast(1f)
            val scrollPx = (firstVisibleRow * avgItemHeight + gridState.firstVisibleItemScrollOffset)
                .coerceIn(0f, maxScrollPx)
            val fraction = (scrollPx / maxScrollPx).coerceIn(0f, 1f)
            val offsetY = fraction * (trackHeight - thumbHeightPx)
            thumbHeightPx to offsetY
        }
    }

    val metrics = thumbMetrics ?: return
    val thumbHeightDp = with(density) { metrics.first.toDp() }
    Box(
        modifier = modifier
            .width(3.dp)
            .height(thumbHeightDp)
            .graphicsLayer {
                translationY = metrics.second
                alpha = thumbAlpha
            }
            .clip(RoundedCornerShape(50))
            .background(thumbColor)
    )
}
