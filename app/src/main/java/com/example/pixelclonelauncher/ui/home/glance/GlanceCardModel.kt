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
    /** Stable unique identity used as Compose `HorizontalPager` key. */
    val cardId: String

    /** True ONLY for live/active event cards eligible for auto-switch & auto-return. */
    val isActiveEvent: Boolean

    /**
     * Non-null ONLY for active event cards. Distinct values trigger a one-shot auto-switch;
     * leaving the list removes the key from seen history so re-starting re-triggers auto-switch.
     */
    val activityEventKey: String?

    /** Backward-compatible alias for [cardId]. */
    val stableKey: String get() = cardId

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
        override val cardId = "primary_glance"
        override val isActiveEvent = false
        override val activityEventKey: String? = null
    }

    /**
     * Dedicated Hydration card (passive/ambient — NEVER auto-switches, NEVER blocks auto-return to 0).
     */
    data class Hydration(
        val data: HydrationGlanceState,
        val isDue: Boolean,
        val isDemo: Boolean
    ) : GlanceCardModel {
        override val cardId = "hydration_card"
        override val isActiveEvent = false
        override val activityEventKey: String? = null
    }

    data class TorchOn(val isDemo: Boolean) : GlanceCardModel {
        override val cardId = "torch_on"
        override val isActiveEvent = true
        override val activityEventKey = "torch:on:$isDemo"
    }

    data class MapsNavigation(val data: MapsNavigationGlanceState) : GlanceCardModel {
        override val cardId = "maps_nav"
        override val isActiveEvent = true
        override val activityEventKey = "maps:${data.instruction}"
    }

    data class LiveDelivery(val data: DeliveryGlanceState) : GlanceCardModel {
        override val cardId = "delivery_${data.key}"
        override val isActiveEvent = true
        override val activityEventKey = "delivery:${data.key}"
    }

    data class MusicNowPlaying(val data: MusicGlanceState) : GlanceCardModel {
        override val cardId = "music_now_playing"
        override val isActiveEvent = true
        override val activityEventKey = "music:${data.packageName}:${data.title}"
    }

    data class AlarmUpcoming(val data: AlarmGlanceState) : GlanceCardModel {
        override val cardId = "alarm_upcoming_${data.triggerTimeMillis}"
        override val isActiveEvent = true
        override val activityEventKey = "alarm_upcoming_${data.triggerTimeMillis}"
    }

    data class ClockTimer(val data: ClockTimerGlanceState) : GlanceCardModel {
        override val cardId = "clock_timer_${data.key}"
        override val isActiveEvent = true
        override val activityEventKey = "timer:${data.key}:${data.isRingingAlarm}"
    }

    data class CalendarEvent(val data: CalendarGlanceState) : GlanceCardModel {
        override val cardId = "calendar_${data.eventId}"
        override val isActiveEvent = data.isOngoing
        override val activityEventKey: String? = if (data.isOngoing) "calendar_ongoing:${data.eventId}" else null
    }

    enum class BatteryAlertKind { LOW, CHARGING, FULL }

    data class BatteryAlert(
        val kind: BatteryAlertKind,
        val state: BatteryGlanceState
    ) : GlanceCardModel {
        override val cardId = "battery_${kind.name}"
        override val isActiveEvent = kind == BatteryAlertKind.LOW
        override val activityEventKey: String? = if (kind == BatteryAlertKind.LOW) "battery_low:${state.level}" else null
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
 * Resolves the highest-priority active event card for one-shot At a Glance auto-switching.
 *
 * Priority order:
 * 1. [GlanceCardModel.ClockTimer]
 * 2. [GlanceCardModel.MapsNavigation]
 * 3. [GlanceCardModel.LiveDelivery]
 * 4. [GlanceCardModel.TorchOn]
 * 5. [GlanceCardModel.MusicNowPlaying] (playing before paused)
 * 6. [GlanceCardModel.AlarmUpcoming]
 *
 * Passive/ambient cards ([GlanceCardModel.Primary], [GlanceCardModel.Hydration]) are excluded.
 * When [excludeSeenKeys] is supplied, only cards whose [GlanceCardModel.activityEventKey]
 * is NOT in [excludeSeenKeys] are considered.
 */
fun highestPriorityActivityCard(
    cards: List<GlanceCardModel>,
    excludeSeenKeys: Set<String> = emptySet(),
    liveOnly: Boolean = false
): Pair<Int, String>? {
    var bestIndex = -1
    var bestPriority = Int.MAX_VALUE
    var bestKey = ""

    cards.forEachIndexed { index, card ->
        if (index == 0) return@forEachIndexed
        if (!card.isActiveEvent) return@forEachIndexed
        val eventKey = card.activityEventKey ?: return@forEachIndexed
        if (eventKey in excludeSeenKeys) return@forEachIndexed

        val priority: Int = when (card) {
            is GlanceCardModel.ClockTimer -> 1
            is GlanceCardModel.MapsNavigation -> 2
            is GlanceCardModel.LiveDelivery -> 3
            is GlanceCardModel.TorchOn -> 4
            is GlanceCardModel.MusicNowPlaying -> if (card.data.isPlaying) 5 else 6
            is GlanceCardModel.AlarmUpcoming -> if (liveOnly) return@forEachIndexed else 7
            else -> return@forEachIndexed
        }
        if (priority < bestPriority) {
            bestPriority = priority
            bestIndex = index
            bestKey = eventKey
        }
    }

    return if (bestIndex >= 0) bestIndex to bestKey else null
}

/**
 * Tracks pager identity and seen active events across dynamic card list mutations.
 */
@Immutable
data class GlancePagerTrackerState(
    val currentCardId: String? = null,
    val currentIsActiveEvent: Boolean = false,
    val seenActiveEventKeys: Set<String> = emptySet()
)

@Immutable
data class GlancePagerTransition(
    /** Destination page index to animate to, or `null` to stay put. */
    val targetPage: Int?,
    val nextState: GlancePagerTrackerState
)

/**
 * Pure state machine deciding whether the At a Glance pager should auto-switch, auto-return to
 * index 0 (Greeting + Date + Weather), or stay put when [cards] changes.
 *
 * - Rule A (Auto-Switch): Any active event card whose [GlanceCardModel.activityEventKey] is not
 *   in the retained seen set immediately wins by priority order.
 * - Rule B (Auto-Return): If the previously viewed card was an active event card and is now
 *   missing from [cards], return cleanly to another live active event or index `0` — NEVER
 *   falling through onto passive cards such as [GlanceCardModel.Hydration].
 * - Departed keys are pruned from [GlancePagerTrackerState.seenActiveEventKeys] so re-starting
 *   the same activity (e.g., Maps or re-enabling the same alarm) auto-switches again.
 */
fun resolveGlancePagerTransition(
    cards: List<GlanceCardModel>,
    previousState: GlancePagerTrackerState,
    currentPageIndex: Int
): GlancePagerTransition {
    if (cards.isEmpty()) {
        return GlancePagerTransition(
            targetPage = null,
            nextState = GlancePagerTrackerState()
        )
    }

    val currentActiveKeys = cards.mapNotNull { card ->
        if (card.isActiveEvent) card.activityEventKey else null
    }.toSet()
    val retainedSeenKeys = previousState.seenActiveEventKeys.intersect(currentActiveKeys)

    // Rule A: Auto-switch once to highest-priority newly appeared active event card.
    val newActivity = highestPriorityActivityCard(cards, excludeSeenKeys = retainedSeenKeys)
    if (newActivity != null) {
        val (targetIndex, _) = newActivity
        val targetCard = cards[targetIndex]
        return GlancePagerTransition(
            targetPage = targetIndex,
            nextState = GlancePagerTrackerState(
                currentCardId = targetCard.cardId,
                currentIsActiveEvent = true,
                seenActiveEventKeys = retainedSeenKeys + currentActiveKeys
            )
        )
    }

    val prevCardId = previousState.currentCardId
    val prevIndexInNewList = if (prevCardId != null) {
        cards.indexOfFirst { it.cardId == prevCardId }
    } else {
        -1
    }

    // Rule B: Previously viewed active event disappeared -> jump to another live event or Card 0.
    // Never fall through onto passive cards like Hydration.
    if (previousState.currentIsActiveEvent && prevCardId != null && prevIndexInNewList < 0) {
        val fallbackLive = highestPriorityActivityCard(cards, liveOnly = true)
        val targetIndex = fallbackLive?.first ?: 0
        val targetCard = cards.getOrNull(targetIndex)
        return GlancePagerTransition(
            targetPage = targetIndex,
            nextState = GlancePagerTrackerState(
                currentCardId = targetCard?.cardId,
                currentIsActiveEvent = targetCard?.isActiveEvent ?: false,
                seenActiveEventKeys = retainedSeenKeys
            )
        )
    }

    // Bounds safety if list shrank past currentPageIndex.
    if (currentPageIndex >= cards.size) {
        val safeTarget = if (prevIndexInNewList >= 0) prevIndexInNewList else 0
        val safeCard = cards[safeTarget]
        return GlancePagerTransition(
            targetPage = safeTarget,
            nextState = GlancePagerTrackerState(
                currentCardId = safeCard.cardId,
                currentIsActiveEvent = safeCard.isActiveEvent,
                seenActiveEventKeys = retainedSeenKeys
            )
        )
    }

    // No programmatic switch needed; keep tracking the current card cleanly.
    val settledCard = if (prevIndexInNewList >= 0) {
        cards[prevIndexInNewList]
    } else {
        cards[currentPageIndex.coerceIn(0, cards.lastIndex)]
    }
    return GlancePagerTransition(
        targetPage = null,
        nextState = GlancePagerTrackerState(
            currentCardId = settledCard.cardId,
            currentIsActiveEvent = settledCard.isActiveEvent,
            seenActiveEventKeys = retainedSeenKeys
        )
    )
}
