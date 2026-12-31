package com.example.pixelclonelauncher.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.CustomFontEntry
import com.example.pixelclonelauncher.data.local.DoubleTapGesture
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.SwipeDownGesture
import com.example.pixelclonelauncher.ui.theme.LauncherMotionConfig
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import com.example.pixelclonelauncher.ui.theme.resolveLauncherFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Nothing OS / Pixel Settings inspired rounded preview card with a crisp 1.dp outline border.
 * Lightweight Compose/Canvas wireframe container designed for smooth 120Hz rendering.
 */
@Composable
fun FeatureVisualPreviewCard(
    modifier: Modifier = Modifier,
    caption: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.7f)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            content()
            if (!caption.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Standard outlined (i) info icon stacked above a short plain-language explanation at the bottom
 * of complex settings screens.
 */
@Composable
fun FeatureInfoFooter(
    text: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Minimal reusable mini-phone wireframe frame adapting cleanly to Light and Dark themes.
 */
@Composable
fun MiniPhoneWireframe(
    modifier: Modifier = Modifier,
    width: Dp = 152.dp,
    height: Dp = 204.dp,
    highlightedBorder: Boolean = false,
    content: @Composable BoxScopeWrapper.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val bezelColor = if (highlightedBorder) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.7f else 0.9f)
    }
    val screenBg = if (isDark) Color(0xFF0E141B) else Color(0xFF172738)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(22.dp))
            .background(screenBg)
            .border(
                width = if (highlightedBorder) 2.dp else 1.25.dp,
                color = bezelColor,
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        // Subtle wallpaper gradient inside the wireframe phone
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0D4E7A),
                            Color(0xFF103452),
                            Color(0xFF0B1F2E)
                        )
                    )
                )
        )

        // Inner content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            BoxScopeWrapper(this).content()
        }

        // Camera punch hole
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.35f))
        )

        // Bottom gesture indicator
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .width(34.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.55f))
        )
    }
}

class BoxScopeWrapper(private val scope: androidx.compose.foundation.layout.BoxScope) :
    androidx.compose.foundation.layout.BoxScope by scope

/**
 * Live animated At a Glance wireframe cycling: Greeting + Weather -> Borderless Music -> Maps Nav -> Greeting.
 */
@Composable
fun AtAGlancePreviewWireframe(
    modifier: Modifier = Modifier,
    caption: String? = "Live cards appear automatically and return to Greeting & Weather when finished"
) {
    val motion = LocalLauncherMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isStarted = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    var cardIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(motion.speed, isStarted) {
        if (motion.isOff || !isStarted) {
            if (motion.isOff) cardIndex = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(2200L)
            cardIndex = (cardIndex + 1) % 3
        }
    }

    FeatureVisualPreviewCard(modifier = modifier, caption = caption) {
        MiniPhoneWireframe(width = 212.dp, height = 166.dp) {
            // At a Glance slot at top-left
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                AnimatedContent(
                    targetState = cardIndex,
                    transitionSpec = {
                        val ms = if (motion.isOff) 0 else 280
                        (slideInHorizontally(tween(ms)) { it / 3 } + fadeIn(tween(ms))) togetherWith
                            (slideOutHorizontally(tween(ms)) { -it / 3 } + fadeOut(tween(ms)))
                    },
                    label = "glancePreviewCard"
                ) { idx ->
                    when (idx) {
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Good morning",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = "Wed, Dec 30 • 22°C",
                                fontSize = 9.5.sp,
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1
                            )
                        }

                        1 -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(26.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFFDC2A4A), Color(0xFF2B1854))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_music_note),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1DB954))
                                        .border(1.dp, Color.Black, CircleShape)
                                )
                            }
                            Column(modifier = Modifier.width(82.dp)) {
                                Text(
                                    text = "Blinding Lights...",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                                Text(
                                    text = "The Weeknd",
                                    fontSize = 8.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_pause),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_skip_next),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        else -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0F7B58)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_navigation),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Turn right • 450 m",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = "6 min ETA • Main Rd",
                                    fontSize = 8.5.sp,
                                    color = Color.White.copy(alpha = 0.76f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Tiny Smartspace pager dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 56.dp)
            ) {
                repeat(3) { i ->
                    Box(
                        modifier = Modifier
                            .width(if (i == cardIndex) 10.dp else 4.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (i == cardIndex) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                    )
                }
            }

            // Mini Home dock icons row + search pill
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        Color(0xFF4CAF50),
                        Color(0xFF2196F3),
                        Color(0xFFFFB300),
                        Color(0xFFAB47BC)
                    ).forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(color.copy(alpha = 0.88f))
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(15.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.88f))
                )
            }
        }
    }
}

