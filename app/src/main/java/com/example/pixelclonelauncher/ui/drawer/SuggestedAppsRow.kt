package com.example.pixelclonelauncher.ui.drawer

import android.graphics.Rect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.home.DragSource
import com.example.pixelclonelauncher.ui.home.DraggableItemInfo
import com.example.pixelclonelauncher.ui.home.LauncherDragController
import com.example.pixelclonelauncher.ui.home.registerDragItem

/**
 * Top suggested/recent apps row aligned directly with the drawer grid column count,
 * with no "Suggested apps" header label to match stock Android 17 Pixel Launcher.
 * Child icons only handle simple clicks and register bounds in the root drag registry.
 */
@Composable
fun SuggestedAppsRow(
    suggestedApps: List<AppInfo>,
    slotCount: Int,
    hideAppLabels: Boolean,
    lowOpacityContrast: Boolean,
    dragController: LauncherDragController,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onAppClick: (AppInfo, Rect?) -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 56.dp,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    hapticFeedbackEnabled: Boolean = true
) {
    if (suggestedApps.isEmpty()) return

    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val labelColor = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.onSurface
    val longPressCtx = dragController.longPressContext

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top
    ) {
        for (index in 0 until slotCount) {
            val app = suggestedApps.getOrNull(index)
            if (app != null) {
                val isLongPressed = longPressCtx?.source == DragSource.DRAWER &&
                    longPressCtx.item == null &&
                    longPressCtx.app?.componentKey == app.componentKey
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .registerDragItem(
                            dragController = dragController,
                            key = "suggested_${app.componentKey}",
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
            } else {
                Box(modifier = Modifier.weight(1f))
            }
        }
    }
}
