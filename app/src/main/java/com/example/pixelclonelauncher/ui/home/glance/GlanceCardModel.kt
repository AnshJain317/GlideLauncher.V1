package com.example.pixelclonelauncher.ui.home.glance

import androidx.compose.runtime.Immutable
import com.example.pixelclonelauncher.data.glance.AlarmGlanceState
import com.example.pixelclonelauncher.data.glance.BatteryGlanceState
import com.example.pixelclonelauncher.data.glance.CalendarGlanceState
import com.example.pixelclonelauncher.data.glance.ClockTimerGlanceState
import com.example.pixelclonelauncher.data.glance.DeliveryBrand
import com.example.pixelclonelauncher.data.glance.DeliveryGlanceState
import com.example.pixelclonelauncher.data.glance.GlanceDemoState
import com.example.pixelclonelauncher.data.glance.HydrationGlanceState
import com.example.pixelclonelauncher.data.glance.HydrationManager
import com.example.pixelclonelauncher.data.glance.MapsNavigationGlanceState
import com.example.pixelclonelauncher.data.glance.MusicGlanceState
import com.example.pixelclonelauncher.data.glance.WeatherGlanceState
import com.example.pixelclonelauncher.data.local.LauncherSettings
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@Immutable
sealed interface GlanceCardModel {
    val stableKey: String

    /**
     * Unified resting primary card (ALWAYS index 0):
     * Greeting + Date + live Time + Weather (NO Hydration, NO Battery).
     */
    data class Primary(
        val showGreeting: Boolean,
        val userName: String,
        val showTime: Boolean,
        val weather: WeatherGlanceState?,
        val weatherEnabled: Boolean,
        val useFahrenheit: Boolean
    ) : GlanceCardModel {
        override val stableKey = "primary_glance"
    }

    /**
     * Dedicated Hydration card (strictly index 1 when hydration tracker is enabled).
     */
    data class Hydration(
        val data: HydrationGlanceState,
        val isDue: Boolean,
        val isDemo: Boolean
    ) : GlanceCardModel {
        override val stableKey = "hydration_card"
    }

    data class TorchOn(val isDemo: Boolean) : GlanceCardModel {
        override val stableKey = "torch_on"
    }

    data class MapsNavigation(val data: MapsNavigationGlanceState) : GlanceCardModel {
        override val stableKey = "maps_nav"
    }

    data class LiveDelivery(val data: DeliveryGlanceState) : GlanceCardModel {
        override val stableKey = "delivery_${data.key}"
    }

    data class MusicNowPlaying(val data: MusicGlanceState) : GlanceCardModel {
        override val stableKey = "music_now_playing"
    }

    data class AlarmUpcoming(val data: AlarmGlanceState) : GlanceCardModel {
        override val stableKey = "alarm_upcoming"
    }

    data class ClockTimer(val data: ClockTimerGlanceState) : GlanceCardModel {
        override val stableKey = "clock_timer_${data.key}"
    }

    data class CalendarEvent(val data: CalendarGlanceState) : GlanceCardModel {
        override val stableKey = "calendar_${data.eventId}"
    }

    enum class BatteryAlertKind { LOW, CHARGING, FULL }

    data class BatteryAlert(
        val kind: BatteryAlertKind,
        val state: BatteryGlanceState
    ) : GlanceCardModel {
        override val stableKey = "battery_${kind.name}"
    }
}

/**
 * Computes the next 07:30 AM epoch millis for steady non-drifting demo alarm display.
 */
private fun fixedDemoAlarmTriggerMillis(): Long {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    var target = now.toLocalDate().atTime(LocalTime.of(7, 30)).atZone(zone)
    if (!target.isAfter(now)) {
        target = LocalDate.now(zone).plusDays(1).atTime(LocalTime.of(7, 30)).atZone(zone)
    }
    return target.toInstant().toEpochMilli()
}

/**
 * Strict, decluttered Smartspace ordering:
 * 1. Index 0 (Always): Unified [GlanceCardModel.Primary] (`Greeting + Date + Time + Weather`)
 * 2. Index 1 (When Hydration tracker is enabled): Dedicated [GlanceCardModel.Hydration]
 * 3. Index 2+ (Strictly conditional — ONLY when actively in use or explicit Demo toggle ON):
 *    - Torch ON
 *    - Maps Navigation
 *    - Live Delivery / Ride
 *    - Music Now Playing
 *    - Clock / Alarm (real upcoming alarm set in AlarmManager)
 *    - Calendar Event (real upcoming/ongoing event inside lookahead window)
 *    - Battery Alert (charging, low <= threshold, or full)
 */
