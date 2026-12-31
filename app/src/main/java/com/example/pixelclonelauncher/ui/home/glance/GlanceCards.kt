package com.example.pixelclonelauncher.ui.home.glance

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import android.os.LocaleList
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.glance.AlarmGlanceState
import com.example.pixelclonelauncher.data.glance.BatteryGlanceState
import com.example.pixelclonelauncher.data.glance.CalendarGlanceState
import com.example.pixelclonelauncher.data.glance.ClockTimerGlanceState
import com.example.pixelclonelauncher.data.glance.DeliveryBrand
import com.example.pixelclonelauncher.data.glance.DeliveryGlanceState
import com.example.pixelclonelauncher.data.glance.GlanceLiveBridge
import com.example.pixelclonelauncher.data.glance.HydrationGlanceState
import com.example.pixelclonelauncher.data.glance.LiveMapTileResult
import com.example.pixelclonelauncher.data.glance.MapsNavigationGlanceState
import com.example.pixelclonelauncher.data.glance.MediaBadgeVisual
import com.example.pixelclonelauncher.data.glance.MediaControlDispatcher
import com.example.pixelclonelauncher.data.glance.MusicGlanceState
import com.example.pixelclonelauncher.data.glance.WeatherGlanceState
import com.example.pixelclonelauncher.data.glance.WmoWeatherMapper
import com.example.pixelclonelauncher.data.glance.formatChargeTimeRemaining
import com.example.pixelclonelauncher.data.glance.formatRelativeCountdown
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Android 17 Material 3 Expressive soft-scalloped 8-lobe cookie silhouette (zero external libs).
 */
private val ExpressiveCookie8Shape: Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseRadius = minOf(cx, cy) * 0.90f
    val lobeAmplitude = minOf(cx, cy) * 0.085f
    val steps = 96
    for (i in 0..steps) {
        val theta = (2.0 * PI * i) / steps
        val r = baseRadius + lobeAmplitude * cos(8.0 * theta).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val ExpressiveSquircle16 = RoundedCornerShape(16.dp)
private val ExpressivePillSquare18 = RoundedCornerShape(18.dp)

// Shared Smartspace alignment constants so every card stays locked to steady baselines
internal val SmartspaceSlotHeight = 58.dp
private val SmartspaceHorizontalPadding = 4.dp
private val SmartspaceIconToTextGap = 12.dp

// Borderless Option 2 Music Widget constants (shared with unit tests)
internal const val MUSIC_TITLE_MAX_WIDTH_DP = 135
internal const val MUSIC_MARQUEE_VELOCITY_DP = 36
internal const val MUSIC_MARQUEE_INITIAL_DELAY_MS = 1000
internal const val MUSIC_MARQUEE_REPEAT_DELAY_MS = 1200
internal const val MUSIC_MARQUEE_SPACING_FRACTION = 1f
internal const val MUSIC_ALBUM_ART_SIZE_DP = 34
internal const val MUSIC_ART_CONTAINER_SIZE_DP = 38
internal const val MUSIC_APP_BADGE_SIZE_DP = 15
internal const val MUSIC_CONTROL_TOUCH_TARGET_DP = 36
internal const val MUSIC_CONTROL_ICON_SIZE_DP = 22

@Immutable
data class SmartspacePalette(
    val useDarkText: Boolean
) {
    val primaryText: Color = if (useDarkText) Color(0xFF1A1C1E) else Color.White
    val secondaryText: Color = if (useDarkText) {
        Color(0xFF1A1C1E).copy(alpha = 0.80f)
    } else {
        Color.White.copy(alpha = 0.90f)
    }
    val textShadow: Shadow = if (useDarkText) {
        Shadow(
            color = Color.White.copy(alpha = 0.28f),
            offset = Offset(0f, 1f),
            blurRadius = 3f
        )
    } else {
        Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
        )
    }
    val dotActive: Color = primaryText.copy(alpha = 0.92f)
    val dotInactive: Color = primaryText.copy(alpha = 0.42f)
    val rimBorder: Color = if (useDarkText) {
        Color.Black.copy(alpha = 0.10f)
    } else {
        Color.White.copy(alpha = 0.28f)
    }
}

