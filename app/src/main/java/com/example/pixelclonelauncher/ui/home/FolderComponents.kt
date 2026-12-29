package com.example.pixelclonelauncher.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.ui.components.NotificationBadgeOverlay
import com.example.pixelclonelauncher.ui.theme.LocalNotificationBadgeConfig
import com.example.pixelclonelauncher.ui.theme.LocalThemedIconConfig
import com.example.pixelclonelauncher.ui.theme.rememberThemedIcon

@Composable
fun MiniAppIcon(
    app: AppInfo,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    modifier: Modifier = Modifier,
    isAppDrawer: Boolean = false
) {
    var iconSet by remember(app.componentKey) { mutableStateOf(getCachedIcon(app)) }
    LaunchedEffect(app.componentKey) {
        if (iconSet == null) {
            iconSet = loadIcon(app)
        }
    }
    val themedConfig = LocalThemedIconConfig.current
    val effectiveThemed = if (isAppDrawer) themedConfig.enabledForDrawer() else themedConfig.enabled
    val themedBitmap = rememberThemedIcon(app = app, enabled = effectiveThemed, sizePx = 96)
    val bitmapToShow = themedBitmap ?: iconSet?.icon
    if (bitmapToShow != null) {
        Image(
            bitmap = bitmapToShow,
            contentDescription = app.label,
            contentScale = ContentScale.Fit,
            modifier = modifier.fillMaxSize()
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.35f))
        )
    }
}

@Composable
fun FolderIcon(
    folderItem: WorkspaceItemEntity,
    childApps: List<AppInfo>,
    folderShape: String,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    overWallpaper: Boolean = true,
    iconSizeScale: Float = 1.0f,
    labelFontScale: Float = 1.0f,
    enableClick: Boolean = true,
    isExternalLongPressed: Boolean = false,
    hapticFeedbackEnabled: Boolean = false,
    badgeCountOverride: Int? = null,
    badgeStyleOverride: NotificationBadgeStyle? = null,
    labelColorOverride: Color? = null,
    useLabelShadow: Boolean = overWallpaper,
    isAppDrawer: Boolean = false
) {
    val shape: Shape = when (folderShape) {
        "Squircle" -> RoundedCornerShape(16.dp)
        "Rounded Square" -> RoundedCornerShape(10.dp)
        "Teardrop" -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 6.dp)
        else -> CircleShape
    }

    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enableClick) 0.94f else 1f,
        animationSpec = spring(stiffness = 1000f, dampingRatio = 0.78f),
        label = "folderPressScale"
    )
    val longPressPulse = remember { Animatable(1f) }
    LaunchedEffect(isExternalLongPressed) {
        if (isExternalLongPressed) {
            longPressPulse.animateTo(
                targetValue = 0.92f,
                animationSpec = spring(stiffness = 650f, dampingRatio = 0.72f)
            )
            longPressPulse.animateTo(
                targetValue = 1f,
                animationSpec = spring(stiffness = 650f, dampingRatio = 0.62f)
            )
        } else if (longPressPulse.value != 1f) {
            longPressPulse.animateTo(1f, animationSpec = spring(stiffness = 650f))
        }
    }

    val folderSize = (56 * iconSizeScale).dp
    val badgeConfig = LocalNotificationBadgeConfig.current
    val themedConfig = LocalThemedIconConfig.current
    val effectiveThemed = if (isAppDrawer) themedConfig.enabledForDrawer() else themedConfig.enabled
    val badgeStyle = badgeStyleOverride ?: badgeConfig.style
    val computedBadgeCount = remember(badgeConfig, childApps, isAppDrawer) {
        if (isAppDrawer && !badgeConfig.showInAppDrawer) {
            0
        } else {
            badgeConfig.countForFolder(childApps.map { it.packageName })
        }
    }
    val folderBadgeCount = badgeCountOverride ?: computedBadgeCount
    val targetFolderBg = if (effectiveThemed && themedConfig.bgArgb != 0) {
        val airyBg = Color(themedConfig.bgArgb)
        val blendFraction = if (themedConfig.isDarkTheme) 0.26f else 0.18f
        lerp(
            airyBg,
            MaterialTheme.colorScheme.surfaceContainerHighest,
            blendFraction
        ).copy(alpha = 0.90f)
    } else if (effectiveThemed) {
        val blendFraction = if (themedConfig.isDarkTheme) 0.25f else 0.20f
        lerp(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.primaryContainer,
            blendFraction
        ).copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f)
    }
    val folderBgColor by animateColorAsState(
        targetValue = targetFolderBg,
        animationSpec = tween(durationMillis = 220),
        label = "folderIconBg"
    )

    Column(
        modifier = modifier
            .then(
                if (enableClick) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            if (hapticFeedbackEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onClick()
                        }
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier
                .size(folderSize)
                .graphicsLayer {
                    val combinedScale = pressScale * longPressPulse.value
                    scaleX = combinedScale
                    scaleY = combinedScale
                    clip = false
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(folderBgColor),
                contentAlignment = Alignment.Center
            ) {
                if (folderItem.isCoverMode && childApps.isNotEmpty()) {
                    val app = childApps.first()
                    MiniAppIcon(
                        app = app,
                        getCachedIcon = getCachedIcon,
                        loadIcon = loadIcon,
                        isAppDrawer = isAppDrawer,
                        modifier = Modifier.padding(6.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f))
                            .padding(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                } else {
                    // 2x2 preview grid with 6.dp outer padding and 4.dp cell spacing
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (childApps.isNotEmpty()) {
                                    MiniAppIcon(childApps[0], getCachedIcon, loadIcon, isAppDrawer = isAppDrawer)
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (childApps.size > 1) {
                                    MiniAppIcon(childApps[1], getCachedIcon, loadIcon, isAppDrawer = isAppDrawer)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (childApps.size > 2) {
                                    MiniAppIcon(childApps[2], getCachedIcon, loadIcon, isAppDrawer = isAppDrawer)
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (childApps.size > 3) {
                                    MiniAppIcon(childApps[3], getCachedIcon, loadIcon, isAppDrawer = isAppDrawer)
                                }
                            }
                        }
                    }
                }
            }

            if (folderBadgeCount > 0 && badgeStyle != NotificationBadgeStyle.OFF) {
                NotificationBadgeOverlay(
                    count = folderBadgeCount,
                    style = badgeStyle,
                    iconSize = folderSize,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(2f)
                )
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            val baseStyle = MaterialTheme.typography.labelMedium
            val scaledStyle = if (labelFontScale != 1.0f) {
                baseStyle.copy(fontSize = baseStyle.fontSize * labelFontScale)
            } else {
                baseStyle
            }
            val labelStyle = if (useLabelShadow) {
                scaledStyle.copy(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                )
            } else {
                scaledStyle
            }
            Text(
                text = folderItem.folderName?.takeIf { it.isNotBlank() } ?: "Folder",
                style = labelStyle,
                color = labelColorOverride ?: if (overWallpaper) Color.White else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
