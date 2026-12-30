package com.example.pixelclonelauncher.ui.components

import android.graphics.Rect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import com.example.pixelclonelauncher.ui.theme.LocalNotificationBadgeConfig
import com.example.pixelclonelauncher.ui.theme.LocalThemedIconConfig
import com.example.pixelclonelauncher.ui.theme.rememberThemedIcon
import kotlin.math.roundToInt

/**
 * Reusable launcher app tile that reads icons synchronously from the memory [LruCache] and loads
 * cache misses asynchronously off the main thread.
 * Supports optional pinned shortcut icon override, theme-aware label color, expressive press /
 * long-press spring feedback, and newly-placed pop-in animation.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    app: AppInfo,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onClick: (AppInfo, Rect?) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((AppInfo, Rect?) -> Unit)? = null,
    enableClick: Boolean = true,
    labelOverride: String? = null,
    shortcutIconOverride: ImageBitmap? = null,
    labelFontScale: Float = 1.0f,
    iconSize: Dp = 56.dp,
    showLabel: Boolean = true,
    overWallpaper: Boolean = false,
    labelColorOverride: Color? = null,
    useLabelShadow: Boolean = overWallpaper,
    isExternalLongPressed: Boolean = false,
    popInTrigger: Boolean = false,
    hapticFeedbackEnabled: Boolean = false,
    isAppDrawer: Boolean = false,
    badgeCountOverride: Int? = null,
    badgeStyleOverride: NotificationBadgeStyle? = null
) {
    var iconSet by remember(app.componentKey) { mutableStateOf(getCachedIcon(app)) }
    LaunchedEffect(app.componentKey) {
        if (iconSet == null) {
            iconSet = loadIcon(app)
        }
    }

    val badgeConfig = LocalNotificationBadgeConfig.current
    val themedConfig = LocalThemedIconConfig.current
    val useThemedIcon = shortcutIconOverride == null &&
        if (isAppDrawer) themedConfig.enabledForDrawer() else themedConfig.enabled
    val themedBitmap = rememberThemedIcon(app = app, enabled = useThemedIcon)
    val badgeStyle = badgeStyleOverride ?: badgeConfig.style
    val badgeCount = badgeCountOverride ?: badgeConfig.countForPackage(app.packageName, isAppDrawer = isAppDrawer)

    val motion = LocalLauncherMotion.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enableClick) 0.92f else 1f,
        animationSpec = motion.pressSpring(),
        label = "appIconPressScale"
    )

    // Subtle tactile dip (1.0f -> 0.92f -> 1.0f) when triggered by root long-press handler.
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
            longPressPulse.animateTo(
                targetValue = 1f,
                animationSpec = spring(stiffness = 650f, dampingRatio = 0.72f)
            )
        }
    }

    // Subtle pop-in (0.6f -> 1.0f) when freshly added from App Drawer / Shortcut Pinning.
    val popInScale = remember(popInTrigger) { Animatable(if (popInTrigger) 0.6f else 1f) }
    val popInAlpha = remember(popInTrigger) { Animatable(if (popInTrigger) 0f else 1f) }
    LaunchedEffect(popInTrigger) {
        if (popInTrigger) {
            popInAlpha.animateTo(1f, animationSpec = tween(durationMillis = motion.durationMs(180)))
        }
    }
    LaunchedEffect(popInTrigger) {
        if (popInTrigger) {
            popInScale.animateTo(
                targetValue = 1f,
                animationSpec = motion.popInSpring()
            )
        }
    }

    val view = LocalView.current
    var windowBounds by remember { mutableStateOf<Rect?>(null) }

    val clickModifier = when {
        !enableClick -> Modifier
        onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick(app, windowBounds)
            },
            onLongClick = { onLongClick(app, windowBounds) }
        )
        else -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick(app, windowBounds)
            }
        )
    }

    val displayLabel = labelOverride?.takeIf { it.isNotBlank() } ?: app.label
    val targetLabelColor = labelColorOverride
        ?: if (overWallpaper) Color.White else MaterialTheme.colorScheme.onSurface
    val animatedLabelColor by animateColorAsState(
        targetValue = targetLabelColor,
        animationSpec = tween(durationMillis = 200),
        label = "appIconLabelColor"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = popInScale.value
                scaleY = popInScale.value
                alpha = popInAlpha.value
                clip = false
            }
            .then(clickModifier)
            .padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val combinedScale = pressScale * longPressPulse.value
                    scaleX = combinedScale
                    scaleY = combinedScale
                    clip = false
                }
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInWindow()
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    windowBounds = Rect(
                        (bounds.left + location[0]).roundToInt(),
                        (bounds.top + location[1]).roundToInt(),
                        (bounds.right + location[0]).roundToInt(),
                        (bounds.bottom + location[1]).roundToInt()
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val bitmapToShow = shortcutIconOverride ?: themedBitmap ?: iconSet?.icon
            if (bitmapToShow != null) {
                Image(
                    bitmap = bitmapToShow,
                    contentDescription = displayLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(iconSize)
                        .then(
                            if (shortcutIconOverride != null) Modifier.clip(CircleShape) else Modifier
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(iconSize * 0.88f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                )
            }

            if (badgeCount > 0 && badgeStyle != NotificationBadgeStyle.OFF) {
                NotificationBadgeOverlay(
                    count = badgeCount,
                    style = badgeStyle,
                    iconSize = iconSize,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(2f)
                )
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(5.dp))
            val baseStyle = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                lineHeight = 14.sp
            )
            val scaledStyle = if (labelFontScale != 1.0f) {
                baseStyle.copy(
                    fontSize = baseStyle.fontSize * labelFontScale,
                    lineHeight = baseStyle.lineHeight * labelFontScale
                )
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
                text = displayLabel,
                style = labelStyle,
                color = animatedLabelColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
