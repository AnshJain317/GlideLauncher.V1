package com.example.pixelclonelauncher.ui.home

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.glance.GlanceIntentLauncher
import com.example.pixelclonelauncher.data.notifications.NotificationBadgeStore
import com.example.pixelclonelauncher.data.notifications.NotificationPreviewItem
import com.example.pixelclonelauncher.data.notifications.PackageNotificationBadge
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val PopupCardWidth = 224.dp
private val PopupCardCornerRadius = 24.dp
private val PopupIconPillHeight = 52.dp
private val PopupScreenPadding = 16.dp
private val PopupNotchWidth = 12.dp
private val PopupNotchHeight = 7.dp
private val PopupCardGap = 4.dp
private val PopupIconGap = 6.dp
private const val MAX_SHORTCUTS = 4

private data class LoadedShortcut(
    val info: ShortcutInfo,
    val label: String,
    val icon: ImageBitmap?
)

private data class PopupMetadata(
    val shortcuts: List<LoadedShortcut> = emptyList(),
    val widgets: List<AppWidgetProviderInfo> = emptyList()
)

private data class PillIconAction(
    @param:DrawableRes val iconRes: Int,
    val contentDescription: String,
    val onClick: () -> Unit
)

/**
 * Stock Android 17 adaptive long-press popup menu rendered directly inside the root overlay layer
 * (above Workspace, Dock, Folder, and App Drawer):
 * - Branch A (App HAS Shortcuts): 3-tier stacked layout (Top Icon Pill -> Actions Card ->
 *   Shortcuts Card + pointer notch), reversing cleanly when flipped below a top-row icon.
 * - Branch B (App has NO Shortcuts / Folder): Single unified rounded card + pointer notch.
 *
 * Uses theme-aware Material 3 tonal surfaces (zero hardcoded dark colors) and staggered
 * Material 3 Expressive spring reveal/collapse anchored at the pointer notch.
 */
