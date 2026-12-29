package com.example.pixelclonelauncher.data.glance

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.AlarmClock
import androidx.core.content.ContextCompat

/**
 * Tracks the next scheduled alarm clock using AlarmManager.getNextAlarmClock() and
 * ACTION_NEXT_ALARM_CLOCK_CHANGED (no special permission required).
 */
class AlarmMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    private var receiver: BroadcastReceiver? = null
    private var currentWindowHours: Int = 24

    fun start(windowHours: Int) {
        currentWindowHours = windowHours
        refresh(windowHours)
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                refresh(currentWindowHours)
            }
        }
        val filter = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        ContextCompat.registerReceiver(
            appContext,
            r,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiver = r
    }

    fun stop() {
        receiver?.let { r ->
            runCatching { appContext.unregisterReceiver(r) }
        }
        receiver = null
    }

    fun refresh(windowHours: Int = currentWindowHours) {
        currentWindowHours = windowHours
        val next = runCatching { alarmManager?.nextAlarmClock }.getOrNull()
        if (next == null) {
            GlanceLiveBridge.updateNextAlarm(null)
            return
        }
        val now = System.currentTimeMillis()
        val trigger = next.triggerTime
        if (trigger <= now) {
            GlanceLiveBridge.updateNextAlarm(null)
            return
        }
        if (windowHours > 0 && trigger - now > windowHours * 3_600_000L) {
            GlanceLiveBridge.updateNextAlarm(null)
            return
        }
        GlanceLiveBridge.updateNextAlarm(
            AlarmGlanceState(
                triggerTimeMillis = trigger,
                showIntent = next.showIntent,
                isDemo = false
            )
        )
    }

    companion object {
        private val CLOCK_PACKAGES = listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock"
        )

        fun openAlarms(context: Context, alarm: AlarmGlanceState?) {
            val pending = alarm?.showIntent
            GlanceIntentLauncher.sendPendingIntentSafely(context, pending) {
                val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS)
                if (GlanceIntentLauncher.launchPackageOrIntent(context, showAlarms)) {
                    return@sendPendingIntentSafely
                }
                val creatorPkg = runCatching { pending?.creatorPackage }.getOrNull()
                if (!creatorPkg.isNullOrBlank() &&
                    GlanceIntentLauncher.launchPackageOrIntent(context, null, creatorPkg)
                ) {
                    return@sendPendingIntentSafely
                }
                for (pkg in CLOCK_PACKAGES) {
                    if (GlanceIntentLauncher.launchPackageOrIntent(context, null, pkg)) {
                        return@sendPendingIntentSafely
                    }
                }
            }
        }
    }
}