@Composable
private fun SmartspacePalette.chipContainerColor(): Color = if (useDarkText) {
    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
} else {
    Color(0xFF1A1E26).copy(alpha = 0.52f)
}

@Composable
private fun SmartspacePalette.chipContentColor(): Color = if (useDarkText) {
    MaterialTheme.colorScheme.onSurface
} else {
    Color.White
}

@Composable
private fun SmartspacePalette.chipBorderColor(): Color = if (useDarkText) {
    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
} else {
    Color.White.copy(alpha = 0.22f)
}

@Composable
private fun Modifier.expressivePressScale(interactionSource: MutableInteractionSource): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "smartspacePressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private fun resolveActiveLocale(locales: LocaleList): Locale =
    if (!locales.isEmpty) locales[0] else Locale.getDefault()

private fun formatLiters(ml: Int): String {
    val liters = ml / 1000f
    return if (ml % 1000 == 0) "${ml / 1000} L"
    else String.format(Locale.US, "%.1f L", liters)
}

private fun greetingForHour(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Good night"
}

private fun weatherIconTint(code: Int, isDay: Boolean, fallback: Color): Color = when {
    code == 0 && isDay -> Color(0xFFFFD54F)
    (code == 1 || code == 2) && isDay -> Color(0xFFFFE082)
    code in listOf(95, 96, 99) -> Color(0xFFFFB74D)
    code in listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82) -> Color(0xFF90CAF9)
    else -> fallback
}

