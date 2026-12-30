package com.example.pixelclonelauncher.ui.drawer

import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.DrawerFolder
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.search.CalendarSearchResult
import com.example.pixelclonelauncher.data.search.ContactSearchResult
import com.example.pixelclonelauncher.data.search.DeepLinkTarget
import com.example.pixelclonelauncher.data.search.DrawerShortcutResult
import com.example.pixelclonelauncher.data.search.SettingsSearchResult
import com.example.pixelclonelauncher.data.search.UniversalSearchResults
import com.example.pixelclonelauncher.ui.home.LauncherDragController
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion

/**
 * Translucent frosted Material 3 Expressive bottom sheet App Drawer over blurred live wallpaper
 * (Android 12+ cross-window blur), dynamically reacting to BOTH System Light & Dark themes while
 * preserving 0%–100% direct opacity control and high-contrast white labels below 35% opacity.
 */
@Composable
fun AppDrawerSheet(
    apps: List<AppInfo>,
    suggestedApps: List<AppInfo>,
    searchQuery: String,
    isLoading: Boolean,
    enableBlur: Boolean,
    sheetOpacity: Float,
    showSearchBar: Boolean,
    showSuggestedApps: Boolean,
    gridColumns: Int,
    hideAppLabels: Boolean,
    gridState: LazyGridState,
    focusRequester: FocusRequester,
    progressProvider: () -> Float,
    dragController: LauncherDragController,
    onDragDeltaPx: (Float) -> Unit,
    onDragStopped: (velocityPxPerSec: Float) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSearchSubmit: () -> Unit,
    onVoiceClick: () -> Unit,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    modifier: Modifier = Modifier,
    universalResults: UniversalSearchResults = UniversalSearchResults(),
    showVoiceButton: Boolean = true,
    onShortcutClick: (DrawerShortcutResult, Rect?) -> Unit = { _, _ -> },
    onSettingClick: (SettingsSearchResult) -> Unit = {},
    onCalendarEventClick: (CalendarSearchResult) -> Unit = {},
    onContactClick: (ContactSearchResult) -> Unit = {},
    onContactCallClick: (String) -> Unit = {},
    onContactMessageClick: (String) -> Unit = {},
    onDeepLinkClick: (DeepLinkTarget) -> Unit = {},
    onTopMatchBoundsChanged: (Rect?) -> Unit = {},
    onSearchFocusChanged: (Boolean) -> Unit = {},
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    hapticFeedbackEnabled: Boolean = true,
    drawerFolders: List<DrawerFolder> = emptyList(),
    folderShape: String = "Circle",
    showSectionHeaders: Boolean = false,
    onDrawerFolderClick: (DrawerFolder) -> Unit = {}
) {
    val density = LocalDensity.current
    val navBarHeightDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val bottomInsetDp = with(density) {
        WindowInsets.navigationBars.union(WindowInsets.ime).getBottom(this).toDp()
    }

    val nestedScrollConnection = remember(gridState, onDragDeltaPx, onDragStopped) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (dragController.isDrawerDragActive) return Offset.Zero
                val progress = progressProvider()
                if (progress < 0.999f && available.y != 0f) {
                    onDragDeltaPx(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (dragController.isDrawerDragActive) return Offset.Zero
                val atTop = gridState.firstVisibleItemIndex == 0 &&
                    gridState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f && source == NestedScrollSource.UserInput) {
                    onDragDeltaPx(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragController.isDrawerDragActive) return Velocity.Zero
                val progress = progressProvider()
                if (progress < 0.999f) {
                    onDragStopped(available.y)
                    return available
                }
                val atTop = gridState.firstVisibleItemIndex == 0 &&
                    gridState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 450f) {
                    onDragStopped(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val headerDragState = rememberDraggableState { delta ->
        onDragDeltaPx(delta)
    }

    val motion = LocalLauncherMotion.current
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val resolvedOpacity = sheetOpacity.coerceIn(
        LauncherPreferencesDataStore.MIN_OPACITY,
        LauncherPreferencesDataStore.MAX_OPACITY
    )
    val lowOpacityContrast = resolvedOpacity < LauncherPreferencesDataStore.LOW_OPACITY_CONTRAST_THRESHOLD

    val targetBaseColor = if (isDarkTheme) {
        lerp(
            Color(0xFF282D38),
            MaterialTheme.colorScheme.surfaceContainerHigh,
            0.22f
        )
    } else {
        lerp(
            Color(0xFFEDF0F7),
            MaterialTheme.colorScheme.surfaceContainerHigh,
            0.35f
        )
    }
    val sheetBackgroundColor by animateColorAsState(
        targetValue = targetBaseColor.copy(alpha = resolvedOpacity),
        animationSpec = motion.shortFadeSpec(220),
        label = "drawerSheetBg"
    )
    val topRimColor by animateColorAsState(
        targetValue = if (isDarkTheme) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color.White.copy(alpha = 0.65f)
        },
        animationSpec = motion.shortFadeSpec(220),
        label = "drawerTopRim"
    )
    val handlePillColor by animateColorAsState(
        targetValue = if (isDarkTheme || lowOpacityContrast) {
            Color.White.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f)
        },
        animationSpec = motion.shortFadeSpec(220),
        label = "drawerHandlePill"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val effectiveColumns = when {
            maxWidth >= 840.dp -> 6
            maxWidth >= 600.dp -> 5
            else -> gridColumns.coerceIn(4, 5)
        }
        val iconSize = if (effectiveColumns >= 5) 50.dp else 56.dp
        val headerHorizontalPadding = if (maxWidth >= 600.dp) 28.dp else 16.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = progressProvider().coerceIn(0f, 1f)
                    val isDraggingFromDrawer = dragController.isDrawerDragActive
                    val scale = lerpFloat(0.95f, 1f, progress)
                    translationY = (1f - progress) * containerHeightPx
                    scaleX = scale
                    scaleY = scale
                    alpha = if (isDraggingFromDrawer) 0f else (progress * 1.45f).coerceIn(0f, 1f)
                }
                // Apply status bar inset + 4dp gap BEFORE clipping/background so rounded corners
                // stay cleanly visible beneath the blurred wallpaper status bar strip.
                .statusBarsPadding()
                .padding(top = 4.dp)
                .clip(sheetShape)
                .background(sheetBackgroundColor)
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(topRimColor, Color.Transparent),
                        startY = 0f,
                        endY = 96f
                    ),
                    shape = sheetShape
                )
                .nestedScroll(nestedScrollConnection)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Draggable top pill handle + optional elevated search bar region.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = headerDragState,
                            onDragStopped = { velocity -> onDragStopped(velocity) }
                        )
                        .padding(horizontal = headerHorizontalPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(handlePillColor)
                    )

                    if (showSearchBar) {
                        Spacer(modifier = Modifier.height(10.dp))

                        DrawerSearchBar(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            onClearClick = onClearSearch,
                            onSearchSubmit = onSearchSubmit,
                            onVoiceClick = onVoiceClick,
                            focusRequester = focusRequester,
                            hasQuickLaunchMatch = searchQuery.isNotBlank() && apps.isNotEmpty(),
                            showVoiceButton = showVoiceButton,
                            onFocusChanged = onSearchFocusChanged,
                            isDarkTheme = isDarkTheme,
                            lowOpacityContrast = lowOpacityContrast
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                AppGrid(
                    apps = apps,
                    suggestedApps = suggestedApps,
                    searchQuery = searchQuery,
                    isLoading = isLoading,
                    hideAppLabels = hideAppLabels,
                    showSuggestedApps = showSuggestedApps,
                    lowOpacityContrast = lowOpacityContrast,
                    columnCount = effectiveColumns,
                    iconSize = iconSize,
                    gridState = gridState,
                    bottomContentPadding = bottomInsetDp,
                    dragController = dragController,
                    getCachedIcon = getCachedIcon,
                    loadIcon = loadIcon,
                    onAppClick = onAppClick,
                    universalResults = universalResults,
                    onShortcutClick = onShortcutClick,
                    onSettingClick = onSettingClick,
                    onCalendarEventClick = onCalendarEventClick,
                    onContactClick = onContactClick,
                    onContactCallClick = onContactCallClick,
                    onContactMessageClick = onContactMessageClick,
                    onDeepLinkClick = onDeepLinkClick,
                    onTopMatchBoundsChanged = onTopMatchBoundsChanged,
                    isDarkTheme = isDarkTheme,
                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                    drawerFolders = drawerFolders,
                    folderShape = folderShape,
                    showSectionHeaders = showSectionHeaders,
                    onDrawerFolderClick = onDrawerFolderClick,
                    modifier = Modifier.weight(1f)
                )
            }

            // Keep navigation bar buttons/pill legible when drawer opacity is low.
            if (lowOpacityContrast) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(navBarHeightDp + 36.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.34f)
                                )
                            )
                        )
                )
            }
        }
    }
}
