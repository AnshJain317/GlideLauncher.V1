package com.example.pixelclonelauncher.ui.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.example.pixelclonelauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private data class WidgetEntry(
    val info: AppWidgetProviderInfo,
    val label: String,
    val description: String?,
    val spanX: Int,
    val spanY: Int,
    val sizeText: String,
    val previewBitmap: ImageBitmap?,
    val previewLayoutResId: Int,
    val fallbackIcon: ImageBitmap?
)

private data class WidgetAppGroup(
    val packageName: String,
    val appLabel: String,
    val appIcon: ImageBitmap?,
    val widgets: List<WidgetEntry>
)

/**
 * Stock Android 17 Pixel-style searchable grouped Widget Picker bottom sheet.
 * Adapts cleanly to System Light and Dark Material 3 dynamic themes.
 *
 * When [initialPackageFilter] is provided (e.g. from AppContextPopup -> Widgets),
 * that app's section starts pre-filtered and expanded, with a one-tap chip to show all apps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerSheet(
    onWidgetSelected: (AppWidgetProviderInfo) -> Unit,
    onDismissRequest: () -> Unit,
    gridColumns: Int = 4,
    gridRows: Int = 5,
    initialPackageFilter: String? = null,
    initialAppLabel: String? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isLoading by remember { mutableStateOf(true) }
    var allGroups by remember { mutableStateOf<List<WidgetAppGroup>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var activePackageFilter by remember(initialPackageFilter) {
        mutableStateOf(initialPackageFilter)
    }
    val expandedPackages = remember(initialPackageFilter) {
        mutableStateMapOf<String, Boolean>().apply {
            if (!initialPackageFilter.isNullOrBlank()) {
                this[initialPackageFilter] = true
            }
        }
    }

    LaunchedEffect(gridColumns, gridRows) {
        isLoading = true
        val groups = withContext(Dispatchers.Default) {
            loadAllWidgetGroups(context, gridColumns, gridRows)
        }
        allGroups = groups
        isLoading = false
        if (!initialPackageFilter.isNullOrBlank()) {
            expandedPackages[initialPackageFilter] = true
        }
    }

    val filteredGroups = remember(allGroups, searchQuery, activePackageFilter) {
        val pkgFilter = activePackageFilter
        val base = if (!pkgFilter.isNullOrBlank()) {
            allGroups.filter { it.packageName == pkgFilter }
        } else {
            allGroups
        }
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            base
        } else {
            base.mapNotNull { group ->
                val appMatches = group.appLabel.lowercase().contains(query) ||
                    group.packageName.lowercase().contains(query)
                if (appMatches) {
                    group
                } else {
                    val matchingWidgets = group.widgets.filter { entry ->
                        entry.label.lowercase().contains(query) ||
                            (entry.description?.lowercase()?.contains(query) == true)
                    }
                    if (matchingWidgets.isEmpty()) null else group.copy(widgets = matchingWidgets)
                }
            }
        }
    }

    val containerColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = tween(200),
        label = "widgetPickerContainer"
    )
    val searchBgColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(200),
        label = "widgetPickerSearchBg"
    )
    val cardColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(200),
        label = "widgetPickerCardBg"
    )
    val cardBorderColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        animationSpec = tween(200),
        label = "widgetPickerCardBorder"
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = containerColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
        ) {
            // Sheet Title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Widgets",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isLoading) {
                        val widgetCount = filteredGroups.sumOf { it.widgets.size }
                        Text(
                            text = if (!activePackageFilter.isNullOrBlank()) {
                                "${initialAppLabel ?: filteredGroups.firstOrNull()?.appLabel.orEmpty()} • $widgetCount widget${if (widgetCount == 1) "" else "s"}"
                            } else {
                                "${filteredGroups.size} apps • $widgetCount widgets"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!activePackageFilter.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { activePackageFilter = null }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "All apps",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Show all apps",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Sticky rounded search pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(50))
                    .background(searchBgColor)
                    .border(0.75.dp, cardBorderColor, RoundedCornerShape(50))
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search widgets",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Body
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                filteredGroups.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "No widgets match \"${searchQuery.trim()}\""
                            } else {
                                "No widgets available"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    val isSearching = searchQuery.isNotBlank()
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(
                            items = filteredGroups,
                            key = { it.packageName }
                        ) { group ->
                            val isExpanded = isSearching ||
                                activePackageFilter == group.packageName ||
                                expandedPackages[group.packageName] == true

                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = cardColor.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.75.dp, cardBorderColor, RoundedCornerShape(24.dp))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Expandable App Header Row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedPackages[group.packageName] = !isExpanded
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (group.appIcon != null) {
                                                Image(
                                                    bitmap = group.appIcon,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            } else {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_widgets),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.appLabel,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (group.widgets.size == 1) {
                                                    "1 widget"
                                                } else {
                                                    "${group.widgets.size} widgets"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Icon(
                                            painter = painterResource(
                                                if (isExpanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down
                                            ),
                                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    // Expanded Widgets List
                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically(
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        ) + fadeIn(tween(150)),
                                        exit = shrinkVertically(
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        ) + fadeOut(tween(100))
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                                        ) {
                                            HorizontalDivider(
                                                color = cardBorderColor,
                                                modifier = Modifier.padding(bottom = 2.dp)
                                            )
                                            group.widgets.forEach { entry ->
                                                WidgetPreviewCard(
                                                    entry = entry,
                                                    onClick = { onWidgetSelected(entry.info) }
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
}

@Composable
private fun WidgetPreviewCard(
    entry: WidgetEntry,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f),
                shape = RoundedCornerShape(20.dp)
            )
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!entry.description.isNullOrBlank()) {
                        Text(
                            text = entry.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = entry.sizeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp, max = 144.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    entry.previewBitmap != null -> {
                        Image(
                            bitmap = entry.previewBitmap,
                            contentDescription = entry.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 124.dp)
                        )
                    }

                    entry.previewLayoutResId != 0 -> {
                        SafeRemoteViewsPreview(
                            packageName = entry.info.provider.packageName,
                            layoutResId = entry.previewLayoutResId,
                            fallbackIcon = entry.fallbackIcon,
                            contentDescription = entry.label
                        )
                    }

                    entry.fallbackIcon != null -> {
                        Image(
                            bitmap = entry.fallbackIcon,
                            contentDescription = entry.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(56.dp)
                        )
                    }

                    else -> {
                        Icon(
                            painter = painterResource(R.drawable.ic_widgets),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Safely inflates an API 31+ `previewLayout` inside a read-only touch-intercepting container,
 * falling back cleanly to the widget/app icon if a third-party layout fails to inflate.
 */