fun buildGlanceCards(
    settings: LauncherSettings,
    realWeather: WeatherGlanceState,
    realMusic: MusicGlanceState,
    realDeliveries: List<DeliveryGlanceState>,
    realMapsNav: MapsNavigationGlanceState?,
    realTorchOn: Boolean,
    realCalendar: CalendarGlanceState?,
    realAlarm: AlarmGlanceState?,
    realBattery: BatteryGlanceState,
    demo: GlanceDemoState,
    demoMusic: MusicGlanceState?,
    nowMillis: Long = System.currentTimeMillis(),
    realClockTimer: ClockTimerGlanceState? = null
): List<GlanceCardModel> {
    val cards = mutableListOf<GlanceCardModel>()

    // 1. Index 0 (Always): Unified Primary Card (Greeting + Date + live Time + Weather)
    val validWeather = realWeather.takeIf { it.hasValidData }
    cards.add(
        GlanceCardModel.Primary(
            showGreeting = settings.greetingEnabled,
            userName = settings.greetingUserName,
            showTime = settings.showTimeInAtAGlance,
            weather = validWeather,
            weatherEnabled = settings.glanceWeatherEnabled,
            useFahrenheit = settings.glanceTempUnitFahrenheit
        )
    )

    // 2. Index 1 (When Hydration tracker is enabled): Dedicated Hydration Card
    if (settings.hydrationEnabled) {
        val hydration = HydrationManager.computeState(settings, nowMillis = nowMillis)
        val isDemoHydrationDue = demo.demoHydrationDue && !demo.demoHydrationSnoozed && !hydration.isGoalMet
        val isUrgent = hydration.isDue || isDemoHydrationDue
        cards.add(
            GlanceCardModel.Hydration(
                data = hydration,
                isDue = isUrgent,
                isDemo = !hydration.isDue && isDemoHydrationDue
            )
        )
    }

    // 3. Index 2+ (Strictly Conditional — ONLY when actively in use)

    // 3a. Live Clock Timer / Active Ringing Alarm notification
    if (settings.glanceAlarmEnabled && realClockTimer != null) {
        cards.add(GlanceCardModel.ClockTimer(realClockTimer))
    }

    // 3b. Torch ON
    if (settings.glanceTorchEnabled && (realTorchOn || demo.demoTorchOn)) {
        cards.add(GlanceCardModel.TorchOn(isDemo = !realTorchOn && demo.demoTorchOn))
    }

    // 3b. Maps Navigation
    val mapsNav = if (settings.glanceMapsEnabled) {
        realMapsNav ?: if (demo.demoMapsNavigation) {
            MapsNavigationGlanceState(
                instruction = "Turn right onto Main Rd",
                details = "450 m",
                etaText = "8 min ETA",
                maneuverIcon = null,
                contentIntent = null
            )
        } else null
    } else null
    if (mapsNav != null) {
        cards.add(GlanceCardModel.MapsNavigation(mapsNav))
    }

    // 3c. Live Delivery / Ride Orders
    if (settings.glanceDeliveryEnabled) {
        val enabledRealDelivery = realDeliveries.firstOrNull { order ->
            when (order.brand) {
                DeliveryBrand.SWIGGY -> settings.deliverySwiggyEnabled
                DeliveryBrand.ZOMATO -> settings.deliveryZomatoEnabled
                DeliveryBrand.BLINKIT -> settings.deliveryBlinkitEnabled
                DeliveryBrand.ZEPTO -> settings.deliveryZeptoEnabled
                DeliveryBrand.UBER -> settings.deliveryUberEnabled
                DeliveryBrand.OTHER -> true
            }
        }
        val delivery = enabledRealDelivery ?: if (demo.demoDeliveryOrder) {
            DeliveryGlanceState(
                key = "demo_swiggy",
                packageName = DeliveryBrand.SWIGGY.packageName,
                brand = DeliveryBrand.SWIGGY,
                title = "Order on the way",
                statusText = "Out for delivery",
                etaText = "14m",
                progress = 0.72f,
                contentIntent = null
            )
        } else null
        if (delivery != null) {
            cards.add(GlanceCardModel.LiveDelivery(delivery))
        }
    }

    // 3d. Music Now Playing
    if (settings.glanceMusicEnabled) {
        val music = when {
            realMusic.hasActiveSession -> realMusic
            demoMusic != null -> demoMusic
            else -> null
        }
        if (music != null) {
            cards.add(GlanceCardModel.MusicNowPlaying(music))
        }
    }

    // 3e. Clock / Alarm (ONLY when a real upcoming alarm is set in AlarmManager, or explicit Demo)
    if (settings.glanceAlarmEnabled) {
        val alarm = realAlarm?.takeIf { it.triggerTimeMillis > nowMillis } ?: if (demo.demoAlarm) {
            AlarmGlanceState(
                triggerTimeMillis = fixedDemoAlarmTriggerMillis(),
                showIntent = null,
                isDemo = true,
                fixedTimeLabel = "07:30 AM",
                fixedCountdownLabel = "In 6 hr 20 min"
            )
        } else null
        if (alarm != null) {
            cards.add(GlanceCardModel.AlarmUpcoming(alarm))
        }
    }

    // 3f. Calendar Event (ONLY when a real upcoming/ongoing event is inside the window, or explicit Demo)
    if (settings.glanceCalendarEnabled) {
        val calendarEvent = realCalendar ?: if (demo.demoCalendarEvent) {
            CalendarGlanceState(
                eventId = -1L,
                title = "Team Standup",
                startMillis = nowMillis + 15 * 60_000L,
                endMillis = nowMillis + 45 * 60_000L,
                location = "Room 302",
                isAllDay = false,
                isOngoing = false,
                isDemo = true
            )
        } else null
        if (calendarEvent != null) {
            cards.add(GlanceCardModel.CalendarEvent(calendarEvent))
        }
    }

    // 3g. Battery Alert (ONLY when actively charging, low <= threshold, or full)
    if (settings.glanceBatteryEnabled) {
        val realAlert: GlanceCardModel.BatteryAlert? = when {
            !realBattery.isCharging && realBattery.level in 1..settings.lowBatteryThreshold ->
                GlanceCardModel.BatteryAlert(GlanceCardModel.BatteryAlertKind.LOW, realBattery)
            realBattery.isPlugged && (realBattery.isFull || realBattery.level >= 100) ->
                GlanceCardModel.BatteryAlert(GlanceCardModel.BatteryAlertKind.FULL, realBattery)
            realBattery.isCharging && !realBattery.isFull && realBattery.level < 100 && settings.showChargingCard ->
                GlanceCardModel.BatteryAlert(GlanceCardModel.BatteryAlertKind.CHARGING, realBattery)
            else -> null
        }
        val demoAlert: GlanceCardModel.BatteryAlert? = when (demo.demoBatteryAlert) {
            1 -> GlanceCardModel.BatteryAlert(
                GlanceCardModel.BatteryAlertKind.LOW,
                BatteryGlanceState(level = 15, isCharging = false, isPlugged = false, isFull = false)
            )
            2 -> GlanceCardModel.BatteryAlert(
                GlanceCardModel.BatteryAlertKind.CHARGING,
                BatteryGlanceState(
                    level = 68,
                    isCharging = true,
                    isPlugged = true,
                    isFull = false,
                    chargeTimeRemainingMillis = 42 * 60_000L
                )
            )
            3 -> GlanceCardModel.BatteryAlert(
                GlanceCardModel.BatteryAlertKind.FULL,
                BatteryGlanceState(level = 100, isCharging = false, isPlugged = true, isFull = true)
            )
            else -> null
        }
        val resolvedBattery = realAlert ?: demoAlert
        if (resolvedBattery != null) {
            cards.add(resolvedBattery)
        }
    }

    return cards
}