@Composable
private fun ExpressiveVisualTile(
    containerColor: Color,
    palette: SmartspacePalette,
    shape: Shape = ExpressiveSquircle16,
    sizeDp: Int = 46,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .shadow(elevation = 4.dp, shape = shape, clip = false)
            .clip(shape)
            .background(containerColor)
            .border(0.75.dp, palette.rimBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun InlineActionPill(
    label: String,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    accentBg: Color? = null,
    accentContent: Color? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg = accentBg ?: palette.chipContainerColor()
    val fg = accentContent ?: palette.chipContentColor()
    val border = if (accentBg != null) Color.White.copy(alpha = 0.24f) else palette.chipBorderColor()

    Box(
        modifier = Modifier
            .expressivePressScale(interactionSource)
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun InlineIconChip(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    palette: SmartspacePalette,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg = palette.chipContainerColor()
    val fg = palette.chipContentColor()
    val border = palette.chipBorderColor()

    Box(
        modifier = Modifier
            .size(width = 36.dp, height = 34.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .expressivePressScale(interactionSource)
                .size(30.dp)
                .clip(CircleShape)
                .background(bg)
                .border(0.75.dp, border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Unified primary At a Glance card (always index 0):
 * - Line 1: Greeting (+ optional name) when enabled, or classic Date fallback when off.
 * - Line 2: Clean aligned metadata row (`Date • Time • [Weather icon] Temp` or `Time • [Weather icon] Temp`),
 *   strictly with NO Hydration and NO Battery stats inside this card.
 */
@Composable
fun PrimaryAtAGlanceCard(
    currentDate: LocalDate,
    currentHour: Int,
    formattedTime: String,
    model: GlanceCardModel.Primary,
    palette: SmartspacePalette,
    onDateClick: () -> Unit,
    onWeatherClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locales = LocalConfiguration.current.locales
    val locale = remember(locales) { resolveActiveLocale(locales) }
    val formattedDate = remember(currentDate, locale) {
        val formatter = DateTimeFormatter.ofPattern("EEE, MMM d", locale)
        currentDate.format(formatter)
    }
    val headlineText = remember(model.showGreeting, currentHour, model.userName, formattedDate) {
        if (model.showGreeting) {
            val base = greetingForHour(currentHour)
            val trimmed = model.userName.trim()
            if (trimmed.isEmpty()) base else "$base, $trimmed"
        } else {
            formattedDate
        }
    }
    val showWeather = model.weatherEnabled && model.weather != null && model.weather.hasValidData
    val dateTimeLine = remember(model.showGreeting, model.showTime, formattedDate, formattedTime) {
        buildList {
            if (model.showGreeting) add(formattedDate)
            if (model.showTime && formattedTime.isNotBlank()) add(formattedTime)
        }.joinToString(" • ")
    }

    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
    ) {
        Text(
            text = headlineText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Medium,
                shadow = palette.textShadow
            ),
            color = palette.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDateClick
                )
        )

        if (dateTimeLine.isNotEmpty() || showWeather) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (dateTimeLine.isNotEmpty()) {
                    Text(
                        text = dateTimeLine,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                            shadow = palette.textShadow
                        ),
                        color = palette.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDateClick
                            )
                    )
                }

                if (dateTimeLine.isNotEmpty() && showWeather) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = palette.textShadow
                        ),
                        color = palette.secondaryText
                    )
                }

                if (showWeather) {
                    val weather = model.weather!!
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onWeatherClick
                            )
                    ) {
                        Icon(
                            painter = painterResource(
                                WmoWeatherMapper.iconResFor(weather.weatherCode, weather.isDay)
                            ),
                            contentDescription = null,
                            tint = if (palette.useDarkText) {
                                palette.primaryText
                            } else {
                                weatherIconTint(weather.weatherCode, weather.isDay, palette.primaryText)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = weather.formattedTempWithUnit(model.useFahrenheit),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                shadow = palette.textShadow
                            ),
                            color = palette.secondaryText,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MapsNavigationCard(
    data: MapsNavigationGlanceState,
    palette: SmartspacePalette,
    liveMapTile: LiveMapTileResult? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val previewBitmap = remember(data.previewBitmap) { data.previewBitmap?.asImageBitmap() }
    val liveTileBitmap = remember(liveMapTile?.bitmap) { liveMapTile?.bitmap?.asImageBitmap() }
    val maneuverBitmap = remember(data.maneuverIcon) { data.maneuverIcon?.asImageBitmap() }
    val mapsGreen = Color(0xFF0F7B58)
    val subtitle = listOfNotNull(
        data.details.takeIf { it.isNotBlank() },
        data.etaText?.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 300.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        // Priority 1: Real notification picture; Priority 2: Live CartoDB street map tile;
        // Priority 3: Clean 46dp Google Maps-green M3 Expressive squircle (never a fake route).
        when {
            previewBitmap != null -> {
                Box(
                    modifier = Modifier
                        .size(width = 78.dp, height = 46.dp)
                        .shadow(elevation = 4.dp, shape = ExpressiveSquircle16, clip = false)
                        .clip(ExpressiveSquircle16)
                        .border(0.75.dp, palette.rimBorder, ExpressiveSquircle16)
                ) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(mapsGreen)
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (maneuverBitmap != null) {
                            Image(
                                bitmap = maneuverBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_navigation),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            liveTileBitmap != null && liveMapTile != null -> {
                Box(
                    modifier = Modifier
                        .size(width = 78.dp, height = 46.dp)
                        .shadow(elevation = 4.dp, shape = ExpressiveSquircle16, clip = false)
                        .clip(ExpressiveSquircle16)
                        .border(0.75.dp, palette.rimBorder, ExpressiveSquircle16)
                ) {
                    // Render live street tile cropped smoothly around the user's (fracX, fracY)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val drawSize = size.width * 1.45f
                        val centerPxX = size.width / 2f
                        val centerPxY = size.height / 2f
                        val desiredLeft = centerPxX - (liveMapTile.fracX * drawSize)
                        val desiredTop = centerPxY - (liveMapTile.fracY * drawSize)
                        val left = desiredLeft.coerceIn(size.width - drawSize, 0f)
                        val top = desiredTop.coerceIn(size.height - drawSize, 0f)
                        drawImage(
                            image = liveTileBitmap,
                            dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(drawSize.toInt(), drawSize.toInt())
                        )
                        // Glowing blue current-location dot at exact user position inside tile
                        val dotX = (left + liveMapTile.fracX * drawSize).coerceIn(8f, size.width - 8f)
                        val dotY = (top + liveMapTile.fracY * drawSize).coerceIn(8f, size.height - 8f)
                        drawCircle(Color(0xFF1A73E8).copy(alpha = 0.28f), radius = 12f, center = Offset(dotX, dotY))
                        drawCircle(Color.White, radius = 6.5f, center = Offset(dotX, dotY))
                        drawCircle(Color(0xFF1A73E8), radius = 4.8f, center = Offset(dotX, dotY))
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(mapsGreen)
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (maneuverBitmap != null) {
                            Image(
                                bitmap = maneuverBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_navigation),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            else -> {
                ExpressiveVisualTile(
                    containerColor = mapsGreen,
                    palette = palette,
                    shape = ExpressiveSquircle16,
                    sizeDp = 46
                ) {
                    if (maneuverBitmap != null) {
                        Image(
                            bitmap = maneuverBitmap,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_navigation),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = data.instruction,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = palette.textShadow
                ),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_navigation),
                        contentDescription = null,
                        tint = palette.secondaryText,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            shadow = palette.textShadow
                        ),
                        color = palette.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun TorchOnCard(
    palette: SmartspacePalette,
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val tileBg = if (isDark) Color(0xFF4A3800) else Color(0xFFFFE08A)
    val iconFg = if (isDark) Color(0xFFFFD56B) else Color(0xFF5C4300)
    val triggerTurnOff = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onTurnOff()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 260.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = triggerTurnOff
            )
    ) {
        ExpressiveVisualTile(
            containerColor = tileBg,
            palette = palette,
            shape = ExpressivePillSquare18,
            sizeDp = 46
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_flashlight),
                contentDescription = null,
                tint = iconFg,
                modifier = Modifier.size(23.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = "Flashlight is on",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = palette.textShadow
                ),
                color = palette.primaryText,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_flashlight),
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(13.dp)
                )
                InlineActionPill(
                    label = "Turn off",
                    palette = palette,
                    onClick = triggerTurnOff
                )
            }
        }
    }
}

@Composable
fun LiveDeliveryCard(
    data: DeliveryGlanceState,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val brandAccent = Color(data.brand.accentColorArgb)
    val badgeContent = if (data.brand == DeliveryBrand.BLINKIT) Color(0xFF211A00) else Color.White
    val previewBitmap = remember(data.previewBitmap) { data.previewBitmap?.asImageBitmap() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 300.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        if (previewBitmap != null) {
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 46.dp)
                    .shadow(elevation = 4.dp, shape = ExpressiveSquircle16, clip = false)
                    .clip(ExpressiveSquircle16)
                    .border(0.75.dp, palette.rimBorder, ExpressiveSquircle16)
            ) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(brandAccent)
                        .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delivery_bag),
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        } else {
            ExpressiveVisualTile(
                containerColor = brandAccent,
                palette = palette,
                shape = ExpressiveSquircle16,
                sizeDp = 46
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delivery_bag),
                    contentDescription = null,
                    tint = badgeContent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        shadow = palette.textShadow
                    ),
                    color = palette.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!data.etaText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(brandAccent.copy(alpha = 0.94f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .padding(horizontal = 7.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = data.etaText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeContent,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(brandAccent)
                )
                Text(
                    text = data.statusText.ifBlank { data.brand.displayName },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        shadow = palette.textShadow
                    ),
                    color = palette.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (data.progress in 0f..1f) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { data.progress },
                    color = brandAccent,
                    trackColor = palette.primaryText.copy(alpha = 0.28f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .width(112.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        }
    }
}

@Composable
fun CalendarEventCard(
    data: CalendarGlanceState,
    nowMillis: Long,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val eventDate = remember(data.startMillis) {
        Instant.ofEpochMilli(data.startMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    }
    val dayNumber = eventDate.dayOfMonth.toString()
    val monthMicro = remember(eventDate) {
        eventDate.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())).uppercase()
    }
    val timeLabel = remember(data, nowMillis) {
        when {
            data.isAllDay -> "All day"
            data.isOngoing -> "Now"
            data.isDemo -> "In 15 min"
            else -> formatRelativeCountdown(data.startMillis, nowMillis)
        }
    }
    val subtitle = remember(timeLabel, data.location) {
        listOfNotNull(timeLabel, data.location?.takeIf { it.isNotBlank() }).joinToString(" • ")
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 300.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        // Two-tone M3 Expressive calendar badge (primary header strip + surfaceContainerLowest body)
        ExpressiveVisualTile(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            palette = palette,
            shape = ExpressiveSquircle16,
            sizeDp = 46
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(15.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = monthMicro,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.primary,
                        lineHeight = 9.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dayNumber,
                        style = TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            lineHeight = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = data.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = palette.textShadow
                ),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calendar_event),
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        shadow = palette.textShadow
                    ),
                    color = palette.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AlarmUpcomingCard(
    data: AlarmGlanceState,
    nowMillis: Long,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val alarmTime = remember(data.triggerTimeMillis, data.fixedTimeLabel) {
        data.fixedTimeLabel ?: run {
            val formatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault())
            Instant.ofEpochMilli(data.triggerTimeMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
                .format(formatter)
        }
    }
    val countdown = remember(data.triggerTimeMillis, nowMillis, data.fixedCountdownLabel) {
        data.fixedCountdownLabel ?: formatRelativeCountdown(data.triggerTimeMillis, nowMillis)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 280.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        ExpressiveVisualTile(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.95f),
            palette = palette,
            shape = CircleShape,
            sizeDp = 46
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_alarm),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(23.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = "Alarm • $alarmTime",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = palette.textShadow
                ),
                color = palette.primaryText,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_alarm),
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = countdown,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        shadow = palette.textShadow
                    ),
                    color = palette.secondaryText,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ClockTimerCard(
    data: ClockTimerGlanceState,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pillBg = if (data.isRingingAlarm) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f)
    } else {
        palette.chipContainerColor()
    }
    val pillFg = if (data.isRingingAlarm) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        palette.chipContentColor()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 260.dp)
            .height(46.dp)
            .expressivePressScale(interactionSource)
            .clip(RoundedCornerShape(50))
            .background(pillBg)
            .border(0.75.dp, palette.chipBorderColor(), RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_alarm),
            contentDescription = null,
            tint = pillFg,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = if (data.detail.isNotBlank()) "${data.label} • ${data.detail}" else data.label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            color = pillFg,
            maxLines = 1,
            modifier = Modifier
                .weight(1f, fill = false)
                .then(
                    if (LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.STARTED)) {
                        Modifier.basicMarquee()
                    } else {
                        Modifier
                    }
                )
        )
    }
}

