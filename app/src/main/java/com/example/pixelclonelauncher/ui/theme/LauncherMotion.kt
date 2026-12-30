package com.example.pixelclonelauncher.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import kotlin.math.roundToInt

/**
 * Centralized Pixel Launcher-inspired motion configuration driven by [AnimationSpeed].
 *
 * - [AnimationSpeed.SNAPPY_05X] (default): crisp ~150–220ms effective settle time with high stiffness.
 * - [AnimationSpeed.SMOOTH_10X]: natural, relaxed Material 3 Expressive springs.
 * - [AnimationSpeed.OFF]: instant state snaps with zero animation delay.
 */
@Immutable
data class LauncherMotionConfig(
    val speed: AnimationSpeed = AnimationSpeed.SNAPPY_05X
) {
    val isOff: Boolean get() = speed == AnimationSpeed.OFF

    fun durationMs(baseMs: Int): Int = when (speed) {
        AnimationSpeed.SNAPPY_05X -> (baseMs * 0.55f).roundToInt().coerceAtLeast(60)
        AnimationSpeed.SMOOTH_10X -> baseMs.coerceAtLeast(80)
        AnimationSpeed.OFF -> 0
    }

    fun drawerOpenSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.85f, stiffness = 750f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.86f, stiffness = 420f)
        AnimationSpeed.OFF -> snap()
    }

    fun drawerCloseSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.88f, stiffness = 820f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.88f, stiffness = 480f)
        AnimationSpeed.OFF -> snap()
    }

    fun pressSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.72f, stiffness = 1200f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.78f, stiffness = 700f)
        AnimationSpeed.OFF -> snap()
    }

    fun folderOpenSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.82f, stiffness = 880f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.82f, stiffness = 460f)
        AnimationSpeed.OFF -> snap()
    }

    fun popupEnterSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.82f, stiffness = 900f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.84f, stiffness = 460f)
        AnimationSpeed.OFF -> snap()
    }

    fun popupExitSpec(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> tween(durationMillis = 75)
        AnimationSpeed.SMOOTH_10X -> tween(durationMillis = 130)
        AnimationSpeed.OFF -> snap()
    }

    fun pagerSettleSpring(): FiniteAnimationSpec<Float> = when (speed) {
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.90f, stiffness = 780f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.90f, stiffness = 440f)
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
        AnimationSpeed.SNAPPY_05X -> spring(dampingRatio = 0.70f, stiffness = 720f)
        AnimationSpeed.SMOOTH_10X -> spring(dampingRatio = 0.66f, stiffness = 420f)
        AnimationSpeed.OFF -> snap()
    }

    fun settingsTransitionDurationMs(): Int = when (speed) {
        AnimationSpeed.SNAPPY_05X -> 150
        AnimationSpeed.SMOOTH_10X -> 240
        AnimationSpeed.OFF -> 0
    }
}

val LocalLauncherMotion = staticCompositionLocalOf { LauncherMotionConfig() }
