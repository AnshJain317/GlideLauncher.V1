package com.example.pixelclonelauncher.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.View
import android.view.Window
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

enum class RefreshRateTier(val label: String) {
    STANDARD_60("60 Hz"),
    HIGH_90("90 Hz"),
    ULTRA_120_PLUS("120+ Hz")
}

@Immutable
data class DisplayRefreshProfile(
    val currentRefreshRateHz: Float = 60f,
    val peakSupportedHz: Float = 60f,
    val tier: RefreshRateTier = RefreshRateTier.STANDARD_60,
    val isPowerSaveMode: Boolean = false
) {
    val displayHzLabel: String
        get() = "${currentRefreshRateHz.roundToInt()} Hz"
}

/**
 * Lifecycle-aware adaptive refresh rate controller detecting 60Hz / 90Hz / 120Hz+ displays
 * via [DisplayManager.DisplayListener] and requesting native peak refresh rate cleanly
 * when Battery Saver is off and animations are enabled.
 */
class RefreshRateController(context: Context) {
    private val appContext = context.applicationContext
    private val displayManager =
        appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val powerManager =
        appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val handler = Handler(Looper.getMainLooper())

    private val _profile = MutableStateFlow(readCurrentProfile())
    val profile: StateFlow<DisplayRefreshProfile> = _profile.asStateFlow()

    private var started = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refresh()
        override fun onDisplayRemoved(displayId: Int) = refresh()
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                refresh()
            }
        }
    }

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh()
        }
    }

    fun start() {
        if (started) return
        started = true
        refresh()
        runCatching {
            displayManager?.registerDisplayListener(displayListener, handler)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        runCatching { appContext.unregisterReceiver(powerSaveReceiver) }
    }

    fun refresh() {
        _profile.value = readCurrentProfile()
    }

    private fun readCurrentProfile(): DisplayRefreshProfile {
        val display = runCatching {
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
        val currentHz = runCatching { display?.refreshRate ?: 60f }.getOrDefault(60f)
        val peakHz = runCatching {
            display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: currentHz
        }.getOrDefault(currentHz).coerceAtLeast(currentHz)
        val powerSave = runCatching { powerManager?.isPowerSaveMode ?: false }.getOrDefault(false)
        return DisplayRefreshProfile(
            currentRefreshRateHz = currentHz,
            peakSupportedHz = peakHz,
            tier = classifyTier(peakHz.coerceAtLeast(currentHz)),
            isPowerSaveMode = powerSave
        )
    }

    companion object {
        /**
         * Pure JVM-testable refresh rate tier classifier.
         */
        fun classifyTier(refreshRateHz: Float): RefreshRateTier = when {
            refreshRateHz >= 110f -> RefreshRateTier.ULTRA_120_PLUS
            refreshRateHz >= 80f -> RefreshRateTier.HIGH_90
            else -> RefreshRateTier.STANDARD_60
        }

        /**
         * Pure JVM-testable preferred refresh rate selector (`0f` resets to system default).
         */
        fun computePreferredRefreshRate(
            profile: DisplayRefreshProfile,
            animationSpeed: AnimationSpeed
        ): Float {
            if (profile.isPowerSaveMode || animationSpeed == AnimationSpeed.OFF) return 0f
            return if (profile.peakSupportedHz > 60.5f) profile.peakSupportedHz else 0f
        }

        fun applyPreferredRefreshRate(
            window: Window,
            profile: DisplayRefreshProfile,
            animationSpeed: AnimationSpeed
        ) {
            val target = computePreferredRefreshRate(profile, animationSpeed)
            val attrs = window.attributes
            if (attrs.preferredRefreshRate != target) {
                attrs.preferredRefreshRate = target
                window.attributes = attrs
            }
        }

        /**
         * API 35+ frame-rate category hint applied only during active gestures/scrolls.
         */
        fun trySetFrameRateCategoryHigh(view: View, active: Boolean) {
            if (Build.VERSION.SDK_INT >= 35) {
                runCatching {
                    val category = if (active) {
                        View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                    } else {
                        View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE
                    }
                    view.requestedFrameRate = category
                }
            }
        }
    }
}