@Composable
fun MusicNowPlayingCard(
    data: MusicGlanceState,
    palette: SmartspacePalette,
    onBodyClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bodyInteraction = remember { MutableInteractionSource() }
    val albumBitmap = remember(data.albumArt) { data.albumArt?.asImageBitmap() }
    val resolvedAppIconBitmap = remember(data.packageName, data.appIcon) {
        data.appIcon ?: if (data.packageName.isNotBlank()) {
            GlanceLiveBridge.resolveAppInfo(context, data.packageName).second
        } else {
            null
        }
    }
    val appIconImage = remember(resolvedAppIconBitmap) { resolvedAppIconBitmap?.asImageBitmap() }
    val smallIconImage = remember(data.fallbackSmallIcon) { data.fallbackSmallIcon?.asImageBitmap() }
    val badgeVisual = remember(appIconImage != null, smallIconImage != null) {
        MediaControlDispatcher.resolveBadgeVisual(
            hasAppIcon = appIconImage != null,
            hasNotificationSmallIcon = smallIconImage != null
        )
    }

    val musicShadow = remember(palette.useDarkText) {
        if (palette.useDarkText) {
            Shadow(
                color = Color.White.copy(alpha = 0.28f),
                offset = Offset(0f, 1f),
                blurRadius = 3f
            )
        } else {
            Shadow(
                color = Color.Black.copy(alpha = 0.45f),
                offset = Offset(0f, 1.5f),
                blurRadius = 4f
            )
        }
    }
    val titleColor = if (palette.useDarkText) palette.primaryText else Color.White
    val artistColor = if (palette.useDarkText) {
        palette.secondaryText.copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val iconShadowColor = if (palette.useDarkText) {
        Color.White.copy(alpha = 0.25f)
    } else {
        Color.Black.copy(alpha = 0.45f)
    }
    val hasArtist = data.artist.isNotBlank()
    val maxTitleWidthPx = with(LocalDensity.current) { MUSIC_TITLE_MAX_WIDTH_DP.dp.toPx() }
    var titleMayOverflow by remember(data.title) { mutableStateOf(false) }

    // Borderless Option 2 layout: strictly compact left-aligned footprint.
    // Split into two SIBLING regions so Play/Pause & Next NEVER sit inside the open-app clickable.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth(Alignment.Start)
            .height(SmartspaceSlotHeight)
            .padding(start = SmartspaceHorizontalPadding)
    ) {
        // Region 1: Open playing app ([Album Art + App Badge] + [135.dp Marquee Title/Artist])
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .wrapContentWidth(Alignment.Start)
                .expressivePressScale(bodyInteraction)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = bodyInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onBodyClick
                )
                .padding(vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier.size(MUSIC_ART_CONTAINER_SIZE_DP.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(MUSIC_ALBUM_ART_SIZE_DP.dp)
                        .shadow(elevation = 3.dp, shape = RoundedCornerShape(8.dp), clip = false)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (albumBitmap != null) Color.Black.copy(alpha = 0.25f)
                            else Color.Black.copy(alpha = 0.35f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (albumBitmap != null) {
                        Image(
                            bitmap = albumBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        when (badgeVisual) {
                            MediaBadgeVisual.APP_ICON -> appIconImage?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            MediaBadgeVisual.NOTIFICATION_SMALL_ICON -> smallIconImage?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            MediaBadgeVisual.MUSIC_NOTE_VECTOR -> Icon(
                                painter = painterResource(R.drawable.ic_music_note),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Dynamic playing app badge overlay ONLY when album art is present (never duplicate)
                if (albumBitmap != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(MUSIC_APP_BADGE_SIZE_DP.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A1C1E))
                            .border(1.dp, Color.Black.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        when (badgeVisual) {
                            MediaBadgeVisual.APP_ICON -> appIconImage?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                            MediaBadgeVisual.NOTIFICATION_SMALL_ICON -> smallIconImage?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            MediaBadgeVisual.MUSIC_NOTE_VECTOR -> Icon(
                                painter = painterResource(R.drawable.ic_music_note),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.widthIn(max = MUSIC_TITLE_MAX_WIDTH_DP.dp)
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = MUSIC_TITLE_MAX_WIDTH_DP.dp)
                        .graphicsLayer {
                            compositingStrategy = if (titleMayOverflow) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            if (titleMayOverflow && size.width > 0f) {
                                val fadeWidth = 10.dp.toPx().coerceAtMost(size.width * 0.14f)
                                val frac = (fadeWidth / size.width).coerceIn(0.01f, 0.2f)
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        0f to Color.Transparent,
                                        frac to Color.Black,
                                        (1f - frac) to Color.Black,
                                        1f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                ) {
                    Text(
                        text = data.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = musicShadow
                        ),
                        color = titleColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        onTextLayout = { result ->
                            val overflows = result.didOverflowWidth ||
                                result.hasVisualOverflow ||
                                result.multiParagraph.width > maxTitleWidthPx + 0.5f ||
                                result.size.width > maxTitleWidthPx + 0.5f
                            if (overflows != titleMayOverflow) {
                                titleMayOverflow = overflows
                            }
                        },
                        modifier = if (LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.STARTED)) {
                            Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                animationMode = MarqueeAnimationMode.Immediately,
                                repeatDelayMillis = MUSIC_MARQUEE_REPEAT_DELAY_MS,
                                initialDelayMillis = MUSIC_MARQUEE_INITIAL_DELAY_MS,
                                spacing = MarqueeSpacing.fractionOfContainer(MUSIC_MARQUEE_SPACING_FRACTION),
                                velocity = MUSIC_MARQUEE_VELOCITY_DP.dp
                            )
                        } else {
                            Modifier
                        }
                    )
                }

                if (hasArtist) {
                    Text(
                        text = data.artist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Normal,
                            shadow = musicShadow
                        ),
                        color = artistColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = MUSIC_TITLE_MAX_WIDTH_DP.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Region 2: Standalone borderless sibling controls (OUTSIDE open-app clickable)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BorderlessMediaControlButton(
                iconRes = if (data.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                contentDescription = if (data.isPlaying) "Pause" else "Play",
                tint = titleColor,
                shadowColor = iconShadowColor,
                onClick = onTogglePlayPause
            )
            BorderlessMediaControlButton(
                iconRes = R.drawable.ic_skip_next,
                contentDescription = "Next track",
                tint = titleColor,
                shadowColor = iconShadowColor,
                onClick = onSkipNext
            )
        }
    }
}

@Composable
private fun BorderlessMediaControlButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    shadowColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 1100f),
        label = "mediaControlScale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(MUSIC_CONTROL_TOUCH_TARGET_DP.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 18.dp, color = tint),
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = shadowColor,
            modifier = Modifier
                .size(MUSIC_CONTROL_ICON_SIZE_DP.dp)
                .offset(y = 1.dp)
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(MUSIC_CONTROL_ICON_SIZE_DP.dp)
        )
    }
}

@Composable
fun HydrationGlanceCard(
    data: HydrationGlanceState,
    isDue: Boolean,
    palette: SmartspacePalette,
    onBodyClick: () -> Unit,
    onAddGlass: () -> Unit,
    onSnooze15m: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val interactionSource = remember { MutableInteractionSource() }
    val containerBg = if (isDark) Color(0xFF16324F) else Color(0xFFD3E4FF)
    val dropTint = if (isDark) Color.White else Color(0xFF0A3A6E)
    val waterFillColor = Color(0xFF4EA1FF)
    val animatedFill by animateFloatAsState(
        targetValue = data.progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "hydrationLiquidFill"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 300.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onBodyClick
            )
    ) {
        ExpressiveVisualTile(
            containerColor = containerBg,
            palette = palette,
            shape = ExpressivePillSquare18,
            sizeDp = 46
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val fillHeight = size.height * animatedFill
                    if (fillHeight > 0f) {
                        val topY = size.height - fillHeight
                        val wavePath = Path().apply {
                            moveTo(0f, topY)
                            cubicTo(
                                size.width * 0.30f, topY - 4f,
                                size.width * 0.70f, topY + 4f,
                                size.width, topY
                            )
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(
                            path = wavePath,
                            color = waterFillColor.copy(alpha = if (isDark) 0.72f else 0.62f)
                        )
                    }
                }
                Icon(
                    painter = painterResource(R.drawable.ic_water_drop),
                    contentDescription = null,
                    tint = if (animatedFill > 0.55f) Color.White else dropTint,
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.Center)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = if (isDue) "Time to hydrate" else "Hydration",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = palette.textShadow
                ),
                color = palette.primaryText,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${formatLiters(data.consumedMl)} / ${formatLiters(data.goalMl)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        shadow = palette.textShadow
                    ),
                    color = palette.secondaryText,
                    maxLines = 1
                )
                InlineActionPill(
                    label = "+1",
                    palette = palette,
                    accentBg = waterFillColor.copy(alpha = 0.92f),
                    accentContent = Color.White,
                    onClick = onAddGlass
                )
                if (isDue) {
                    InlineActionPill(
                        label = "15m",
                        palette = palette,
                        onClick = onSnooze15m
                    )
                }
            }
        }
    }
}

