package com.example.pixelclonelauncher.ui.drawer

import android.graphics.Rect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.DrawerFolder
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.search.CalendarSearchResult
import com.example.pixelclonelauncher.data.search.ContactSearchResult
import com.example.pixelclonelauncher.data.search.DeepLinkTarget
import com.example.pixelclonelauncher.data.search.DrawerShortcutResult
import com.example.pixelclonelauncher.data.search.SettingsSearchResult
import com.example.pixelclonelauncher.data.search.UniversalSearchResults
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.home.DragSource
import com.example.pixelclonelauncher.ui.home.DraggableItemInfo
import com.example.pixelclonelauncher.ui.home.FolderIcon
import com.example.pixelclonelauncher.ui.home.LauncherDragController
import com.example.pixelclonelauncher.ui.home.registerDragItem
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import kotlin.math.roundToInt

/**
 * Continuous, uniform app grid matching stock Android 17 Pixel Launcher in both Light and Dark
 * themes, upgraded with Quick Launch (#1 match Material You halo + `↵` badge), universal
 * on-device results (Shortcuts, Settings, Calendar, Contacts), and "Search in apps" chips.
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
    universalResults: UniversalSearchResults = UniversalSearchResults(),
    onShortcutClick: (DrawerShortcutResult, Rect?) -> Unit = { _, _ -> },
    onSettingClick: (SettingsSearchResult) -> Unit = {},
    onCalendarEventClick: (CalendarSearchResult) -> Unit = {},
    onContactClick: (ContactSearchResult) -> Unit = {},
    onContactCallClick: (String) -> Unit = {},
    onContactMessageClick: (String) -> Unit = {},
    onDeepLinkClick: (DeepLinkTarget) -> Unit = {},
    onTopMatchBoundsChanged: (Rect?) -> Unit = {},
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    hapticFeedbackEnabled: Boolean = true,
    drawerFolders: List<DrawerFolder> = emptyList(),
    folderShape: String = "Circle",
    showSectionHeaders: Boolean = false,
    onDrawerFolderClick: (DrawerFolder) -> Unit = {}
) {
    val trimmedQuery = searchQuery.trim()
    val isSearching = trimmedQuery.isNotEmpty()
    val showUniversalSections = trimmedQuery.length >= 2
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

    var expandAllSearchApps by remember(trimmedQuery) { mutableStateOf(false) }
    val maxCollapsedApps = columnCount * 2
    val shouldCollapseSearchApps = showUniversalSections &&
        !expandAllSearchApps &&
        apps.size > maxCollapsedApps &&
        universalResults.hasAnyUniversalResult
    val displayedApps = remember(apps, shouldCollapseSearchApps, maxCollapsedApps) {
        if (shouldCollapseSearchApps) apps.take(maxCollapsedApps) else apps
    }

    val resolvedDrawerFolders = remember(isSearching, drawerFolders, apps) {
        if (isSearching || drawerFolders.isEmpty()) {
            emptyList()
        } else {
            val appsByKey = apps.associateBy { it.componentKey }
            drawerFolders.mapNotNull { folder ->
                val children = folder.appComponentKeys.mapNotNull { appsByKey[it] }
                if (children.isEmpty()) null else folder to children
            }
        }
    }

    val folderedAppKeys = remember(resolvedDrawerFolders) {
        if (resolvedDrawerFolders.isEmpty()) {
            emptySet()
        } else {
            resolvedDrawerFolders
                .flatMap { (_, children) -> children.map { it.componentKey } }
                .toSet()
        }
    }

    val looseBrowseApps = remember(isSearching, apps, folderedAppKeys) {
        if (isSearching || folderedAppKeys.isEmpty()) {
            apps
        } else {
            apps.filter { it.componentKey !in folderedAppKeys }
        }
    }

    val groupedBrowseSections = remember(isSearching, showSectionHeaders, looseBrowseApps) {
        if (isSearching || !showSectionHeaders) {
            emptyList()
        } else {
            val groups = LinkedHashMap<String, MutableList<AppInfo>>()
            for (app in looseBrowseApps) {
                groups.getOrPut(app.sectionLetter) { mutableListOf() }.add(app)
            }
            groups.entries
                .sortedWith { a, b ->
                    when {
                        a.key == "#" && b.key != "#" -> 1
                        b.key == "#" && a.key != "#" -> -1
                        else -> a.key.compareTo(b.key)
                    }
                }
                .map { it.key to it.value }
        }
    }

    val sectionHeaderColor = if (lowOpacityContrast) {
        Color.White.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.primary
    }

    LaunchedEffect(isSearching, apps.firstOrNull()?.componentKey) {
        if (!isSearching || apps.isEmpty()) {
            onTopMatchBoundsChanged(null)
        }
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
    val quickLaunchHaloColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        animationSpec = tween(durationMillis = 180),
        label = "quickLaunchHalo"
    )
    val quickLaunchBorderColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        animationSpec = tween(durationMillis = 180),
        label = "quickLaunchBorder"
    )
    val longPressCtx = dragController.longPressContext
    val view = LocalView.current
    val motion = LocalLauncherMotion.current
    val topMatchLocationBuffer = remember { IntArray(2) }
    val haloShape = remember { RoundedCornerShape(20.dp) }

    DisposableEffect(dragController) {
        onDispose {
            dragController.drawerGridBoundsRoot = null
            onTopMatchBoundsChanged(null)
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

            isSearching && apps.isEmpty() && !universalResults.hasAnyUniversalResult -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = stringResource(R.string.no_apps_found, trimmedQuery),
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
                    item(
                        key = "suggested_apps_row",
                        contentType = "suggested_row",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        AnimatedVisibility(
                            visible = showSuggestedHeader,
                            enter = fadeIn(tween(motion.durationMs(160))) +
                                expandVertically(tween(motion.durationMs(180))),
                            exit = fadeOut(tween(motion.durationMs(120))) +
                                shrinkVertically(tween(motion.durationMs(160)))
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
                            contentType = "divider",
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

                    if (isSearching && displayedApps.isEmpty()) {
                        item(
                            key = "search_no_apps",
                            contentType = "empty_message",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Text(
                                text = stringResource(R.string.no_apps_found, trimmedQuery),
                                style = MaterialTheme.typography.bodyMedium.copy(shadow = contrastShadow),
                                color = emptyTextColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 14.dp)
                            )
                        }
                    }

                    if (!isSearching && resolvedDrawerFolders.isNotEmpty()) {
                        items(
                            items = resolvedDrawerFolders,
                            key = { (folder, _) -> "drawer_folder_${folder.id}" },
                            contentType = { "drawer_folder" }
                        ) { (folder, childApps) ->
                            val folderEntity = remember(folder.id, folder.name) {
                                WorkspaceItemEntity(
                                    id = -1,
                                    type = ItemType.FOLDER,
                                    pageIndex = 0,
                                    cellX = 0,
                                    cellY = 0,
                                    container = ContainerType.WORKSPACE,
                                    folderName = folder.name,
                                    isCoverMode = false
                                )
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                FolderIcon(
                                    folderItem = folderEntity,
                                    childApps = childApps,
                                    folderShape = folderShape,
                                    getCachedIcon = getCachedIcon,
                                    loadIcon = loadIcon,
                                    onClick = {
                                        if (dragController.activeDrag == null) {
                                            onDrawerFolderClick(folder)
                                        }
                                    },
                                    showLabel = !hideAppLabels,
                                    overWallpaper = lowOpacityContrast,
                                    iconSizeScale = iconSize.value / 56f,
                                    hapticFeedbackEnabled = hapticFeedbackEnabled,
                                    labelColorOverride = labelColor,
                                    useLabelShadow = lowOpacityContrast,
                                    isAppDrawer = true
                                )
                            }
                        }
                    }

                    if (!isSearching && showSectionHeaders) {
                        groupedBrowseSections.forEach { (letter, sectionApps) ->
                            item(
                                key = "section_header_$letter",
                                contentType = "section_header",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        shadow = contrastShadow
                                    ),
                                    color = sectionHeaderColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 8.dp, bottom = 2.dp)
                                )
                            }
                            items(
                                items = sectionApps,
                                key = { app -> app.componentKey },
                                contentType = { "app_item" }
                            ) { app ->
                                val itemKey = "drawer_${app.componentKey}"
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
                    } else {
                    itemsIndexed(
                        items = if (isSearching) displayedApps else looseBrowseApps,
                        key = { _, app ->
                            if (isSearching) "search_${app.componentKey}" else app.componentKey
                        },
                        contentType = { _, _ -> "app_item" }
                    ) { index, app ->
                        val isTopQuickLaunch = isSearching && index == 0
                        val itemKey = if (isSearching) "drawer_search_${app.componentKey}" else "drawer_${app.componentKey}"
                        val isLongPressed = longPressCtx?.source == DragSource.DRAWER &&
                            longPressCtx.item == null &&
                            longPressCtx.app?.componentKey == app.componentKey

                        Box(
                            modifier = Modifier
                                .then(
                                    if (isTopQuickLaunch) {
                                        Modifier
                                            .clip(haloShape)
                                            .background(quickLaunchHaloColor)
                                            .border(
                                                width = 0.75.dp,
                                                color = quickLaunchBorderColor,
                                                shape = haloShape
                                            )
                                            .onGloballyPositioned { coords ->
                                                val bounds = coords.boundsInWindow()
                                                view.getLocationOnScreen(topMatchLocationBuffer)
                                                onTopMatchBoundsChanged(
                                                    Rect(
                                                        (bounds.left + topMatchLocationBuffer[0]).roundToInt(),
                                                        (bounds.top + topMatchLocationBuffer[1]).roundToInt(),
                                                        (bounds.right + topMatchLocationBuffer[0]).roundToInt(),
                                                        (bounds.bottom + topMatchLocationBuffer[1]).roundToInt()
                                                    )
                                                )
                                            }
                                            .padding(top = 4.dp, bottom = 2.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                                .registerDragItem(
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

                            if (isTopQuickLaunch) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 2.dp, end = 6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.88f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "↵",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                    }

                    if (shouldCollapseSearchApps) {
                        item(
                            key = "show_more_apps_chip",
                            contentType = "chip",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp, bottom = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Show all ${apps.size} apps",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (useWhiteLabels) {
                                                Color.White.copy(alpha = 0.14f)
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                            }
                                        )
                                        .clickable { expandAllSearchApps = true }
                                        .padding(horizontal = 16.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    if (showUniversalSections && universalResults.shortcuts.isNotEmpty()) {
                        item(
                            key = "universal_shortcuts",
                            contentType = "universal_section",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            ShortcutsResultSection(
                                shortcuts = universalResults.shortcuts,
                                isDarkTheme = isDarkTheme,
                                lowOpacityContrast = lowOpacityContrast,
                                onShortcutClick = onShortcutClick
                            )
                        }
                    }

                    if (showUniversalSections && universalResults.settings.isNotEmpty()) {
                        item(
                            key = "universal_settings",
                            contentType = "universal_section",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            SettingsResultSection(
                                settings = universalResults.settings,
                                isDarkTheme = isDarkTheme,
                                lowOpacityContrast = lowOpacityContrast,
                                onSettingClick = onSettingClick
                            )
                        }
                    }

                    if (showUniversalSections && universalResults.calendarEvents.isNotEmpty()) {
                        item(
                            key = "universal_calendar",
                            contentType = "universal_section",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            CalendarResultSection(
                                events = universalResults.calendarEvents,
                                isDarkTheme = isDarkTheme,
                                lowOpacityContrast = lowOpacityContrast,
                                onEventClick = onCalendarEventClick
                            )
                        }
                    }

                    if (showUniversalSections && universalResults.contacts.isNotEmpty()) {
                        item(
                            key = "universal_contacts",
                            contentType = "universal_section",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            ContactsResultSection(
                                contacts = universalResults.contacts,
                                isDarkTheme = isDarkTheme,
                                lowOpacityContrast = lowOpacityContrast,
                                onContactClick = onContactClick,
                                onCallClick = onContactCallClick,
                                onMessageClick = onContactMessageClick
                            )
                        }
                    }

                    if (isSearching && universalResults.deepLinks.isNotEmpty()) {
                        item(
                            key = "universal_deep_links",
                            contentType = "universal_section",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            SearchInAppsChipsRow(
                                query = trimmedQuery,
                                chips = universalResults.deepLinks,
                                isDarkTheme = isDarkTheme,
                                lowOpacityContrast = lowOpacityContrast,
                                onChipClick = onDeepLinkClick,
                                modifier = Modifier.padding(top = 4.dp)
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

            var totalHeight = 0L
            for (i in visibleItems.indices) {
                totalHeight += visibleItems[i].size.height
            }
            val avgItemHeight = (totalHeight.toFloat() / visibleItems.size).coerceAtLeast(1f)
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