/**
 * Resolves the highest-priority active contextual card for one-shot At a Glance auto-switching.
 *
 * Priority order:
 * 1. Active Alarm / Timer ([GlanceCardModel.ClockTimer], [GlanceCardModel.AlarmUpcoming])
 * 2. Live Update notification ([GlanceCardModel.MapsNavigation], [GlanceCardModel.LiveDelivery], [GlanceCardModel.TorchOn])
 * 3. Active Media ([GlanceCardModel.MusicNowPlaying] when actively playing or having a live session)
 *
 * Returns `(pageIndex, uniqueEventKey)` or `null` when no contextual activity is active.
 */
fun highestPriorityActivityCard(cards: List<GlanceCardModel>): Pair<Int, String>? {
    var bestIndex = -1
    var bestPriority = Int.MAX_VALUE
    var bestKey = ""

    cards.forEachIndexed { index, card ->
        if (index == 0) return@forEachIndexed
        val candidate: Pair<Int, String>? = when (card) {
            is GlanceCardModel.ClockTimer -> 1 to "timer:${card.data.key}:${card.data.isRingingAlarm}"
            is GlanceCardModel.TorchOn -> 2 to "torch:on:${card.isDemo}"
            is GlanceCardModel.MapsNavigation -> 2 to "maps:${card.data.instruction}"
            is GlanceCardModel.LiveDelivery -> 2 to "delivery:${card.data.key}"
            is GlanceCardModel.MusicNowPlaying -> {
                val music = card.data
                val key = "music:${music.packageName}:${music.title}"
                if (music.isPlaying) 3 to key else 4 to key
            }
            else -> null
        }
        if (candidate != null && candidate.first < bestPriority) {
            bestPriority = candidate.first
            bestIndex = index
            bestKey = candidate.second
        }
    }

    return if (bestIndex >= 0) bestIndex to bestKey else null
}