/**
 * Side-by-side dual mini-phone wireframe visually comparing the selected AnimationSpeed
 * preset against a reference preset in real time.
 */
@Composable
fun AnimationSpeedPreviewWireframe(
    selectedSpeed: AnimationSpeed,
    modifier: Modifier = Modifier
) {
    val referenceSpeed = if (selectedSpeed == AnimationSpeed.SMOOTH_10X) {
        AnimationSpeed.SNAPPY_05X
    } else {
        AnimationSpeed.SMOOTH_10X
    }

    val selectedProgress = remember(selectedSpeed) { Animatable(0f) }
    val referenceProgress = remember(referenceSpeed) { Animatable(0f) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isStarted = lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    LaunchedEffect(selectedSpeed, isStarted) {
        if (!isStarted) return@LaunchedEffect
        val selectedMotion = LauncherMotionConfig(selectedSpeed)
        val refMotion = LauncherMotionConfig(referenceSpeed)
        while (true) {
            // Animate open simultaneously
            val openSelected = launch {
                if (selectedMotion.isOff) {
                    selectedProgress.snapTo(1f)
                } else {
                    selectedProgress.animateTo(1f, animationSpec = selectedMotion.drawerOpenSpring())
                }
            }
            val openRef = launch {
                if (refMotion.isOff) {
                    referenceProgress.snapTo(1f)
                } else {
                    referenceProgress.animateTo(1f, animationSpec = refMotion.drawerOpenSpring())
                }
            }
            openSelected.join()
            openRef.join()
            delay(850L)

            // Animate close simultaneously
            val closeSelected = launch {
                if (selectedMotion.isOff) {
                    selectedProgress.snapTo(0f)
                } else {
                    selectedProgress.animateTo(0f, animationSpec = selectedMotion.drawerCloseSpring())
                }
            }
            val closeRef = launch {
                if (refMotion.isOff) {
                    referenceProgress.snapTo(0f)
                } else {
                    referenceProgress.animateTo(0f, animationSpec = refMotion.drawerCloseSpring())
                }
            }
            closeSelected.join()
            closeRef.join()
            delay(750L)
        }
    }

    FeatureVisualPreviewCard(
        modifier = modifier,
        caption = "Comparing ${selectedSpeed.displayName} against ${referenceSpeed.displayName}"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MotionMiniPhone(
                    progressProvider = { selectedProgress.value },
                    highlighted = true,
                    accentColor = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = selectedSpeed.displayName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MotionMiniPhone(
                    progressProvider = { referenceProgress.value },
                    highlighted = false,
                    accentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = referenceSpeed.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MotionMiniPhone(
    progressProvider: () -> Float,
    highlighted: Boolean,
    accentColor: Color
) {
    MiniPhoneWireframe(
        width = 122.dp,
        height = 178.dp,
        highlightedBorder = highlighted
    ) {
        // Home icons fade/scale subtly inside graphicsLayer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 12.dp)
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    val s = 1f - 0.08f * p
                    scaleX = s
                    scaleY = s
                    alpha = (1f - p * 0.9f).coerceIn(0f, 1f)
                },
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.85f))
                )
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.50f))
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.42f))
                            )
                        }
                    }
                }
            }
        }

        // Animated mini drawer sheet rising smoothly
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 10.dp)
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    translationY = (1f - p) * size.height
                    alpha = (p * 1.4f).coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f))
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accentColor.copy(alpha = 0.7f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            )
            repeat(3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.72f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Live mini-phone wireframe reflecting App Drawer opacity, blur, and Stay in Drawer state.
 */
@Composable
fun AppDrawerPreviewWireframe(
    blurEnabled: Boolean,
    blurRadiusPx: Int,
    sheetOpacity: Float,
    stayInDrawer: Boolean,
    modifier: Modifier = Modifier
) {
    val clampedOpacity = sheetOpacity.coerceIn(0f, 1f)
    val previewBlurDp = if (blurEnabled) (blurRadiusPx / 10f).dp else 0.dp
    val lowContrast = clampedOpacity < LauncherPreferencesDataStore.LOW_OPACITY_CONTRAST_THRESHOLD

    FeatureVisualPreviewCard(
        modifier = modifier,
        caption = "Opacity ${(clampedOpacity * 100f).roundToInt()}% • " +
            (if (blurEnabled) "Blur ${blurRadiusPx} px" else "Blur Off") +
            " • " +
            (if (stayInDrawer) "Stays open after closing apps" else "Returns to Home")
    ) {
        MiniPhoneWireframe(width = 210.dp, height = 178.dp) {
            // Simulated Home screen wallpaper behind the frosted drawer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .blur(previewBlurDp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .offset(x = (-10).dp, y = 10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF4081).copy(alpha = 0.58f))
                )
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 18.dp, y = (-8).dp)
                        .clip(CircleShape)
                        .background(Color(0xFF40C4FF).copy(alpha = 0.62f))
                )
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .align(Alignment.BottomCenter)
                        .offset(y = 14.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFD740).copy(alpha = 0.62f))
                )
            }

            // Frosted App Drawer sheet reflecting live opacity & label contrast
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = clampedOpacity))
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (lowContrast) Color.White.copy(alpha = 0.75f)
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                )
                Spacer(modifier = Modifier.height(7.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Search apps",
                        fontSize = 8.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (stayInDrawer) "Stay" else "Home",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val labelColor = if (lowContrast) Color.White else MaterialTheme.colorScheme.onSurface
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        "Phone" to Color(0xFF34A853),
                        "Maps" to Color(0xFF4285F4),
                        "Photos" to Color(0xFFFBBC05),
                        "Mail" to Color(0xFFEA4335)
                    ).forEach { (name, tint) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(tint)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = name,
                                fontSize = 7.5.sp,
                                color = labelColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live mini Home-screen preview showing sample At a Glance text and app icon labels rendered in
 * the currently selected font (built-in or custom .ttf / .otf) and grid layout.
 */
@Composable
fun FontsAndGridPreviewWireframe(
    fontKey: String,
    customFonts: List<CustomFontEntry>,
    gridColumns: Int,
    hideLabels: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewFontFamily = remember(fontKey, customFonts) {
        resolveLauncherFontFamily(context, fontKey, customFonts)
    }
    val fontDisplayName = remember(fontKey, customFonts) {
        resolveFontDisplayName(fontKey, customFonts)
    }
    val cols = gridColumns.coerceIn(4, 5)
    val sampleLabels = listOf("Maps", "Clock", "Music", "Drive", "Notes")
    val sampleColors = listOf(
        Color(0xFF4285F4),
        Color(0xFF34A853),
        Color(0xFFEA4335),
        Color(0xFFFBBC05),
        Color(0xFF8E24AA)
    )

    FeatureVisualPreviewCard(
        modifier = modifier,
        caption = "$fontDisplayName • $cols-column Home grid"
    ) {
        MiniPhoneWireframe(width = 212.dp, height = 166.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Good morning",
                        fontFamily = previewFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = "Wed, Dec 30 • 10:42 AM",
                        fontFamily = previewFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (i in 0 until cols) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(34.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (cols >= 5) 20.dp else 23.dp)
                                        .clip(CircleShape)
                                        .background(sampleColors[i % sampleColors.size])
                                )
                                if (!hideLabels) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = sampleLabels[i % sampleLabels.size],
                                        fontFamily = previewFontFamily,
                                        fontSize = 7.5.sp,
                                        color = Color.White.copy(alpha = 0.92f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.88f))
                    )
                }
            }
        }
    }
}

