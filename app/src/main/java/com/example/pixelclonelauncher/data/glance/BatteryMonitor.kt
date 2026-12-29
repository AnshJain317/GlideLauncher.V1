package com.example.pixelclonelauncher.data.glance

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Monitors battery level, charging state, fully charged state, and charge time remaining
 * via ACTION_BATTERY_CHANGED + BatteryManager.computeChargeTimeRemaining().
 */
class BatteryMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private var receiver: BroadcastReceiver? = null

    fun start() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent != null) publishFromIntent(intent)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = ContextCompat.registerReceiver(
            appContext,
            r,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (sticky != null) {
            publishFromIntent(sticky)
        }
        receiver = r
    }

    fun stop() {
        receiver?.let { r ->
            runCatching { appContext.unregisterReceiver(r) }
        }
        receiver = null
    }

    /**
     * Re-queries BatteryManager.computeChargeTimeRemaining() while charging so the ETA readout
     * ticks down live between ACTION_BATTERY_CHANGED percentage broadcasts.
     */
    fun refreshChargeTime() {
        val current = GlanceLiveBridge.batteryState.value
        if (!current.isCharging) return
        val raw = runCatching { batteryManager?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
        val normalized = if (raw > 0L) raw else -1L
        if (normalized != current.chargeTimeRemainingMillis) {
            GlanceLiveBridge.updateBatteryState(
                current.copy(chargeTimeRemainingMillis = normalized)
            )
        }
    }

    private fun publishFromIntent(intent: Intent) {
        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = if (rawLevel >= 0) ((rawLevel * 100f) / scale).toInt().coerceIn(0, 100) else 100

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isPlugged = plugged != 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL

        val rawChargeTime = if (isCharging) {
            runCatching { batteryManager?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
        } else {
            -1L
        }
        val normalizedChargeTime = if (rawChargeTime > 0L) rawChargeTime else -1L

        GlanceLiveBridge.updateBatteryState(
            BatteryGlanceState(
                level = level,
                isCharging = isCharging,
                isPlugged = isPlugged,
                isFull = isFull,
                chargeTimeRemainingMillis = normalizedChargeTime
            )
        )
    }

    companion object {
        fun openBatterySettings(context: Context) {
            val powerUsage = Intent(Intent.ACTION_POWER_USAGE_SUMMARY).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(powerUsage) }.isSuccess) return
            val fallback = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(fallback) }.isSuccess) return
            val settingsFallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsFallback) }
        }
    }
}