@Composable
fun AppContextPopup(
    contextState: LongPressContext,
    onDismiss: () -> Unit,
    onAppInfoClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onUninstallClick: () -> Unit,
    onCustomizeClick: () -> Unit,
    onCoverModeToggle: () -> Unit,
    onAddToHomeClick: () -> Unit,
    onPinShortcutClick: (shortcutId: String, label: String) -> Unit,
    onWidgetsClick: (providers: List<AppWidgetProviderInfo>) -> Unit,
    notificationBadge: PackageNotificationBadge? = null,
    showNotificationPreview: Boolean = true,
    hapticFeedbackEnabled: Boolean = true,
    onDismissNotification: (String) -> Unit = { NotificationBadgeStore.dismissNotification(it) },
    blurEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val androidContext = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val isFolder = contextState.isFolder
    val isHomeOrDock = contextState.source == DragSource.WORKSPACE || contextState.source == DragSource.DOCK
    val isDrawer = contextState.source == DragSource.DRAWER
    val packageName = contextState.packageName
    // Allow Uninstall from App Drawer, Home Screen, and Dock for removable apps (including
    // updated system apps whose updates can be uninstalled). Hide for non-removable system apps
    // and self-package to avoid broken taps.
    val showUninstall = !isFolder &&
        !packageName.isNullOrBlank() &&
        packageName != androidContext.packageName &&
        (contextState.app?.canUninstall ?: true)
    val showCustomize = isFolder || (isHomeOrDock && contextState.item != null)
    val showRemove = isFolder || (isHomeOrDock && contextState.item != null)
    val showAddToHome = !isFolder && isDrawer

    // Load live app shortcuts & installed widget providers off the main thread.
    var metadata by remember(packageName, isFolder) { mutableStateOf(PopupMetadata()) }
    LaunchedEffect(packageName, isFolder, contextState.app?.userHandle) {
        if (isFolder || packageName.isNullOrBlank()) {
            metadata = PopupMetadata()
            return@LaunchedEffect
        }
        val userHandle = contextState.app?.userHandle ?: Process.myUserHandle()
        val densityDpi = androidContext.resources.displayMetrics.densityDpi
        metadata = withContext(Dispatchers.IO) {
            val shortcuts = loadAppShortcuts(androidContext, packageName, userHandle, densityDpi)
            val widgets = loadAppWidgets(androidContext, packageName, userHandle)
            PopupMetadata(shortcuts = shortcuts, widgets = widgets)
        }
    }

    val shortcuts = metadata.shortcuts
    val widgets = metadata.widgets
    val hasShortcuts = !isFolder && shortcuts.isNotEmpty()
    val hasWidgets = !isFolder && widgets.isNotEmpty()
    val hasTier2Actions = hasWidgets || showAddToHome
    val activePreview = if (showNotificationPreview && !isFolder) {
        notificationBadge?.previews?.firstOrNull()
    } else {
        null
    }
    val hasNotificationPreview = activePreview != null
    val extraNotificationCount = ((notificationBadge?.count ?: 0) - 1).coerceAtLeast(0)

    // Smoothly animated theme-aware surfaces (matches HomeLongPressMenu opacity so bright widgets don't bleed through).
    val surfaceColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (blurEnabled) 0.96f else 0.99f
        ),
        animationSpec = tween(durationMillis = 200),
        label = "popupSurface"
    )
    val borderColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        animationSpec = tween(durationMillis = 200),
        label = "popupBorder"
    )
    val onSurfaceColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 200),
        label = "popupOnSurface"
    )
    val shortcutBadgeColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerLowest,
        animationSpec = tween(durationMillis = 200),
        label = "popupShortcutBadge"
    )
    val pinBgColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 200),
        label = "popupPinBg"
    )
    val pinFgColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surface,
        animationSpec = tween(durationMillis = 200),
        label = "popupPinFg"
    )

    // Staggered Material 3 Expressive spring states (Tier 3 = closest to icon, Tier 1 = furthest).
    val motion = LocalLauncherMotion.current
    var isDismissing by remember(contextState) { mutableStateOf(false) }
    val tier3Progress = remember(contextState) { Animatable(0f) } // Shortcuts OR single card
    val tier2Progress = remember(contextState) { Animatable(0f) } // Labeled actions card
    val tier1Progress = remember(contextState) { Animatable(0f) } // Top icon pill
    val expressiveSpring = remember(motion.speed) { motion.popupEnterSpring() }

    LaunchedEffect(contextState) {
        launch {
            tier3Progress.animateTo(1f, animationSpec = expressiveSpring)
        }
        launch {
            if (!motion.isOff) delay(20L)
            tier2Progress.animateTo(1f, animationSpec = expressiveSpring)
        }
        launch {
            if (!motion.isOff) delay(40L)
            tier1Progress.animateTo(1f, animationSpec = expressiveSpring)
        }
    }

    fun dismissSmoothly(afterDismiss: (() -> Unit)? = null) {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            val exitSpec = motion.popupExitSpec()
            launch { tier1Progress.animateTo(0f, animationSpec = exitSpec) }
            launch { tier2Progress.animateTo(0f, animationSpec = exitSpec) }
            tier3Progress.animateTo(0f, animationSpec = exitSpec)
            if (afterDismiss != null) {
                afterDismiss()
            } else {
                onDismiss()
            }
        }
    }

    var measuredPopupHeightPx by remember(contextState) { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissSmoothly() }
            )
    ) {
        val rootWidthPx = with(density) { maxWidth.toPx() }
        val rootHeightPx = with(density) { maxHeight.toPx() }
        val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val popupWidthPx = with(density) { PopupCardWidth.toPx() }
        val screenPaddingPx = with(density) { PopupScreenPadding.toPx() }
        val notchWidthPx = with(density) { PopupNotchWidth.toPx() }
        val notchHeightPx = with(density) { PopupNotchHeight.toPx() }
        val iconGapPx = with(density) { PopupIconGap.toPx() }
        val cornerPx = with(density) { PopupCardCornerRadius.toPx() }

        val anchor = contextState.anchorBoundsRoot
        val anchorCenterX = anchor.center.x

        val estimatedHeightPx = with(density) {
            val previewH = if (hasNotificationPreview) 76.dp + PopupCardGap else 0.dp
            if (hasShortcuts) {
                val pillH = PopupIconPillHeight + PopupCardGap
                val tier2Rows = (if (hasWidgets) 1 else 0) + (if (showAddToHome) 1 else 0)
                val tier2H = if (tier2Rows > 0) 48.dp * tier2Rows + 12.dp + PopupCardGap else 0.dp
                val tier3H = 48.dp * shortcuts.size + 12.dp
                (pillH + tier2H + previewH + tier3H + PopupNotchHeight).toPx()
            } else {
                val rows = if (isFolder) {
                    3
                } else {
                    1 + (if (hasWidgets) 1 else 0) +
                        (if (showAddToHome) 1 else 0) +
                        (if (showRemove) 1 else 0) +
                        (if (showCustomize) 1 else 0) +
                        (if (showUninstall) 1 else 0)
                }
                (previewH + 48.dp * rows + 12.dp + PopupNotchHeight).toPx()
            }
        }
        val effectiveHeightPx = if (measuredPopupHeightPx > 0) measuredPopupHeightPx.toFloat() else estimatedHeightPx

        val spaceAbove = anchor.top - statusBarTopPx - iconGapPx - 8f
        val spaceBelow = (rootHeightPx - navBarBottomPx) - anchor.bottom - iconGapPx - 8f
        val placeAbove = spaceAbove >= effectiveHeightPx || spaceAbove >= spaceBelow

        val clampedLeftPx = (anchorCenterX - popupWidthPx / 2f).coerceIn(
            screenPaddingPx,
            (rootWidthPx - popupWidthPx - screenPaddingPx).coerceAtLeast(screenPaddingPx)
        )
        val desiredTopPx = if (placeAbove) {
            anchor.top - iconGapPx - effectiveHeightPx
        } else {
            anchor.bottom + iconGapPx
        }
        val minTopPx = statusBarTopPx + with(density) { 8.dp.toPx() }
        val maxTopPx = (rootHeightPx - navBarBottomPx - effectiveHeightPx - with(density) { 8.dp.toPx() })
            .coerceAtLeast(minTopPx)
        val clampedTopPx = desiredTopPx.coerceIn(minTopPx, maxTopPx)

        val notchCenterXInPopupPx = (anchorCenterX - clampedLeftPx).coerceIn(
            cornerPx + notchWidthPx / 2f,
            (popupWidthPx - cornerPx - notchWidthPx / 2f).coerceAtLeast(cornerPx + notchWidthPx / 2f)
        )
        val pivotXFraction = (notchCenterXInPopupPx / popupWidthPx).coerceIn(0f, 1f)
        val pivotYFraction = if (placeAbove) 1f else 0f
        val notchOrigin = TransformOrigin(pivotXFraction, pivotYFraction)

        // When Drawer App triggers Add to Home / Pin Shortcut, close smoothly immediately.
        val tier1Modifier = Modifier.graphicsLayer {
            val p = tier1Progress.value
            val scale = 0.92f + 0.08f * p
            scaleX = scale
            scaleY = scale
            alpha = p.coerceIn(0f, 1f)
            transformOrigin = notchOrigin
        }
        val tier2Modifier = Modifier.graphicsLayer {
            val p = tier2Progress.value
            val scale = 0.92f + 0.08f * p
            scaleX = scale
            scaleY = scale
            alpha = p.coerceIn(0f, 1f)
            transformOrigin = notchOrigin
        }
        val tier3Modifier = Modifier.graphicsLayer {
            val p = tier3Progress.value
            val scale = 0.92f + 0.08f * p
            scaleX = scale
            scaleY = scale
            alpha = p.coerceIn(0f, 1f)
            transformOrigin = notchOrigin
        }

        Column(
            modifier = Modifier
                .width(PopupCardWidth)
                .offset { IntOffset(clampedLeftPx.roundToInt(), clampedTopPx.roundToInt()) }
                .onSizeChanged { measuredPopupHeightPx = it.height }
                // Consume taps inside the popup column so gaps between tiers don't dismiss unintentionally.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!placeAbove) {
                Box(modifier = tier3Modifier) {
                    PointerNotch(
                        pointsUp = true,
                        centerXInPopupPx = notchCenterXInPopupPx,
                        notchWidthPx = notchWidthPx,
                        notchHeightPx = notchHeightPx,
                        fillColor = surfaceColor,
                        borderColor = borderColor
                    )
                }
            }

            if (hasShortcuts) {
                // Branch A — 3-Tier Stacked Layout (reverses when flipped below top-row icon)
                val pillActions = buildList {
                    add(
                        PillIconAction(
                            iconRes = R.drawable.ic_info,
                            contentDescription = "App info",
                            onClick = { dismissSmoothly(onAppInfoClick) }
                        )
                    )
                    if (showCustomize) {
                        add(
                            PillIconAction(
                                iconRes = R.drawable.ic_edit,
                                contentDescription = "Customize",
                                onClick = { dismissSmoothly(onCustomizeClick) }
                            )
                        )
                    }
                    if (showRemove) {
                        add(
                            PillIconAction(
                                iconRes = R.drawable.ic_close,
                                contentDescription = "Remove",
                                onClick = { dismissSmoothly(onRemoveClick) }
                            )
                        )
                    }
                    if (showUninstall) {
                        add(
                            PillIconAction(
                                iconRes = R.drawable.ic_delete,
                                contentDescription = "Uninstall",
                                // Trigger uninstall intent immediately BEFORE dismissal/teardown
                                // so composition disposal can never cancel the system dialog.
                                onClick = {
                                    onUninstallClick()
                                    dismissSmoothly()
                                }
                            )
                        )
                    }
                }

                val tier1Block: @Composable () -> Unit = {
                    IconActionsPill(
                        actions = pillActions,
                        surfaceColor = surfaceColor,
                        borderColor = borderColor,
                        iconTint = onSurfaceColor,
                        modifier = tier1Modifier
                    )
                }
                val tier2Block: (@Composable () -> Unit)? = if (hasTier2Actions) {
                    {
                        LabeledActionsCard(
                            showWidgets = hasWidgets,
                            showAddToHome = showAddToHome,
                            surfaceColor = surfaceColor,
                            borderColor = borderColor,
                            contentColor = onSurfaceColor,
                            onWidgetsClick = { dismissSmoothly { onWidgetsClick(widgets) } },
                            onAddToHomeClick = { dismissSmoothly(onAddToHomeClick) },
                            modifier = tier2Modifier
                        )
                    }
                } else {
                    null
                }
                val tier3Block: @Composable () -> Unit = {
                    ShortcutsCard(
                        shortcuts = shortcuts,
                        surfaceColor = surfaceColor,
                        borderColor = borderColor,
                        contentColor = onSurfaceColor,
                        badgeColor = shortcutBadgeColor,
                        pinBgColor = pinBgColor,
                        pinFgColor = pinFgColor,
                        onShortcutClick = { shortcut ->
                            launchShortcut(androidContext, shortcut)
                            dismissSmoothly()
                        },
                        onPinShortcutClick = { shortcut ->
                            tryPinSystemShortcut(androidContext, shortcut)
                            val label = shortcut.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                                ?: shortcut.longLabel?.toString()?.takeIf { it.isNotBlank() }
                                ?: shortcut.id
                            dismissSmoothly { onPinShortcutClick(shortcut.id, label) }
                        },
                        modifier = tier3Modifier
                    )
                }

                val notificationBlock: (@Composable () -> Unit)? = if (activePreview != null) {
                    {
                        NotificationPreviewCard(
                            preview = activePreview,
                            extraCount = extraNotificationCount,
                            surfaceColor = surfaceColor,
                            borderColor = borderColor,
                            contentColor = onSurfaceColor,
                            onOpen = {
                                dismissSmoothly {
                                    GlanceIntentLauncher.sendPendingIntentSafely(
                                        context = androidContext,
                                        pendingIntent = activePreview.contentIntent,
                                        fallback = {
                                            GlanceIntentLauncher.launchPackageOrIntent(
                                                context = androidContext,
                                                intent = null,
                                                packageName = packageName
                                            )
                                        }
                                    )
                                }
                            },
                            onDismiss = {
                                if (hapticFeedbackEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDismissNotification(activePreview.key)
                            },
                            modifier = tier2Modifier
                        )
                    }
                } else {
                    null
                }

                if (placeAbove) {
                    tier1Block()
                    if (notificationBlock != null) {
                        Spacer(modifier = Modifier.height(PopupCardGap))
                        notificationBlock()
                    }
                    if (tier2Block != null) {
                        Spacer(modifier = Modifier.height(PopupCardGap))
                        tier2Block()
                    }
                    Spacer(modifier = Modifier.height(PopupCardGap))
                    tier3Block()
                } else {
                    tier3Block()
                    if (tier2Block != null) {
                        Spacer(modifier = Modifier.height(PopupCardGap))
                        tier2Block()
                    }
                    if (notificationBlock != null) {
                        Spacer(modifier = Modifier.height(PopupCardGap))
                        notificationBlock()
                    }
                    Spacer(modifier = Modifier.height(PopupCardGap))
                    tier1Block()
                }
            } else {
                // Branch B — Single Unified Vertical Card (No Shortcuts or Folder)
                val notificationBlock: (@Composable () -> Unit)? = if (activePreview != null) {
                    {
                        NotificationPreviewCard(
                            preview = activePreview,
                            extraCount = extraNotificationCount,
                            surfaceColor = surfaceColor,
                            borderColor = borderColor,
                            contentColor = onSurfaceColor,
                            onOpen = {
                                dismissSmoothly {
                                    GlanceIntentLauncher.sendPendingIntentSafely(
                                        context = androidContext,
                                        pendingIntent = activePreview.contentIntent,
                                        fallback = {
                                            GlanceIntentLauncher.launchPackageOrIntent(
                                                context = androidContext,
                                                intent = null,
                                                packageName = packageName
                                            )
                                        }
                                    )
                                }
                            },
                            onDismiss = {
                                if (hapticFeedbackEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDismissNotification(activePreview.key)
                            },
                            modifier = tier2Modifier
                        )
                    }
                } else {
                    null
                }
                val unifiedBlock: @Composable () -> Unit = {
                    UnifiedActionsCard(
                        isFolder = isFolder,
                        isCoverMode = contextState.item?.isCoverMode == true,
                        showWidgets = hasWidgets,
                        showAddToHome = showAddToHome,
                        showRemove = showRemove,
                        showUninstall = showUninstall,
                        showCustomize = showCustomize,
                        surfaceColor = surfaceColor,
                        borderColor = borderColor,
                        contentColor = onSurfaceColor,
                        onAppInfoClick = { dismissSmoothly(onAppInfoClick) },
                        onWidgetsClick = { dismissSmoothly { onWidgetsClick(widgets) } },
                        onAddToHomeClick = { dismissSmoothly(onAddToHomeClick) },
                        onRemoveClick = { dismissSmoothly(onRemoveClick) },
                        onUninstallClick = {
                            onUninstallClick()
                            dismissSmoothly()
                        },
                        onCustomizeClick = { dismissSmoothly(onCustomizeClick) },
                        onCoverModeToggle = { dismissSmoothly(onCoverModeToggle) },
                        modifier = tier3Modifier
                    )
                }

                if (placeAbove) {
                    if (notificationBlock != null) {
                        notificationBlock()
                        Spacer(modifier = Modifier.height(PopupCardGap))
                    }
                    unifiedBlock()
                } else {
                    unifiedBlock()
                    if (notificationBlock != null) {
                        Spacer(modifier = Modifier.height(PopupCardGap))
                        notificationBlock()
                    }
                }
            }

            if (placeAbove) {
                Box(modifier = tier3Modifier) {
                    PointerNotch(
                        pointsUp = false,
                        centerXInPopupPx = notchCenterXInPopupPx,
                        notchWidthPx = notchWidthPx,
                        notchHeightPx = notchHeightPx,
                        fillColor = surfaceColor,
                        borderColor = borderColor
                    )
                }
            }
        }
    }
}