@Composable
fun BatteryAlertCard(
    kind: GlanceCardModel.BatteryAlertKind,
    state: BatteryGlanceState,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val ringColor = when (kind) {
        GlanceCardModel.BatteryAlertKind.LOW -> MaterialTheme.colorScheme.error
        GlanceCardModel.BatteryAlertKind.CHARGING -> MaterialTheme.colorScheme.primary
        GlanceCardModel.BatteryAlertKind.FULL -> Color(0xFF2E9E5B)
    }
    val tileBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    val labelFg = MaterialTheme.colorScheme.onSurface
    val iconRes = when (kind) {
        GlanceCardModel.BatteryAlertKind.LOW -> R.drawable.ic_battery_low
        GlanceCardModel.BatteryAlertKind.CHARGING -> R.drawable.ic_battery_charging
        GlanceCardModel.BatteryAlertKind.FULL -> R.drawable.ic_battery_full
    }
    val title = when (kind) {
        GlanceCardModel.BatteryAlertKind.LOW -> "Battery low"
        GlanceCardModel.BatteryAlertKind.CHARGING -> "Charging"
        GlanceCardModel.BatteryAlertKind.FULL -> "Fully charged"
    }
    val subtitle = when (kind) {
        GlanceCardModel.BatteryAlertKind.LOW -> "Tap for battery settings"
        GlanceCardModel.BatteryAlertKind.CHARGING -> {
            formatChargeTimeRemaining(state.chargeTimeRemainingMillis).ifBlank { "Plugged in" }
        }
        GlanceCardModel.BatteryAlertKind.FULL -> "Ready to unplug"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 280.dp)
            .height(SmartspaceSlotHeight)
            .padding(horizontal = SmartspaceHorizontalPadding)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        ExpressiveVisualTile(
            containerColor = tileBg,
            palette = palette,
            shape = CircleShape,
            sizeDp = 46
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.size(36.dp)) {
                    val stroke = 4.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = ringColor.copy(alpha = 0.22f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = (state.level.coerceIn(0, 100) / 100f) * 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${state.level}%",
                    style = TextStyle(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = labelFg,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = palette.textShadow
                ),
                color = palette.primaryText,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        shadow = palette.textShadow
                    ),
                    color = palette.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherForecastBottomSheet(
    weather: WeatherGlanceState,
    useFahrenheit: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lastUpdatedLabel = remember(weather.lastUpdatedMillis) {
        if (weather.lastUpdatedMillis <= 0L) "Not updated yet"
        else "Updated " + SimpleDateFormat("hh:mm a", Locale.getDefault())
            .format(Date(weather.lastUpdatedMillis))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = weather.city.ifBlank { "Local Weather" },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = WmoWeatherMapper.labelFor(weather.weatherCode, weather.isDay),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !weather.isLoading,
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (weather.isLoading) "Updating" else "Refresh")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(
                            WmoWeatherMapper.iconResFor(weather.weatherCode, weather.isDay)
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.width(18.dp))
                    Column {
                        Text(
                            text = weather.formattedTempWithUnit(useFahrenheit),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val hiLo = weather.formattedHighLow(useFahrenheit)
                        if (hiLo.isNotBlank()) {
                            Text(
                                text = hiLo,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = weather.errorMessage ?: "$lastUpdatedLabel • Open-Meteo",
                style = MaterialTheme.typography.bodySmall,
                color = if (weather.errorMessage != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickHydrationBottomSheet(
    data: HydrationGlanceState,
    onAddGlass: () -> Unit,
    onUndoGlass: () -> Unit,
    onSnooze15m: () -> Unit,
    onResetToday: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val waterBlue = Color(0xFF4EA1FF)
    val animatedProgress by animateFloatAsState(
        targetValue = data.progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "hydrationSheetProgress"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(ExpressiveSquircle16)
                        .background(waterBlue.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_water_drop),
                        contentDescription = null,
                        tint = waterBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hydration",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${data.consumedMl} ml / ${data.goalMl} ml",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${(animatedProgress * 100f).toInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = waterBlue
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = waterBlue,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onAddGlass,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+1 Glass (+${data.glassSizeMl} ml)", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onUndoGlass,
                    enabled = data.consumedMl > 0,
                    shape = RoundedCornerShape(50)
                ) {
                    Text("-1 Undo", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onSnooze15m()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Snooze 15m", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onResetToday,
                    enabled = data.consumedMl > 0,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset Today", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    }
                ) {
                    Text("Hydration Settings")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}
