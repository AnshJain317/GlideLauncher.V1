package com.example.pixelclonelauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle

/**
 * Stock Android 17 Pixel Launcher notification badge anchored tightly on the upper-right ~45°
 * shoulder of the circular icon image box (never floating in outer tile whitespace).
 * Uses a solid filled Material You accent (no thick white hollow ring) with at most a subtle
 * 0.5.dp hairline edge for contrast across light and dark drawers/wallpapers.
 */
@Composable
fun NotificationBadgeOverlay(
    count: Int,
    style: NotificationBadgeStyle,
    modifier: Modifier = Modifier,
    iconSize: Dp = 56.dp,
    isDarkTheme: Boolean = isSystemInDarkTheme()
) {
    if (count <= 0 || style == NotificationBadgeStyle.OFF) return

    val colorScheme = MaterialTheme.colorScheme
    val useTertiary = if (isDarkTheme) {
        colorScheme.tertiary.luminance() > 0.25f
    } else {
        colorScheme.tertiary.luminance() < 0.65f
    }
    val badgeColor = if (useTertiary) colorScheme.tertiary else colorScheme.primary
    val contentColor = if (useTertiary) colorScheme.onTertiary else colorScheme.onPrimary
    val hairlineColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    // Proportional inward nudge (~0.03f * iconSize) hugs the upper-right 45° rim of the circle.
    val shoulderNudge = (iconSize * 0.03f).coerceIn(1.dp, 2.5.dp)

    when (style) {
        NotificationBadgeStyle.OFF -> Unit
        NotificationBadgeStyle.DOT -> {
            Box(
                modifier = modifier
                    .offset(x = -shoulderNudge, y = shoulderNudge)
                    .size(11.5.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
                    .border(width = 0.5.dp, color = hairlineColor, shape = CircleShape)
            )
        }

        NotificationBadgeStyle.COUNT -> {
            val label = if (count > 99) "99+" else count.toString()
            Box(
                modifier = modifier
                    .offset(x = 1.dp, y = shoulderNudge)
                    .defaultMinSize(minWidth = 18.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(badgeColor)
                    .border(width = 0.5.dp, color = hairlineColor, shape = RoundedCornerShape(50))
                    .padding(horizontal = 4.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = contentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}