/**
 * Minimal animated phone wireframe illustrating swipe-up (App Drawer), swipe-down
 * (Notifications / Search), and double-tap gesture behavior.
 */
@Composable
fun GesturesPreviewWireframe(
    swipeDown: SwipeDownGesture,
    doubleTap: DoubleTapGesture,
    modifier: Modifier = Modifier
) {
    val motion = LocalLauncherMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isStarted = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val pulse = if (!motion.isOff && isStarted) {
        val transition = rememberInfiniteTransition(label = "gestureHint")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gesturePhase"
        )
        value
    } else {
        0.5f
    }
    val accent = MaterialTheme.colorScheme.primary

    FeatureVisualPreviewCard(
        modifier = modifier,
        caption = "Swipe up: App Drawer • Down: ${swipeDown.displayName} • 2× Tap: ${doubleTap.displayName}"
    ) {
        MiniPhoneWireframe(width = 168.dp, height = 180.dp) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f

                // Swipe-down indicator (top)
                val downStart = size.height * 0.16f
                val downEnd = size.height * 0.36f
                val downDotY = downStart + (downEnd - downStart) * pulse
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(cx, downStart),
                    end = Offset(cx, downEnd),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = if (swipeDown == SwipeDownGesture.NONE) {
                        Color.White.copy(alpha = 0.25f)
                    } else {
                        accent
                    },
                    radius = 5.5f,
                    center = Offset(cx, downDotY)
                )

                // Double-tap ripple rings (center)
                val cy = size.height * 0.54f
                val ringRadius = 10f + 18f * pulse
                val ringAlpha = (1f - pulse).coerceIn(0f, 1f)
                drawCircle(
                    color = if (doubleTap == DoubleTapGesture.NONE) {
                        Color.White.copy(alpha = 0.20f)
                    } else {
                        Color.White.copy(alpha = 0.72f * ringAlpha)
                    },
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 5f,
                    center = Offset(cx, cy)
                )

                // Swipe-up indicator (bottom -> App Drawer)
                val upStart = size.height * 0.86f
                val upEnd = size.height * 0.68f
                val upDotY = upStart + (upEnd - upStart) * pulse
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(cx, upStart),
                    end = Offset(cx, upEnd),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = Color(0xFF81C784),
                    radius = 5.5f,
                    center = Offset(cx, upDotY)
                )
            }
        }
    }
}

