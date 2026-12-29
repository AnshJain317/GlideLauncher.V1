package com.example.pixelclonelauncher.ui.home.glance

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.glance.AlarmGlanceState
import com.example.pixelclonelauncher.data.glance.BatteryGlanceState
import com.example.pixelclonelauncher.data.glance.CalendarGlanceState
import com.example.pixelclonelauncher.data.glance.DeliveryBrand
import com.example.pixelclonelauncher.data.glance.DeliveryGlanceState
import com.example.pixelclonelauncher.data.glance.HydrationGlanceState
import com.example.pixelclonelauncher.data.glance.MapsNavigationGlanceState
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

@Composable
fun DateAndWeatherCard(
    currentDate: LocalDate,
    model: GlanceCardModel.DateAndWeather,
    palette: SmartspacePalette,
    onDateClick: () -> Unit,
    onWeatherClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formattedDate = remember(currentDate, Locale.getDefault()) {
        val formatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
        currentDate.format(formatter)
    }

    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(60.dp)
            .padding(horizontal = 2.dp)
    ) {
        Text(
            text = formattedDate,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Medium,
                shadow = palette.textShadow
            ),
            color = palette.primaryText,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDateClick
                )
        )

        if (model.weatherEnabled) {
            val weather = model.weather
            if (weather != null && weather.hasValidData) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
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
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "${weather.formattedTempWithUnit(model.useFahrenheit)} • ${
                            WmoWeatherMapper.labelFor(weather.weatherCode, weather.isDay)
                        }",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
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
fun GreetingCard(
    model: GlanceCardModel.Greeting,
    currentHour: Int,
    palette: SmartspacePalette,
    onWeatherClick: () -> Unit,
    onHydrationClick: () -> Unit,
    onBatteryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val greetingText = remember(currentHour, model.userName) {
        val base = greetingForHour(currentHour)
        val trimmed = model.userName.trim()
        if (trimmed.isEmpty()) base else "$base, $trimmed"
    }

    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(60.dp)
            .padding(horizontal = 2.dp)
    ) {
        Text(
            text = greetingText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Medium,
                shadow = palette.textShadow
            ),
            color = palette.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (model.weatherEnabled && model.weather != null && model.weather.hasValidData) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onWeatherClick
                    )
                ) {
                    Icon(
                        painter = painterResource(
                            WmoWeatherMapper.iconResFor(model.weather.weatherCode, model.weather.isDay)
                        ),
                        contentDescription = null,
                        tint = if (palette.useDarkText) {
                            palette.secondaryText
                        } else {
                            weatherIconTint(model.weather.weatherCode, model.weather.isDay, palette.secondaryText)
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = model.weather.formattedTempWithUnit(model.useFahrenheit),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = palette.textShadow
                        ),
                        color = palette.secondaryText,
                        maxLines = 1
                    )
                }
            }

            if (model.hydration != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onHydrationClick
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_water_drop),
                        contentDescription = null,
                        tint = if (palette.useDarkText) palette.secondaryText else Color(0xFF81D4FA),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${formatLiters(model.hydration.consumedMl)} / ${formatLiters(model.hydration.goalMl)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = palette.textShadow
                        ),
                        color = palette.secondaryText,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onBatteryClick
                )
            ) {
                Icon(
                    painter = painterResource(
                        if (model.batteryLevel <= 20) R.drawable.ic_battery_low
                        else R.drawable.ic_battery_full
                    ),
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${model.batteryLevel}%",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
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
fun MapsNavigationCard(
    data: MapsNavigationGlanceState,
    palette: SmartspacePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val interactionSource = remember { MutableInteractionSource() }
    val maneuverBitmap = remember(data.maneuverIcon) { data.maneuverIcon?.asImageBitmap() }
    val routePrimary = MaterialTheme.colorScheme.primary
    val mapBase = if (isDark) Color(0xFF1F2A33) else Color(0xFFE7F0EA)
    val roadColor = if (isDark) Color(0xFF334452) else Color.White
    val parkColor = if (isDark) Color(0xFF253A31) else Color(0xFFCDE5D2)
    val subtitle = listOfNotNull(
        data.details.takeIf { it.isNotBlank() },
        data.etaText?.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(60.dp)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        // M3 Expressive pastel/tonal mini-map card (78dp x 46dp, 18dp rounded)
        Box(
            modifier = Modifier
                .size(width = 78.dp, height = 46.dp)
                .shadow(elevation = 4.dp, shape = ExpressivePillSquare18, clip = false)
                .clip(ExpressivePillSquare18)
                .background(mapBase)
                .border(0.75.dp, palette.rimBorder, ExpressivePillSquare18)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Soft park block
                drawRoundRect(
                    color = parkColor,
                    topLeft = Offset(w * 0.56f, h * 0.48f),
                    size = Size(w * 0.36f, h * 0.40f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
                )

                // Stylized road grid
                drawLine(roadColor, Offset(0f, h * 0.30f), Offset(w, h * 0.30f), strokeWidth = 5f)
                drawLine(roadColor, Offset(w * 0.42f, 0f), Offset(w * 0.42f, h), strokeWidth = 5.5f)
                drawLine(roadColor, Offset(w * 0.78f, 0f), Offset(w * 0.78f, h * 0.46f), strokeWidth = 3.5f)

                // Smooth rounded S-curve route path with halo
                val route = Path().apply {
                    moveTo(w * 0.16f, h * 0.78f)
                    cubicTo(w * 0.32f, h * 0.78f, w * 0.34f, h * 0.30f, w * 0.56f, h * 0.30f)
                    lineTo(w * 0.78f, h * 0.30f)
                }
                drawPath(
                    path = route,
                    color = routePrimary.copy(alpha = 0.28f),
                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = route,
                    color = routePrimary,
                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Start origin dot & pin dot
                drawCircle(Color.White, radius = 5.5f, center = Offset(w * 0.16f, h * 0.78f))
                drawCircle(routePrimary, radius = 3.8f, center = Offset(w * 0.16f, h * 0.78f))
                drawCircle(Color(0xFFEA4335).copy(alpha = 0.30f), radius = 9.5f, center = Offset(w * 0.78f, h * 0.30f))
                drawCircle(Color(0xFFEA4335), radius = 5f, center = Offset(w * 0.78f, h * 0.30f))
            }
            if (maneuverBitmap != null) {
                Image(
                    bitmap = maneuverBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(routePrimary)
                        .padding(2.dp)
                )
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
    val tileBg = if (isDark) Color(0xFF4A3800) else Color(0xFFFFE08A)
    val iconFg = if (isDark) Color(0xFFFFD56B) else Color(0xFF5C4300)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(60.dp)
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
                    onClick = onTurnOff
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

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(60.dp)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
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
            .height(60.dp)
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
            .height(60.dp)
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
fun MusicNowPlayingCard(
    data: MusicGlanceState,
    palette: SmartspacePalette,
    onBodyClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val albumBitmap = remember(data.albumArt) { data.albumArt?.asImageBitmap() }
    val tileShape = if (albumBitmap != null) ExpressiveSquircle16 else ExpressiveCookie8Shape

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(60.dp)
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onBodyClick
            )
    ) {
        ExpressiveVisualTile(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            palette = palette,
            shape = tileShape,
            sizeDp = 46
        ) {
            if (albumBitmap != null) {
                Image(
                    bitmap = albumBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(22.dp)
                )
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (data.artist.isNotBlank()) {
                    Text(
                        text = data.artist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            shadow = palette.textShadow
                        ),
                        color = palette.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 140.dp)
                            .padding(end = 4.dp)
                    )
                }
                InlineIconChip(
                    iconRes = if (data.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    contentDescription = if (data.isPlaying) "Pause" else "Play",
                    palette = palette,
                    onClick = onTogglePlayPause
                )
                InlineIconChip(
                    iconRes = R.drawable.ic_skip_next,
                    contentDescription = "Next track",
                    palette = palette,
                    onClick = onSkipNext
                )
            }
        }
    }
}

@Composable
fun HydrationGlanceCard(
    data: HydrationGlanceState,
    isDue: Boolean,
    palette: SmartspacePalette,
    onAddGlass: () -> Unit,
    onSnooze15m: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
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
        modifier = modifier.height(60.dp)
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
            .height(60.dp)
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
