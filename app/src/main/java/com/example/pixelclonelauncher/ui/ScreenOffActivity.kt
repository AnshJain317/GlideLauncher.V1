package com.example.pixelclonelauncher.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.core.content.ContextCompat
import com.example.pixelclonelauncher.util.ScreenOffController

/**
 * Pure-black fullscreen activity implementing Banking-Safe Double-Tap-to-Turn-Screen-Off without
 * AccessibilityService. Temporarily lowers `SCREEN_OFF_TIMEOUT` so Android turns the screen off
 * naturally while keeping fingerprint/face unlock and BHIM / SBI YONO compatibility intact.
 *
 * Original timeout is restored on ALL exit paths:
 * - `ACTION_SCREEN_OFF` broadcast
 * - User tapping the black screen to cancel
 * - `onStop()` / `onDestroy()`
 * - Defensive check in `MainActivity.onResume()`
 */
class ScreenOffActivity : Activity() {

    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                ScreenOffController.restoreTimeoutIfNeeded(this@ScreenOffActivity)
                finishNoAnim()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val blackView = View(this).apply {
            setBackgroundColor(Color.BLACK)
            setOnClickListener {
                ScreenOffController.restoreTimeoutIfNeeded(this@ScreenOffActivity)
                finishNoAnim()
            }
        }
        setContentView(blackView)

        window.attributes = window.attributes.apply {
            screenBrightness = 0.01f
        }
        window.insetsController?.let { controller ->
            controller.hide(WindowInsets.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenOffReceiverRegistered = true

        val lowered = ScreenOffController.beginShortTimeout(this)
        if (!lowered) {
            finishNoAnim()
        }
    }

    override fun onStop() {
        ScreenOffController.restoreTimeoutIfNeeded(this)
        super.onStop()
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        ScreenOffController.restoreTimeoutIfNeeded(this)
        super.onDestroy()
    }

    private fun finishNoAnim() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
