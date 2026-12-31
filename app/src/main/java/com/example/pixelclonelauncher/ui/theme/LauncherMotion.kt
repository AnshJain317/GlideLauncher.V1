package com.example.pixelclonelauncher.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.util.RefreshRateTier
import kotlin.math.roundToInt

/**
 * Centralized Pixel Launcher-inspired motion configuration driven by [AnimationSpeed] AND
 * the live display [RefreshRateTier] (`STANDARD_60`, `HIGH_90`, `ULTRA_120_PLUS`).
 *
 * All physics springs use frame-delta `Choreographer`-backed Compose `Animatable` physics
 * with zero hardcoded 60fps assumptions.
 *
 * - [AnimationSpeed.SNAPPY_05X] (default): crisp ~150–220ms effective settle time with high stiffness.
 * - [AnimationSpeed.SMOOTH_10X]: natural, relaxed Material 3 Expressive springs.
 * - [AnimationSpeed.OFF]: instant state snaps with zero animation delay.
 */
@Immutable
data class LauncherMotionConfig(
    val speed: AnimationSpeed = AnimationSpeed.SNAPPY_05X,
    val refreshRateTier: RefreshRateTier = RefreshRateTier.STANDARD_60
) {
    val isOff: Boolean get() = speed == AnimationSpeed.OFF

    private val stiffnessMultiplier: Float
        get() = when (refreshRateTier) {
            RefreshRateTier.STANDARD_60 -> 1.0f
            RefreshRateTier.HIGH_90 -> 1.06f
            RefreshRateTier.ULTRA_120_PLUS -> 1.12f
        }

    private val dampingOffset: Float
        get() = when (refreshRateTier) {
            RefreshRateTier.STANDARD_60 -> 0.0f
            RefreshRateTier.HIGH_90 -> -0.01f
            RefreshRateTier.ULTRA_120_PLUS -> -0.02f
        }

    private fun tunedSpring(baseDamping: Float, baseStiffness: Float): FiniteAnimationSpec<Float> =
        spring(
            dampingRatio = (baseDamping + dampingOffset).coerceIn(0.6f, 0.98f),
            stiffness = baseStiffness * stiffnessMultiplier
        )

    fun durationMs(baseMs: Int): Int = when (speed) {
        AnimationSpeed.SNAPPY_05X -> (baseMs * 0.55f).roundToInt().coerceAtLeast(60)
        AnimationSpeed.SMOOTH_10X -> baseMs.coerceAtLeast(80)
        AnimationSpeed.OFF -> 0
    }

    fun drawerOpenSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.88f, 620f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.86f, 340f)
        AnimationSpeed.OFF -> snap()
    }

    fun drawerCloseSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.88f, 620f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.86f, 340f)
        AnimationSpeed.OFF -> snap()
    }

    fun pressSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.88f, 620f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.86f, 340f)
        AnimationSpeed.OFF -> snap()
    }

    fun folderOpenSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.82f, 880f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.82f, 460f)
        AnimationSpeed.OFF -> snap()
    }

    fun popupEnterSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.82f, 900f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.84f, 460f)
        AnimationSpeed.OFF -> snap()
    }

    fun popupExitSpec(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tween(durationMillis = 75)
        AnimationSpeed.SMOOTH_10X -> tween(durationMillis = 130)
        AnimationSpeed.OFF -> snap()
    }

    fun pagerSettleSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.90f, 780f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.90f, 440f)
        AnimationSpeed.OFF -> snap()
    }

    fun cardSwapDurationMs(): Int = when (speed) {
        AnimationSpeed.SNAPPY_05X -> 160
        AnimationSpeed.SMOOTH_10X -> 280
        AnimationSpeed.OFF -> 0
    }

    fun <T> shortFadeSpec(baseMs: Int = 180): FiniteAnimationSpec<T> = when (speed) {
        AnimationSpeed.OFF -> snap()
        else -> tween(durationMillis = durationMs(baseMs))
    }

    fun popInSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tunedSpring(0.70f, 720f)
        AnimationSpeed.SMOOTH_10X -> tunedSpring(0.66f, 420f)
        AnimationSpeed.OFF -> snap()
    }

    fun settingsTransitionDurationMs(): Int = when (speed) {
        AnimationSpeed.SNAPPY_05X -> 150
        AnimationSpeed.SMOOTH_10X -> 240
        AnimationSpeed.OFF -> 0
    }
}

val LocalLauncherMotion = staticCompositionLocalOf { LauncherMotionConfig() }
