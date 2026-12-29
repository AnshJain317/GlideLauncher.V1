package com.example.pixelclonelauncher.data.glance

import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.LauncherSettings
import java.time.LocalDate
import java.time.LocalTime

/**
 * Manages daily Hydration tracking, active/quiet hours, midnight date rollover,
 * snoozing, and overdue computation backed by LauncherPreferencesDataStore.
 */
class HydrationManager(
    private val preferencesDataStore: LauncherPreferencesDataStore
) {
    fun todayKey(): String = LocalDate.now().toString()

    suspend fun checkDateRollover() {
        preferencesDataStore.checkHydrationDateRollover(todayKey())
    }

    suspend fun logGlass() {
        preferencesDataStore.logHydrationGlass(
            todayDate = todayKey(),
            nowMillis = System.currentTimeMillis()
        )
    }

    suspend fun snooze15Min() {
        val snoozeUntil = System.currentTimeMillis() + 15 * 60_000L
        preferencesDataStore.snoozeHydration(todayKey(), snoozeUntil)
    }

    suspend fun undoGlass() {
        preferencesDataStore.undoHydrationGlass(todayKey())
    }

    suspend fun resetToday() {
        preferencesDataStore.resetHydrationToday(todayKey())
    }

    companion object {
        fun computeState(
            settings: LauncherSettings,
            nowMillis: Long = System.currentTimeMillis(),
            todayDate: String = LocalDate.now().toString(),
            currentHour: Int = LocalTime.now().hour
        ): HydrationGlanceState {
            val consumed = if (settings.hydrationLastResetDate == todayDate) {
                settings.hydrationTodayConsumedMl
            } else {
                0
            }
            val goal = settings.hydrationDailyGoalMl.coerceAtLeast(1000)
            val isGoalMet = consumed >= goal
            val isSnoozed = nowMillis < settings.hydrationSnoozeUntilMillis

            val inActiveHours = if (settings.hydrationStartHour <= settings.hydrationEndHour) {
                currentHour in settings.hydrationStartHour..settings.hydrationEndHour
            } else {
                currentHour >= settings.hydrationStartHour || currentHour <= settings.hydrationEndHour
            }

            val intervalMs = settings.hydrationIntervalMinutes.coerceAtLeast(15) * 60_000L
            val lastDrink = if (settings.hydrationLastResetDate == todayDate) {
                settings.hydrationLastDrinkMillis
            } else {
                0L
            }
            val anchorMillis = if (settings.hydrationLastResetDate == todayDate) {
                settings.hydrationAnchorMillis
            } else {
                0L
            }
            // Wait a full interval from first activation/anchor on fresh install so Date & Weather
            // or Greeting naturally leads on first boot instead of an immediate urgent alert.
            val referenceMillis = when {
                lastDrink > 0L -> lastDrink
                anchorMillis > 0L -> anchorMillis
                else -> 0L
            }
            val intervalElapsed = referenceMillis > 0L && (nowMillis - referenceMillis) >= intervalMs

            val isDue = settings.hydrationEnabled &&
                inActiveHours &&
                !isGoalMet &&
                !isSnoozed &&
                intervalElapsed

            return HydrationGlanceState(
                consumedMl = consumed,
                goalMl = goal,
                glassSizeMl = settings.hydrationGlassSizeMl,
                isDue = isDue,
                isSnoozed = isSnoozed,
                isGoalMet = isGoalMet
            )
        }
    }
}