@Composable
private fun IconActionsPill(
    actions: List<PillIconAction>,
    surfaceColor: Color,
    borderColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .then(
                if (actions.size >= 3) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.widthIn(min = if (actions.size == 1) 72.dp else 132.dp)
                }
            )
            .height(PopupIconPillHeight)
            .clip(pillShape)
            .background(surfaceColor)
            .border(width = 0.75.dp, color = borderColor, shape = pillShape)
            .padding(horizontal = 8.dp),
        horizontalArrangement = if (actions.size == 1) Arrangement.Center else Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        actions.forEach { action ->
            IconButton(
                onClick = action.onClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    painter = painterResource(action.iconRes),
                    contentDescription = action.contentDescription,
                    tint = iconTint.copy(alpha = 0.92f),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun LabeledActionsCard(
    showWidgets: Boolean,
    showAddToHome: Boolean,
    surfaceColor: Color,
    borderColor: Color,
    contentColor: Color,
    onWidgetsClick: () -> Unit,
    onAddToHomeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(PopupCardCornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceColor)
            .border(width = 0.75.dp, color = borderColor, shape = cardShape)
            .padding(vertical = 6.dp)
    ) {
        if (showWidgets) {
            ContextActionRow(
                iconRes = R.drawable.ic_widgets,
                label = "Widgets",
                contentColor = contentColor,
                onClick = onWidgetsClick
            )
        }
        if (showWidgets && showAddToHome) {
            HorizontalDivider(
                color = borderColor,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        if (showAddToHome) {
            ContextActionRow(
                iconRes = R.drawable.ic_add,
                label = "Add to home screen",
                contentColor = contentColor,
                onClick = onAddToHomeClick
            )
        }
    }
}

@Composable
private fun UnifiedActionsCard(
    isFolder: Boolean,
    isCoverMode: Boolean,
    showWidgets: Boolean,
    showAddToHome: Boolean,
    showRemove: Boolean,
    showUninstall: Boolean,
    showCustomize: Boolean,
    surfaceColor: Color,
    borderColor: Color,
    contentColor: Color,
    onAppInfoClick: () -> Unit,
    onWidgetsClick: () -> Unit,
    onAddToHomeClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onUninstallClick: () -> Unit,
    onCustomizeClick: () -> Unit,
    onCoverModeToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(PopupCardCornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceColor)
            .border(width = 0.75.dp, color = borderColor, shape = cardShape)
            .padding(vertical = 6.dp)
    ) {
        if (isFolder) {
            ContextActionRow(
                iconRes = R.drawable.ic_cover_mode,
                label = if (isCoverMode) "Cover Mode: ON" else "Cover Mode: OFF",
                contentColor = contentColor,
                onClick = onCoverModeToggle
            )
            ContextActionRow(
                iconRes = R.drawable.ic_edit,
                label = "Customize",
                contentColor = contentColor,
                onClick = onCustomizeClick
            )
            ContextActionRow(
                iconRes = R.drawable.ic_close,
                label = "Remove",
                contentColor = contentColor,
                onClick = onRemoveClick
            )
        } else {
            ContextActionRow(
                iconRes = R.drawable.ic_info,
                label = "App info",
                contentColor = contentColor,
                onClick = onAppInfoClick
            )
            if (showWidgets) {
                ContextActionRow(
                    iconRes = R.drawable.ic_widgets,
                    label = "Widgets",
                    contentColor = contentColor,
                    onClick = onWidgetsClick
                )
            }
            if (showAddToHome) {
                ContextActionRow(
                    iconRes = R.drawable.ic_add,
                    label = "Add to home screen",
                    contentColor = contentColor,
                    onClick = onAddToHomeClick
                )
            }
            if (showRemove) {
                ContextActionRow(
                    iconRes = R.drawable.ic_close,
                    label = "Remove",
                    contentColor = contentColor,
                    onClick = onRemoveClick
                )
            }
            if (showCustomize) {
                ContextActionRow(
                    iconRes = R.drawable.ic_edit,
                    label = "Customize",
                    contentColor = contentColor,
                    onClick = onCustomizeClick
                )
            }
            if (showUninstall) {
                ContextActionRow(
                    iconRes = R.drawable.ic_delete,
                    label = "Uninstall",
                    contentColor = contentColor,
                    onClick = onUninstallClick
                )
            }
        }
    }
}

@Composable
private fun ShortcutsCard(
    shortcuts: List<LoadedShortcut>,
    surfaceColor: Color,
    borderColor: Color,
    contentColor: Color,
    badgeColor: Color,
    pinBgColor: Color,
    pinFgColor: Color,
    onShortcutClick: (ShortcutInfo) -> Unit,
    onPinShortcutClick: (ShortcutInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(PopupCardCornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceColor)
            .border(width = 0.75.dp, color = borderColor, shape = cardShape)
            .padding(vertical = 6.dp)
    ) {
        shortcuts.forEachIndexed { index, shortcut ->
            if (index > 0) {
                HorizontalDivider(
                    color = borderColor.copy(alpha = 0.65f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable { onShortcutClick(shortcut.info) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    if (shortcut.icon != null) {
                        Image(
                            bitmap = shortcut.icon,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_apps_fallback),
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = shortcut.label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(pinBgColor)
                        .clickable { onPinShortcutClick(shortcut.info) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = "Pin shortcut",
                        tint = pinFgColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationPreviewCard(
    preview: NotificationPreviewItem,
    extraCount: Int,
    surfaceColor: Color,
    borderColor: Color,
    contentColor: Color,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(PopupCardCornerRadius)
    val relTime = remember(preview.postTime) { formatRelativeNotificationTime(preview.postTime) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceColor)
            .border(width = 0.75.dp, color = borderColor, shape = cardShape)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = preview.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = relTime,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = contentColor.copy(alpha = 0.62f),
                maxLines = 1
            )
            if (preview.isClearable) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Dismiss notification",
                        tint = contentColor.copy(alpha = 0.70f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (preview.text.isNotBlank()) {
            Text(
                text = preview.text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp
                ),
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 6.dp)
            )
        }

        if (extraCount > 0) {
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "+$extraCount more",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatRelativeNotificationTime(postTimeMs: Long): String {
    if (postTimeMs <= 0L) return "now"
    val diffMs = (System.currentTimeMillis() - postTimeMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "now"
        minutes < 60L -> "${minutes}m"
        hours < 24L -> "${hours}h"
        else -> "${days}d"
    }
}

@Composable
private fun ContextActionRow(
    @DrawableRes iconRes: Int,
    label: String,
    contentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.90f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PointerNotch(
    pointsUp: Boolean,
    centerXInPopupPx: Float,
    notchWidthPx: Float,
    notchHeightPx: Float,
    fillColor: Color,
    borderColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(PopupNotchHeight)
    ) {
        val halfW = notchWidthPx / 2f
        val leftX = centerXInPopupPx - halfW
        val rightX = centerXInPopupPx + halfW
        val path = Path().apply {
            if (pointsUp) {
                moveTo(leftX, notchHeightPx)
                lineTo(centerXInPopupPx, 0f)
                lineTo(rightX, notchHeightPx)
            } else {
                moveTo(leftX, 0f)
                lineTo(centerXInPopupPx, notchHeightPx)
                lineTo(rightX, 0f)
            }
            close()
        }
        drawPath(path = path, color = fillColor)

        val borderPath = Path().apply {
            if (pointsUp) {
                moveTo(leftX, notchHeightPx)
                lineTo(centerXInPopupPx, 0f)
                lineTo(rightX, notchHeightPx)
            } else {
                moveTo(leftX, 0f)
                lineTo(centerXInPopupPx, notchHeightPx)
                lineTo(rightX, 0f)
            }
        }
        drawPath(
            path = borderPath,
            color = borderColor,
            style = Stroke(width = 0.75.dp.toPx())
        )
    }
}

private fun loadAppShortcuts(
    context: Context,
    packageName: String,
    userHandle: android.os.UserHandle,
    densityDpi: Int
): List<LoadedShortcut> {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        ?: return emptyList()
    val hasPermission = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
    if (!hasPermission) return emptyList()

    val query = LauncherApps.ShortcutQuery().apply {
        setPackage(packageName)
        setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        )
    }
    val rawShortcuts = try {
        launcherApps.getShortcuts(query, userHandle).orEmpty()
    } catch (_: SecurityException) {
        return emptyList()
    } catch (_: IllegalStateException) {
        return emptyList()
    }

    return rawShortcuts
        .filter { it.isEnabled }
        .take(MAX_SHORTCUTS)
        .map { info ->
            val label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                ?: info.longLabel?.toString()?.takeIf { it.isNotBlank() }
                ?: info.id
            val bitmap = runCatching {
                launcherApps.getShortcutIconDrawable(info, densityDpi)
                    ?.toBitmap(width = 96, height = 96)
                    ?.asImageBitmap()
            }.getOrNull()
            LoadedShortcut(info = info, label = label, icon = bitmap)
        }
}

private fun loadAppWidgets(
    context: Context,
    packageName: String,
    userHandle: android.os.UserHandle
): List<AppWidgetProviderInfo> {
    val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull()
        ?: return emptyList()
    return runCatching {
        manager.getInstalledProvidersForPackage(packageName, userHandle)
    }.getOrDefault(emptyList())
}

private fun launchShortcut(context: Context, shortcut: ShortcutInfo) {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        ?: return
    try {
        launcherApps.startShortcut(shortcut, null, null)
    } catch (_: Throwable) {
        Toast.makeText(context, "Unable to open shortcut", Toast.LENGTH_SHORT).show()
    }
}

private fun tryPinSystemShortcut(context: Context, shortcut: ShortcutInfo) {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        ?: return
    if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) return
    runCatching {
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(shortcut.`package`)
            setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        }
        val existingPinnedIds = launcherApps.getShortcuts(query, shortcut.userHandle)
            ?.map { it.id }
            ?.toMutableList()
            ?: mutableListOf()
        if (!existingPinnedIds.contains(shortcut.id)) {
            existingPinnedIds.add(shortcut.id)
        }
        launcherApps.pinShortcuts(shortcut.`package`, existingPinnedIds, shortcut.userHandle)
    }
}
