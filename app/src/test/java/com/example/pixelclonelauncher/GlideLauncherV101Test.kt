package com.example.pixelclonelauncher

import com.example.pixelclonelauncher.data.glance.BatteryGlanceState
import com.example.pixelclonelauncher.data.glance.ClockTimerGlanceState
import com.example.pixelclonelauncher.data.glance.DeliveryBrand
import com.example.pixelclonelauncher.data.glance.DeliveryGlanceState
import com.example.pixelclonelauncher.data.glance.GlanceDemoState
import com.example.pixelclonelauncher.data.glance.MusicGlanceState
import com.example.pixelclonelauncher.data.glance.WeatherGlanceState
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.LauncherFontOption
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.ui.home.glance.GlanceCardModel
import com.example.pixelclonelauncher.ui.home.glance.buildGlanceCards
import com.example.pixelclonelauncher.ui.home.glance.highestPriorityActivityCard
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
}
