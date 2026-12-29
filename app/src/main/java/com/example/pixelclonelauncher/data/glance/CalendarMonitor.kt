package com.example.pixelclonelauncher.data.glance

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Monitors upcoming/ongoing calendar events via CalendarContract.Instances so recurring events
 * expand accurately. Properly converts UTC midnight all-day boundaries for non-UTC timezones.
 */
class CalendarMonitor(context: Context) {

    private val appContext = context.applicationContext
    private var observer: ContentObserver? = null
    private var onChangedCallback: (() -> Unit)? = null

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

    fun start(onChanged: () -> Unit) {
        onChangedCallback = onChanged
        if (!hasCalendarPermission()) {
            unregisterObserverOnly()
            return
        }
        if (observer != null) return
        runCatching {
            val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    onChangedCallback?.invoke()
                }
            }
            appContext.contentResolver.registerContentObserver(
                CalendarContract.Instances.CONTENT_URI,
                true,
                obs
            )
            observer = obs
        }
    }

    fun stop() {
        unregisterObserverOnly()
        onChangedCallback = null
    }

    private fun unregisterObserverOnly() {
        observer?.let { obs ->
            runCatching { appContext.contentResolver.unregisterContentObserver(obs) }
        }
        observer = null
    }

    suspend fun refreshNextEvent(lookaheadHours: Int) {
        if (!hasCalendarPermission()) {
            unregisterObserverOnly()
            GlanceLiveBridge.updateCalendarEvent(null)
            return
        }
        // Ensure ContentObserver is registered immediately if permission was just granted.
        if (observer == null && onChangedCallback != null) {
            start(onChangedCallback!!)
        }

        val event = withContext(Dispatchers.IO) {
            queryNextEvent(lookaheadHours)
        }
        GlanceLiveBridge.updateCalendarEvent(event)
    }

    private fun queryNextEvent(lookaheadHours: Int): CalendarGlanceState? {
        val now = System.currentTimeMillis()
        // Query a slightly wider lower bound to safely capture UTC-stored all-day events across timezones.
        val queryStart = now - 24 * 3_600_000L
        val endWindow = now + lookaheadHours.coerceAtLeast(1) * 3_600_000L
        val localToday = LocalDate.now()

        return runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, queryStart)
            ContentUris.appendId(builder, endWindow)

            val projection = arrayOf(
                CalendarContract.Instances._ID,
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.STATUS
            )
            val selection = "${CalendarContract.Instances.VISIBLE} = 1 AND " +
                "${CalendarContract.Instances.STATUS} != ${CalendarContract.Events.STATUS_CANCELED}"
            val sortOrder = "${CalendarContract.Instances.BEGIN} ASC"

            appContext.contentResolver.query(
                builder.build(),
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val eventIdCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val beginCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val locationCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)

                var fallbackAllDay: CalendarGlanceState? = null
                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(eventIdCol)
                    val title = cursor.getString(titleCol)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val begin = cursor.getLong(beginCol)
                    val end = cursor.getLong(endCol)
                    val isAllDay = cursor.getInt(allDayCol) == 1
                    val location = cursor.getString(locationCol)?.trim()?.takeIf { it.isNotEmpty() }

                    if (isAllDay) {
                        // Android stores all-day BEGIN/END at UTC midnight. Compare against UTC dates
                        // mapped to local today so IST/non-UTC zones never shift off by a day.
                        val startUtcDate = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                        val endUtcExclusiveDate = Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate()
                        val isTodayAllDay = !localToday.isBefore(startUtcDate) &&
                            localToday.isBefore(endUtcExclusiveDate)
                        if (isTodayAllDay && fallbackAllDay == null) {
                            fallbackAllDay = CalendarGlanceState(
                                eventId = eventId,
                                title = title,
                                startMillis = begin,
                                endMillis = end,
                                location = location,
                                isAllDay = true,
                                isOngoing = true
                            )
                        }
                        continue
                    }

                    // Timed event filtering against exact local window
                    if (end <= now || begin > endWindow) continue
                    val isOngoing = begin <= now && end > now

                    return CalendarGlanceState(
                        eventId = eventId,
                        title = title,
                        startMillis = begin,
                        endMillis = end,
                        location = location,
                        isAllDay = false,
                        isOngoing = isOngoing
                    )
                }
                fallbackAllDay
            }
        }.getOrNull()
    }

    companion object {
        fun openCalendarEvent(context: Context, eventId: Long) {
            if (eventId > 0L) {
                val eventIntent = Intent(
                    Intent.ACTION_VIEW,
                    ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
                )
                if (GlanceIntentLauncher.launchPackageOrIntent(context, eventIntent)) return
            }
            val selector = runCatching {
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            }.getOrNull()
            if (GlanceIntentLauncher.launchPackageOrIntent(context, selector)) return

            val fallback = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_CALENDAR)
            }
            GlanceIntentLauncher.launchPackageOrIntent(context, fallback)
        }
    }
}
