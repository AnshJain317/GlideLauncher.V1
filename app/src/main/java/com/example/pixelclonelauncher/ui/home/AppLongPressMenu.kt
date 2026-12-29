package com.example.pixelclonelauncher.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/**
 * Renders the app/folder long-press menu inside a non-focusable top-level Compose [Popup] window
 * so it ALWAYS renders above every Workspace row and Dock icon, while allowing an active
 * long-press gesture stream to continue dragging seamlessly past touch slop without cancellation.
 */
@Composable
fun AppLongPressMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    onCustomizeClick: () -> Unit,
    onAppInfoClick: () -> Unit,
    onRemoveClick: () -> Unit,
    isFolder: Boolean = false,
    isCoverMode: Boolean = false,
    onCoverModeToggle: (() -> Unit)? = null
) {
    if (!visible) return

    Popup(
        alignment = Alignment.Center,
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            clippingEnabled = false
        )
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin.Center,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMedium)),
            exit = scaleOut(
                targetScale = 0.92f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) + fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium))
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .widthIn(min = 220.dp, max = 300.dp)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    AppMenuRow("Customize", onCustomizeClick)
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                    if (isFolder) {
                        val coverLabel = if (isCoverMode) "Cover Mode: ON" else "Cover Mode: OFF"
                        AppMenuRow(coverLabel, onCoverModeToggle ?: {})
                    } else {
                        AppMenuRow("App Info", onAppInfoClick)
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                    AppMenuRow("Remove", onRemoveClick)
                }
            }
        }
    }
}

@Composable
private fun AppMenuRow(
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
