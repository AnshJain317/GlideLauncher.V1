package com.example.pixelclonelauncher.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion

/**
 * Android 17 Pixel-style unified wallpaper-tinted popup card shown when long-pressing empty
 * Home screen space.
 */
@Composable
fun HomeLongPressMenu(
    visible: Boolean,
    blurEnabled: Boolean,
    onDismiss: () -> Unit,
    onWallpaperClick: () -> Unit,
    onWidgetsClick: () -> Unit,
    onHomeSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalLauncherMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = motion.shortFadeSpec(160)),
        exit = fadeOut(animationSpec = motion.shortFadeSpec(120)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    initialScale = 0.92f,
                    transformOrigin = TransformOrigin.Center,
                    animationSpec = motion.popupEnterSpring()
                ) + fadeIn(animationSpec = motion.shortFadeSpec(140)),
                exit = scaleOut(
                    targetScale = 0.92f,
                    animationSpec = motion.popupExitSpec()
                ) + fadeOut(animationSpec = motion.popupExitSpec())
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = if (blurEnabled) 0.96f else 0.99f
                    ),
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .widthIn(min = 240.dp, max = 300.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        PopupMenuRow(
                            iconRes = R.drawable.ic_wallpaper,
                            labelRes = R.string.menu_wallpaper_style,
                            onClick = {
                                onDismiss()
                                onWallpaperClick()
                            }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        PopupMenuRow(
                            iconRes = R.drawable.ic_widgets,
                            labelRes = R.string.menu_widgets,
                            onClick = {
                                onDismiss()
                                onWidgetsClick()
                            }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        PopupMenuRow(
                            iconRes = R.drawable.ic_settings,
                            labelRes = R.string.menu_home_settings,
                            onClick = {
                                onDismiss()
                                onHomeSettingsClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupMenuRow(
    @DrawableRes iconRes: Int,
    @StringRes labelRes: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