@Composable
private fun SafeRemoteViewsPreview(
    packageName: String,
    layoutResId: Int,
    fallbackIcon: ImageBitmap?,
    contentDescription: String
) {
    var inflationFailed by remember(packageName, layoutResId) { mutableStateOf(false) }

    if (inflationFailed) {
        if (fallbackIcon != null) {
            Image(
                bitmap = fallbackIcon,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(56.dp)
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_widgets),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
        }
        return
    }

    AndroidView(
        factory = { ctx ->
            ReadOnlyPreviewContainer(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        },
        update = { container ->
            if (container.tag != "$packageName:$layoutResId") {
                container.removeAllViews()
                container.tag = "$packageName:$layoutResId"
                val inflatedView: View? = try {
                    RemoteViews(packageName, layoutResId).apply(container.context, container)
                } catch (_: Throwable) {
                    null
                }
                if (inflatedView != null) {
                    val lp = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    runCatching {
                        container.addView(inflatedView, lp)
                    }.onFailure {
                        inflationFailed = true
                    }
                } else {
                    inflationFailed = true
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 124.dp)
    )
}

private class ReadOnlyPreviewContainer(context: Context) : FrameLayout(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
}

private fun loadAllWidgetGroups(
    context: Context,
    maxCols: Int,
    maxRows: Int
): List<WidgetAppGroup> {
    val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull()
        ?: return emptyList()
    val pm = context.packageManager
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val densityDpi = context.resources.displayMetrics.densityDpi

    val providers = runCatching { manager.installedProviders.orEmpty() }.getOrDefault(emptyList())
    if (providers.isEmpty()) return emptyList()

    val grouped = providers.groupBy { it.provider.packageName }
    val appGroups = ArrayList<WidgetAppGroup>(grouped.size)

    for ((pkg, pkgProviders) in grouped) {
        val appInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
        }.getOrNull()
        val appLabel = runCatching {
            if (appInfo != null) pm.getApplicationLabel(appInfo).toString() else pkg
        }.getOrDefault(pkg)

        val appIcon = runCatching {
            val drawable = if (appInfo != null) pm.getApplicationIcon(appInfo) else pm.getApplicationIcon(pkg)
            drawable.toBitmap(width = 96, height = 96).asImageBitmap()
        }.getOrNull()

        val entries = pkgProviders.map { info ->
            val label = runCatching { info.loadLabel(pm) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: info.provider.shortClassName.substringAfterLast('.')
            val description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { info.loadDescription(context)?.toString()?.takeIf { it.isNotBlank() } }.getOrNull()
            } else {
                null
            }

            val cols = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellWidth > 0) {
                info.targetCellWidth.coerceIn(1, maxCols.coerceAtLeast(1))
            } else {
                ceil(((info.minWidth / density) + 30f) / 70f).toInt().coerceIn(1, maxCols.coerceAtLeast(1))
            }
            val rows = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellHeight > 0) {
                info.targetCellHeight.coerceIn(1, maxRows.coerceAtLeast(1))
            } else {
                ceil(((info.minHeight / density) + 30f) / 70f).toInt().coerceIn(1, maxRows.coerceAtLeast(1))
            }

            val previewBitmap = if (info.previewImage != 0) {
                runCatching {
                    val d = info.loadPreviewImage(context, densityDpi)
                    d?.toBitmap(
                        width = d.intrinsicWidth.coerceIn(96, 540),
                        height = d.intrinsicHeight.coerceIn(72, 280)
                    )?.asImageBitmap()
                }.getOrNull()
            } else {
                null
            }

            val previewLayoutResId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                info.previewImage == 0 &&
                info.previewLayout != 0
            ) {
                info.previewLayout
            } else {
                0
            }

            val fallbackIcon = runCatching {
                val d = info.loadIcon(context, densityDpi)
                d?.toBitmap(width = 112, height = 112)?.asImageBitmap()
            }.getOrNull() ?: appIcon

            WidgetEntry(
                info = info,
                label = label,
                description = description,
                spanX = cols,
                spanY = rows,
                sizeText = "$cols × $rows",
                previewBitmap = previewBitmap,
                previewLayoutResId = previewLayoutResId,
                fallbackIcon = fallbackIcon
            )
        }.sortedBy { it.label.lowercase() }

        appGroups.add(
            WidgetAppGroup(
                packageName = pkg,
                appLabel = appLabel,
                appIcon = appIcon,
                widgets = entries
            )
        )
    }

    return appGroups.sortedBy { it.appLabel.lowercase() }
}
