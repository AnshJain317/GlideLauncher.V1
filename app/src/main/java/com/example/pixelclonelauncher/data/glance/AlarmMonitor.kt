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
        fun openAlarms(context: Context, alarm: AlarmGlanceState?) {
            val sent = runCatching {
                val pending = alarm?.showIntent ?: return@runCatching false
                pending.send()
                true
            }.getOrDefault(false)
            if (sent) return

            val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(showAlarms) }.isSuccess) return

            val deskClock = context.packageManager.getLaunchIntentForPackage("com.google.android.deskclock")
                ?: context.packageManager.getLaunchIntentForPackage("com.android.deskclock")
            if (deskClock != null) {
                deskClock.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(deskClock) }
            }
        }
    }
}
