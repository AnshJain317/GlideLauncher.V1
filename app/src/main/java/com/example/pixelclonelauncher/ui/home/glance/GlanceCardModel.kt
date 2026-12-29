package com.example.pixelclonelauncher.ui.home.glance

import androidx.compose.runtime.Immutable
import com.example.pixelclonelauncher.data.glance.AlarmGlanceState
import com.example.pixelclonelauncher.data.glance.BatteryGlanceState
import com.example.pixelclonelauncher.data.glance.CalendarGlanceState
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
    val isUrgent: Boolean get() = false

    data class MapsNavigation(val data: MapsNavigationGlanceState) : GlanceCardModel {
        override val stableKey = "maps_nav"
        override val isUrgent = true
    }

    data class TorchOn(val isDemo: Boolean) : GlanceCardModel {
        override val stableKey = "torch_on"
        override val isUrgent = true
    }

    data class LiveDelivery(val data: DeliveryGlanceState) : GlanceCardModel {
        override val stableKey = "delivery_${data.key}"
        override val isUrgent = true
    }

    data class CalendarEvent(val data: CalendarGlanceState, val isImminent: Boolean) : GlanceCardModel {
        override val stableKey = "calendar_${data.eventId}"
    }

    data class HydrationDue(val data: HydrationGlanceState, val isDemo: Boolean) : GlanceCardModel {
        override val stableKey = "hydration_due"
    }

    data class MusicNowPlaying(val data: MusicGlanceState) : GlanceCardModel {
        override val stableKey = "music_now_playing"
    }

    data class AlarmUpcoming(val data: AlarmGlanceState) : GlanceCardModel {
        override val stableKey = "alarm_upcoming"
    }

    enum class BatteryAlertKind { LOW, CHARGING, FULL }

    data class BatteryAlert(
        val kind: BatteryAlertKind,
        val state: BatteryGlanceState
    ) : GlanceCardModel {
        override val stableKey = "battery_${kind.name}"
    }

    data class DateAndWeather(
        val weather: WeatherGlanceState?,
        val weatherEnabled: Boolean,
        val useFahrenheit: Boolean
    ) : GlanceCardModel {
        override val stableKey = "date_weather"
    }

    data class Greeting(
        val userName: String,
        val weather: WeatherGlanceState?,
        val weatherEnabled: Boolean,
        val useFahrenheit: Boolean,
        val hydration: HydrationGlanceState?,
        val batteryLevel: Int
    ) : GlanceCardModel {
        override val stableKey = "personalized_greeting"
    }

    data class HydrationProgress(val data: HydrationGlanceState) : GlanceCardModel {
        override val stableKey = "hydration_progress"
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
 * Deterministic Priority Engine producing the ordered list of compact borderless Smartspace
 * targets (zero duplicates):
 * 1. MapsNavigation
 * 2. TorchOn
 * 3. LiveDelivery
 * 4. CalendarEvent (ongoing OR starting within 60 minutes — demo "Team Standup" is always imminent!)
 * 5. HydrationDue (when overdue)
 * 6. MusicNowPlaying
 * 7. CalendarEvent (later event within lookahead window)
 * 8. AlarmUpcoming
 * 9. BatteryAlert (Low / Full / Charging with ETA)
 * 10. DateAndWeather & Greeting (swappable resting order via settings.greetingAsDefaultFirst)
 * 11. HydrationProgress (when not overdue and hydrationAlwaysShowCard is ON)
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
    nowMillis: Long = System.currentTimeMillis()
): List<GlanceCardModel> {
    val cards = mutableListOf<GlanceCardModel>()

    // 1. Maps Navigation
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

    // 2. Torch ON
    if (settings.glanceTorchEnabled && (realTorchOn || demo.demoTorchOn)) {
        cards.add(GlanceCardModel.TorchOn(isDemo = !realTorchOn && demo.demoTorchOn))
    }

    // 3. Live Delivery Orders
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

    // Resolve Calendar event once (demo always stays clearly visible in the stack!)
    val calendarEvent = if (settings.glanceCalendarEnabled) {
        realCalendar ?: if (demo.demoCalendarEvent) {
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
    } else null
    val isCalendarImminent = calendarEvent != null &&
        !calendarEvent.isAllDay &&
        (calendarEvent.isDemo || calendarEvent.isOngoing || (calendarEvent.startMillis - nowMillis) <= 60 * 60_000L)

    // 4. CalendarEvent (when ongoing or starting within 60 minutes, or demo)
    if (calendarEvent != null && isCalendarImminent) {
        cards.add(GlanceCardModel.CalendarEvent(calendarEvent, isImminent = true))
    }

    // Compute Hydration state once
    val hydration = HydrationManager.computeState(settings, nowMillis = nowMillis)
    val isDemoHydrationDue = demo.demoHydrationDue && !demo.demoHydrationSnoozed && !hydration.isGoalMet
    val isHydrationUrgent = settings.hydrationEnabled && (hydration.isDue || isDemoHydrationDue)

    // 5. HydrationDue (when overdue)
    if (isHydrationUrgent) {
        cards.add(
            GlanceCardModel.HydrationDue(
                data = hydration,
                isDemo = !hydration.isDue && isDemoHydrationDue
            )
        )
    }

    // 6. Music Now Playing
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

    // 7. CalendarEvent (later event within lookahead window)
    if (calendarEvent != null && !isCalendarImminent) {
        cards.add(GlanceCardModel.CalendarEvent(calendarEvent, isImminent = false))
    }

    // 8. Alarm Upcoming (demo pinned to 07:30 AM / "In 6 hr 20 min" so it never drifts)
    if (settings.glanceAlarmEnabled) {
        val alarm = realAlarm ?: if (demo.demoAlarm) {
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

    // 9. Battery Alert (real takes precedence over demo)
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

    // 10. Resting Date & Weather + Personalized Greeting (order configurable!)
    val validWeather = realWeather.takeIf { it.hasValidData }
    val dateWeatherCard = GlanceCardModel.DateAndWeather(
        weather = validWeather,
        weatherEnabled = settings.glanceWeatherEnabled,
        useFahrenheit = settings.glanceTempUnitFahrenheit
    )
    val effectiveBatteryLevel = when (demo.demoBatteryAlert) {
        1 -> 15
        2 -> 68
        3 -> 100
        else -> realBattery.level
    }
    val greetingCard = if (settings.greetingEnabled) {
        GlanceCardModel.Greeting(
            userName = settings.greetingUserName,
            weather = validWeather,
            weatherEnabled = settings.glanceWeatherEnabled,
            useFahrenheit = settings.glanceTempUnitFahrenheit,
            hydration = if (settings.hydrationEnabled) hydration else null,
            batteryLevel = effectiveBatteryLevel
        )
    } else null

    if (settings.greetingAsDefaultFirst && greetingCard != null) {
        cards.add(greetingCard)
        cards.add(dateWeatherCard)
    } else {
        cards.add(dateWeatherCard)
        if (greetingCard != null) {
            cards.add(greetingCard)
        }
    }

    // 11. Hydration Progress card (when not already shown as overdue)
    if (settings.hydrationEnabled && !isHydrationUrgent && settings.hydrationAlwaysShowCard) {
        cards.add(GlanceCardModel.HydrationProgress(hydration))
    }

    return cards
}
