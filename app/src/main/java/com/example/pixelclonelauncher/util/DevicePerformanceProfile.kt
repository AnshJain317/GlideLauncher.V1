package com.example.pixelclonelauncher.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import java.util.Locale

/**
 * User-selectable visual effects / GPU performance mode.
 */
enum class VisualEffectsMode(
    val storageValue: String,
    val displayName: String,
    val subtitle: String
) {
    AUTO("auto", "Auto", "Adapts blur and icon warming to your device GPU & RAM (recommended)"),
    FULL("full", "Full", "Always enable real-time blur when supported by Android"),
    LITE("lite", "Lite", "Disable real-time blur for maximum smoothness on 60Hz/90Hz mid-range devices");

    companion object {
        fun fromStorageValue(value: String?): VisualEffectsMode =
            entries.firstOrNull { it.storageValue == value } ?: AUTO
    }
}

enum class PerformanceTier(val displayName: String) {
    LITE("Lite"),
    BALANCED("Balanced"),
    HIGH("High")
}

@Immutable
data class DevicePerformanceProfile(
    val tier: PerformanceTier,
    val blurAllowed: Boolean,
    val isLowRamDevice: Boolean,
    val memoryClassMb: Int,
    val isPowerSaveMode: Boolean,
    val isCrossWindowBlurSupported: Boolean,
    val socHint: String,
    val maxPrewarmConcurrency: Int,
    val reason: String
)

/**
 * Detects device GPU / RAM / OS capabilities so mid-range SoCs (e.g., Helio G80/G88 + Mali-G52 MC2
 * on Galaxy M32 & Redmi 10 Prime) stay under the 11.1 ms (90Hz) / 16.67 ms (60Hz) frame budget.
 */
object DevicePerformanceDetector {

    private val midRangeBudgetSocTokens = listOf(
        "mt6768", "mt6769", "helio g80", "helio g85", "helio g88", "helio g90",
        "helio g35", "helio g37", "helio p", "g52", "mali-g52",
        "sm6115", "sdm4", "sm4250", "sm4350", "unisoc", "t606", "t610", "t612", "t616",
        "exynos850", "exynos 850"
    )

    fun evaluate(
        context: Context,
        mode: VisualEffectsMode = VisualEffectsMode.AUTO
    ): DevicePerformanceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

        val isLowRam = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
        val memoryClassMb = runCatching { am?.memoryClass ?: 192 }.getOrDefault(192)
        val isPowerSave = runCatching { pm?.isPowerSaveMode ?: false }.getOrDefault(false)
        val systemBlurSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { wm?.isCrossWindowBlurEnabled ?: false }.getOrDefault(false)
        } else {
            false
        }
        val socModel = buildSocHint()
        val refreshHz = runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display
            } else {
                @Suppress("DEPRECATION")
                wm?.defaultDisplay
            }
            display?.refreshRate ?: 60f
        }.getOrDefault(60f)

        return classify(
            mode = mode,
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = isLowRam,
            memoryClassMb = memoryClassMb,
            isPowerSaveMode = isPowerSave,
            isCrossWindowBlurSupported = systemBlurSupported,
            socHint = socModel,
            displayRefreshRateHz = refreshHz
        )
    }

    /**
     * Pure JVM-testable classifier.
     */
    fun classify(
        mode: VisualEffectsMode,
        sdkInt: Int,
        isLowRamDevice: Boolean,
        memoryClassMb: Int,
        isPowerSaveMode: Boolean,
        isCrossWindowBlurSupported: Boolean,
        socHint: String,
        displayRefreshRateHz: Float
    ): DevicePerformanceProfile {
        val lowerSoc = socHint.lowercase(Locale.ROOT)
        val isMidRangeBudgetSoc = midRangeBudgetSocTokens.any { lowerSoc.contains(it) }
        val isHighRefresh = displayRefreshRateHz >= 80f

        val hardwareTier = when {
            isLowRamDevice || memoryClassMb <= 160 -> PerformanceTier.LITE
            isMidRangeBudgetSoc -> PerformanceTier.LITE
            memoryClassMb <= 256 && isHighRefresh -> PerformanceTier.BALANCED
            !isCrossWindowBlurSupported || sdkInt < Build.VERSION_CODES.S -> PerformanceTier.BALANCED
            else -> PerformanceTier.HIGH
        }

        val (blurAllowed, reason) = when {
            sdkInt < Build.VERSION_CODES.S -> false to "Android < 12 (blur unavailable)"
            !isCrossWindowBlurSupported -> false to "System cross-window blur disabled"
            isPowerSaveMode -> false to "Battery Saver active"
            mode == VisualEffectsMode.LITE -> false to "Lite visual mode selected"
            mode == VisualEffectsMode.FULL -> true to "Full visual mode selected"
            hardwareTier == PerformanceTier.LITE -> false to "Auto Lite for smooth GPU frame pacing"
            else -> true to "Auto Full (${hardwareTier.displayName} tier)"
        }

        val prewarmConcurrency = when {
            isLowRamDevice || hardwareTier == PerformanceTier.LITE -> 2
            else -> 3
        }

        return DevicePerformanceProfile(
            tier = hardwareTier,
            blurAllowed = blurAllowed,
            isLowRamDevice = isLowRamDevice,
            memoryClassMb = memoryClassMb,
            isPowerSaveMode = isPowerSaveMode,
            isCrossWindowBlurSupported = isCrossWindowBlurSupported,
            socHint = socHint,
            maxPrewarmConcurrency = prewarmConcurrency,
            reason = reason
        )
    }

    private fun buildSocHint(): String {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { Build.SOC_MODEL }.getOrNull().orEmpty()
        } else {
            ""
        }
        return listOf(soc, Build.HARDWARE.orEmpty(), Build.BOARD.orEmpty())
            .filter { it.isNotBlank() && it != Build.UNKNOWN }
            .joinToString(" ")
    }
}