/**
 * Clean vector diagram illustrating Home layout + settings packing into a portable local JSON file.
 */
@Composable
fun BackupRestorePreviewWireframe(
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant

    FeatureVisualPreviewCard(
        modifier = modifier,
        caption = "Home layout, folders, Dock & settings packed into a single local JSON file"
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
        ) {
            val midY = size.height / 2f
            val cardW = 68.dp.toPx()
            val cardH = 78.dp.toPx()
            val leftX = size.width * 0.24f - cardW / 2f
            val rightX = size.width * 0.76f - cardW / 2f
            val topY = midY - cardH / 2f

            // Left: mini phone home layout card
            drawRoundRect(
                color = primary.copy(alpha = 0.16f),
                topLeft = Offset(leftX, topY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            drawRoundRect(
                color = primary.copy(alpha = 0.75f),
                topLeft = Offset(leftX, topY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )
            // Mini grid dots inside phone
            val dotR = 4.dp.toPx()
            for (r in 0..1) {
                for (c in 0..2) {
                    drawCircle(
                        color = primary.copy(alpha = 0.85f),
                        radius = dotR,
                        center = Offset(
                            leftX + 18.dp.toPx() + c * 16.dp.toPx(),
                            topY + 26.dp.toPx() + r * 18.dp.toPx()
                        )
                    )
                }
            }
            drawRoundRect(
                color = primary.copy(alpha = 0.55f),
                topLeft = Offset(leftX + 12.dp.toPx(), topY + cardH - 16.dp.toPx()),
                size = Size(cardW - 24.dp.toPx(), 6.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )

            // Center arrow
            val arrowStartX = leftX + cardW + 14.dp.toPx()
            val arrowEndX = rightX - 14.dp.toPx()
            drawLine(
                color = outline,
                start = Offset(arrowStartX, midY),
                end = Offset(arrowEndX, midY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            val headPath = Path().apply {
                moveTo(arrowEndX - 8.dp.toPx(), midY - 6.dp.toPx())
                lineTo(arrowEndX, midY)
                lineTo(arrowEndX - 8.dp.toPx(), midY + 6.dp.toPx())
            }
            drawPath(headPath, color = outline, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

            // Right: portable JSON file card
            drawRoundRect(
                color = secondary.copy(alpha = 0.16f),
                topLeft = Offset(rightX, topY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            drawRoundRect(
                color = secondary.copy(alpha = 0.8f),
                topLeft = Offset(rightX, topY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )
            // Lines representing JSON properties
            val lineStart = rightX + 14.dp.toPx()
            val lineWidths = listOf(40.dp.toPx(), 30.dp.toPx(), 36.dp.toPx())
            lineWidths.forEachIndexed { idx, w ->
                val y = topY + 24.dp.toPx() + idx * 12.dp.toPx()
                drawLine(
                    color = secondary.copy(alpha = 0.8f),
                    start = Offset(lineStart, y),
                    end = Offset(lineStart + w, y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
