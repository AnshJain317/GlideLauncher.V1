package com.example.pixelclonelauncher

import com.example.pixelclonelauncher.data.glance.AlarmGlanceState
import com.example.pixelclonelauncher.data.glance.BatteryGlanceState
import com.example.pixelclonelauncher.data.glance.ClockTimerGlanceState
import com.example.pixelclonelauncher.data.glance.DeliveryBrand
import com.example.pixelclonelauncher.data.glance.DeliveryGlanceState
import com.example.pixelclonelauncher.data.glance.GlanceDemoState
import com.example.pixelclonelauncher.data.glance.HydrationGlanceState
import com.example.pixelclonelauncher.data.glance.MapsNavigationGlanceState
import com.example.pixelclonelauncher.data.glance.MusicGlanceState
import com.example.pixelclonelauncher.data.glance.WeatherGlanceState
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.LauncherFontOption
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.ui.home.glance.GlanceCardModel
import com.example.pixelclonelauncher.ui.home.glance.GlancePagerTrackerState
import com.example.pixelclonelauncher.ui.home.glance.buildGlanceCards
import com.example.pixelclonelauncher.ui.home.glance.highestPriorityActivityCard
import com.example.pixelclonelauncher.ui.home.glance.resolveGlancePagerTransition
import com.example.pixelclonelauncher.ui.theme.CustomFontStorage
import com.example.pixelclonelauncher.ui.theme.LauncherMotionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideLauncherV101Test {

    @Test
    fun fontOption_fromStorageValue_fallsBackToSystemDefault() {
        assertEquals(
            LauncherFontOption.SYSTEM_DEFAULT,
            LauncherFontOption.fromStorageValue(null)
        )
        assertEquals(
            LauncherFontOption.SYSTEM_DEFAULT,
            LauncherFontOption.fromStorageValue("unknown_font")
        )
        assertEquals(
            LauncherFontOption.GLIDE_GEOMETRIC,
            LauncherFontOption.fromStorageValue("glide_geometric")
        )
        assertEquals(
            LauncherFontOption.CLEAN_SANS,
            LauncherFontOption.fromStorageValue("clean_sans")
        )
        assertEquals(
            LauncherFontOption.MODERN_ROUNDED,
            LauncherFontOption.fromStorageValue("modern_rounded")
        )
        assertEquals(
            LauncherFontOption.CLASSIC_ROBOTO,
            LauncherFontOption.fromStorageValue("classic_roboto")
        )
    }

    @Test
    fun fontOption_sanitizeForBackup_stripsCustomAndInvalidKeys() {
        assertEquals(
            LauncherFontOption.CLEAN_SANS.storageValue,
            LauncherFontOption.sanitizeForBackup("clean_sans")
        )
        assertEquals(
            LauncherFontOption.SYSTEM_DEFAULT.storageValue,
            LauncherFontOption.sanitizeForBackup("custom:my_font.ttf")
        )
        assertEquals(
            LauncherFontOption.SYSTEM_DEFAULT.storageValue,
            LauncherFontOption.sanitizeForBackup("missing_v1_key")
        )
        assertTrue(LauncherFontOption.isCustomFontKey("custom:abc.otf"))
        assertFalse(LauncherFontOption.isCustomFontKey("glide_geometric"))
    }

    @Test
    fun customFontStorage_validationAndSanitization() {
        assertTrue(CustomFontStorage.hasAllowedFontExtension("Roboto-Bold.ttf"))
        assertTrue(CustomFontStorage.hasAllowedFontExtension("MyFont.OTF"))
        assertFalse(CustomFontStorage.hasAllowedFontExtension("malicious.exe"))
        assertFalse(CustomFontStorage.hasAllowedFontExtension("no_extension"))
        assertEquals(
            "My_Custom_Font.ttf",
            CustomFontStorage.sanitizeFileName("My Custom Font.ttf")
        )
        assertEquals(
            "Font.ttf",
            CustomFontStorage.sanitizeFileName("../My Custom/Font.ttf")
        )
        assertEquals(
            "Plus Jakarta Sans",
            CustomFontStorage.deriveDisplayName("Plus_Jakarta-Sans.ttf")
        )
    }

    @Test
    fun animationSpeedAndMotionConfig_scalesCorrectly() {
        assertEquals(AnimationSpeed.SNAPPY_05X, AnimationSpeed.fromStorageValue(null))
        assertEquals(AnimationSpeed.SMOOTH_10X, AnimationSpeed.fromStorageValue("smooth_1.0x"))
        assertEquals(AnimationSpeed.OFF, AnimationSpeed.fromStorageValue("off"))

        val snappy = LauncherMotionConfig(AnimationSpeed.SNAPPY_05X)
        val smooth = LauncherMotionConfig(AnimationSpeed.SMOOTH_10X)
        val off = LauncherMotionConfig(AnimationSpeed.OFF)

        assertTrue(snappy.cardSwapDurationMs() in 120..200)
        assertTrue(smooth.cardSwapDurationMs() > snappy.cardSwapDurationMs())
        assertEquals(0, off.cardSwapDurationMs())
        assertEquals(0, off.durationMs(200))
        assertTrue(off.isOff)
    }

    @Test
    fun glanceCards_indexZeroAlwaysPrimary_andPriorityOrder() {
        val settings = LauncherSettings(hydrationEnabled = false)
        val music = MusicGlanceState(
            title = "Long Track Name Example",
            packageName = "com.spotify.music",
            isPlaying = true,
            hasActiveSession = true
        )
        val delivery = DeliveryGlanceState(
            key = "ord_1",
            packageName = DeliveryBrand.SWIGGY.packageName,
            brand = DeliveryBrand.SWIGGY,
            title = "Order arriving",
            statusText = "On the way",
            etaText = "10m",
            progress = 0.6f,
            contentIntent = null
        )
        val timer = ClockTimerGlanceState(
            key = "timer_1",
            packageName = "com.google.android.deskclock",
            label = "Timer",
            detail = "02:30",
            isRingingAlarm = false
        )

        // 1. Only primary -> no active contextual event
        val primaryOnly = buildGlanceCards(
            settings = settings,
            realWeather = WeatherGlanceState(),
            realMusic = MusicGlanceState(),
            realDeliveries = emptyList(),
            realMapsNav = null,
            realTorchOn = false,
            realCalendar = null,
            realAlarm = null,
            realBattery = BatteryGlanceState(),
            demo = GlanceDemoState(),
            demoMusic = null
        )
        assertTrue(primaryOnly.first() is GlanceCardModel.Primary)
        assertNull(highestPriorityActivityCard(primaryOnly))

        // 2. Music only -> switches to music
        val withMusic = buildGlanceCards(
            settings = settings,
            realWeather = WeatherGlanceState(),
            realMusic = music,
            realDeliveries = emptyList(),
            realMapsNav = null,
            realTorchOn = false,
            realCalendar = null,
            realAlarm = null,
            realBattery = BatteryGlanceState(),
            demo = GlanceDemoState(),
            demoMusic = null
        )
        val musicPick = highestPriorityActivityCard(withMusic)
        assertNotNull(musicPick)
        assertTrue(withMusic[musicPick!!.first] is GlanceCardModel.MusicNowPlaying)

        // 3. Music + Delivery -> Delivery outranks Music
        val withDeliveryAndMusic = buildGlanceCards(
            settings = settings,
            realWeather = WeatherGlanceState(),
            realMusic = music,
            realDeliveries = listOf(delivery),
            realMapsNav = null,
            realTorchOn = false,
            realCalendar = null,
            realAlarm = null,
            realBattery = BatteryGlanceState(),
            demo = GlanceDemoState(),
            demoMusic = null
        )
        val deliveryPick = highestPriorityActivityCard(withDeliveryAndMusic)
        assertNotNull(deliveryPick)
        assertTrue(withDeliveryAndMusic[deliveryPick!!.first] is GlanceCardModel.LiveDelivery)

        // 4. Timer + Delivery + Music -> Timer outranks all
        val withAll = buildGlanceCards(
            settings = settings,
            realWeather = WeatherGlanceState(),
            realMusic = music,
            realDeliveries = listOf(delivery),
            realMapsNav = null,
            realTorchOn = false,
            realCalendar = null,
            realAlarm = null,
            realBattery = BatteryGlanceState(),
            demo = GlanceDemoState(),
            demoMusic = null,
            realClockTimer = timer
        )
        assertTrue(withAll.first() is GlanceCardModel.Primary)
        val timerPick = highestPriorityActivityCard(withAll)
        assertNotNull(timerPick)
        assertTrue(withAll[timerPick!!.first] is GlanceCardModel.ClockTimer)
    }

    private fun samplePrimary() = GlanceCardModel.Primary(
        showGreeting = true,
        userName = "",
        showTime = true,
        weather = null,
        weatherEnabled = true,
        useFahrenheit = false
    )

    private fun sampleHydration() = GlanceCardModel.Hydration(
        data = HydrationGlanceState(consumedMl = 500, goalMl = 2500),
        isDue = false,
        isDemo = false
    )

    private fun sampleMaps(instruction: String = "Turn right onto Main Rd") =
        GlanceCardModel.MapsNavigation(
            MapsNavigationGlanceState(
                instruction = instruction,
                details = "400 m",
                etaText = "6 min"
            )
        )

    private fun sampleAlarm(triggerTimeMillis: Long = 1_800_000_000_000L) =
        GlanceCardModel.AlarmUpcoming(
            AlarmGlanceState(triggerTimeMillis = triggerTimeMillis)
        )

    @Test
    fun regression_closingMapsReturnsToCardZero_notHydration() {
        val greeting = samplePrimary()
        val maps = sampleMaps()
        val hydration = sampleHydration()

        assertFalse(greeting.isActiveEvent)
        assertNull(greeting.activityEventKey)
        assertFalse(hydration.isActiveEvent)
        assertNull(hydration.activityEventKey)
        assertTrue(maps.isActiveEvent)
        assertNotNull(maps.activityEventKey)

        // Start with [Greeting, MapsNavigation, Hydration] -> auto-switches to index 1 (Maps)
        val withMaps = listOf(greeting, maps, hydration)
        val t1 = resolveGlancePagerTransition(
            cards = withMaps,
            previousState = GlancePagerTrackerState(),
            currentPageIndex = 0
        )
        assertEquals(1, t1.targetPage)
        assertEquals(maps.cardId, t1.nextState.currentCardId)
        assertTrue(t1.nextState.currentIsActiveEvent)

        // Close Maps -> [Greeting, Hydration] -> MUST return to index 0 (Greeting), NOT index 1 (Hydration)
        val withoutMaps = listOf(greeting, hydration)
        val t2 = resolveGlancePagerTransition(
            cards = withoutMaps,
            previousState = t1.nextState,
            currentPageIndex = 1
        )
        assertEquals(0, t2.targetPage)
        assertEquals(greeting.cardId, t2.nextState.currentCardId)
        assertFalse(t2.nextState.currentIsActiveEvent)
        assertTrue(t2.nextState.seenActiveEventKeys.isEmpty())
    }

    @Test
    fun regression_newClockAlarmAutoSwitches_andDismissReturnsToCardZero() {
        val greeting = samplePrimary()
        val hydration = sampleHydration()
        val alarm = sampleAlarm(triggerTimeMillis = 1_800_000_000_000L)

        // Resting state: [Greeting, Hydration] -> stay on Card 0
        val resting = listOf(greeting, hydration)
        val t0 = resolveGlancePagerTransition(
            cards = resting,
            previousState = GlancePagerTrackerState(),
            currentPageIndex = 0
        )
        assertNull(t0.targetPage)
        assertEquals(greeting.cardId, t0.nextState.currentCardId)

        // Schedule alarm -> [Greeting, Hydration, AlarmUpcoming] -> auto-switches to index 2
        val withAlarm = listOf(greeting, hydration, alarm)
        val t1 = resolveGlancePagerTransition(
            cards = withAlarm,
            previousState = t0.nextState,
            currentPageIndex = 0
        )
        assertEquals(2, t1.targetPage)
        assertEquals(alarm.cardId, t1.nextState.currentCardId)
        assertTrue(t1.nextState.currentIsActiveEvent)

        // User manually swipes back to Greeting while alarm stays set -> do NOT override
        val manualSwipeState = t1.nextState.copy(
            currentCardId = greeting.cardId,
            currentIsActiveEvent = false
        )
        val tStay = resolveGlancePagerTransition(
            cards = withAlarm,
            previousState = manualSwipeState,
            currentPageIndex = 0
        )
        assertNull(tStay.targetPage)

        // Changing alarm time creates a brand-new event key -> auto-switches again
        val editedAlarm = sampleAlarm(triggerTimeMillis = 1_800_003_600_000L)
        val withEditedAlarm = listOf(greeting, hydration, editedAlarm)
        val tEdited = resolveGlancePagerTransition(
            cards = withEditedAlarm,
            previousState = manualSwipeState,
            currentPageIndex = 0
        )
        assertEquals(2, tEdited.targetPage)
        assertEquals(editedAlarm.cardId, tEdited.nextState.currentCardId)

        // Dismiss alarm -> [Greeting, Hydration] -> returns to index 0 (Greeting)
        val tDismiss = resolveGlancePagerTransition(
            cards = resting,
            previousState = tEdited.nextState,
            currentPageIndex = 2
        )
        assertEquals(0, tDismiss.targetPage)
        assertEquals(greeting.cardId, tDismiss.nextState.currentCardId)
        assertTrue(tDismiss.nextState.seenActiveEventKeys.isEmpty())
    }

    @Test
    fun regression_restartingSameMapsActivityAutoSwitchesSecondTime() {
        val greeting = samplePrimary()
        val hydration = sampleHydration()
        val maps = sampleMaps("Continue on MG Rd")

        val withMaps = listOf(greeting, maps, hydration)
        val withoutMaps = listOf(greeting, hydration)

        // 1st start -> auto-switches to Maps (index 1)
        val t1 = resolveGlancePagerTransition(
            cards = withMaps,
            previousState = GlancePagerTrackerState(),
            currentPageIndex = 0
        )
        assertEquals(1, t1.targetPage)

        // Stop Maps -> returns to Greeting (index 0) and prunes seen key
        val t2 = resolveGlancePagerTransition(
            cards = withoutMaps,
            previousState = t1.nextState,
            currentPageIndex = 1
        )
        assertEquals(0, t2.targetPage)
        assertFalse(maps.activityEventKey!! in t2.nextState.seenActiveEventKeys)

        // 2nd start with exact same instruction -> MUST auto-switch to Maps (index 1) again
        val t3 = resolveGlancePagerTransition(
            cards = withMaps,
            previousState = t2.nextState,
            currentPageIndex = 0
        )
        assertEquals(1, t3.targetPage)
        assertEquals(maps.cardId, t3.nextState.currentCardId)
    }

    @Test
    fun activeEventPriorityOrder_matchesSpecification() {
        val greeting = samplePrimary()
        val hydration = sampleHydration()
        val timer = GlanceCardModel.ClockTimer(
            ClockTimerGlanceState(key = "t1", packageName = "clock", label = "Timer", detail = "1:00")
        )
        val maps = sampleMaps()
        val delivery = GlanceCardModel.LiveDelivery(
            DeliveryGlanceState(
                key = "d1",
                packageName = DeliveryBrand.SWIGGY.packageName,
                brand = DeliveryBrand.SWIGGY,
                title = "Food",
                statusText = "Arriving",
                etaText = "5m",
                progress = 0.8f,
                contentIntent = null
            )
        )
        val torch = GlanceCardModel.TorchOn(isDemo = false)
        val music = GlanceCardModel.MusicNowPlaying(
            MusicGlanceState(title = "Track", packageName = "pkg", isPlaying = true, hasActiveSession = true)
        )
        val alarm = sampleAlarm()

        assertEquals(
            timer.activityEventKey,
            highestPriorityActivityCard(listOf(greeting, hydration, alarm, music, torch, delivery, maps, timer))?.second
        )
        assertEquals(
            maps.activityEventKey,
            highestPriorityActivityCard(listOf(greeting, hydration, alarm, music, torch, delivery, maps))?.second
        )
        assertEquals(
            delivery.activityEventKey,
            highestPriorityActivityCard(listOf(greeting, hydration, alarm, music, torch, delivery))?.second
        )
        assertEquals(
            torch.activityEventKey,
            highestPriorityActivityCard(listOf(greeting, hydration, alarm, music, torch))?.second
        )
        assertEquals(
            music.activityEventKey,
            highestPriorityActivityCard(listOf(greeting, hydration, alarm, music))?.second
        )
        assertEquals(
            alarm.activityEventKey,
            highestPriorityActivityCard(listOf(greeting, hydration, alarm))?.second
        )
    }
}
