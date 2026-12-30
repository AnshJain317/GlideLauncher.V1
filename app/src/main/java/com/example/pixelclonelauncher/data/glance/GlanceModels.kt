package com.example.pixelclonelauncher.data.glance

import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.session.MediaSession
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import com.example.pixelclonelauncher.R
import kotlin.math.roundToInt

@Immutable
data class WeatherGlanceState(
    val city: String = "",
    val tempC: Double = 0.0,
    val highC: Double = 0.0,
    val lowC: Double = 0.0,
    val weatherCode: Int = 0,
    val isDay: Boolean = true,
    val lastUpdatedMillis: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val hasValidData: Boolean get() = weatherCode >= 0 && !tempC.isNaN()

    fun formattedTemp(useFahrenheit: Boolean): String {
        val value = if (useFahrenheit) tempC * 9.0 / 5.0 + 32.0 else tempC
        return "${value.roundToInt()}°"
    }

    fun formattedTempWithUnit(useFahrenheit: Boolean): String {
        val value = if (useFahrenheit) tempC * 9.0 / 5.0 + 32.0 else tempC
        return "${value.roundToInt()}°${if (useFahrenheit) "F" else "C"}"
    }

    fun formattedHighLow(useFahrenheit: Boolean): String {
        if (highC.isNaN() || lowC.isNaN()) return ""
        val h = if (useFahrenheit) highC * 9.0 / 5.0 + 32.0 else highC
        val l = if (useFahrenheit) lowC * 9.0 / 5.0 + 32.0 else lowC
        return "H:${h.roundToInt()}°  L:${l.roundToInt()}°"
    }
}

@Immutable
data class MusicGlanceState(
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val appName: String = "",
    val appIcon: Bitmap? = null,
    val fallbackSmallIcon: Bitmap? = null,
    val albumArt: Bitmap? = null,
    val isPlaying: Boolean = false,
    val hasActiveSession: Boolean = false,
    val sessionToken: MediaSession.Token? = null,
    val playPauseIntent: PendingIntent? = null,
    val skipNextIntent: PendingIntent? = null
)

@Immutable
data class ClockTimerGlanceState(
    val key: String,
    val packageName: String,
    val label: String,
    val detail: String,
    val isRingingAlarm: Boolean = false,
    val contentIntent: PendingIntent? = null,
    val postTimeMillis: Long = System.currentTimeMillis()
)

enum class DeliveryBrand(val packageName: String, val displayName: String, val accentColorArgb: Long) {
    SWIGGY("in.swiggy.android", "Swiggy", 0xFFFC8019),
    ZOMATO("com.application.zomato", "Zomato", 0xFFE23744),
    BLINKIT("com.grofers.customerapp", "Blinkit", 0xFFF8CB46),
    ZEPTO("com.zeptoconsumerapp", "Zepto", 0xFF7B2FF7),
    UBER("com.ubercab", "Uber", 0xFF333944),
    OTHER("", "Delivery", 0xFF4285F4);

    companion object {
        fun fromPackage(pkg: String): DeliveryBrand =
            entries.firstOrNull { it.packageName == pkg } ?: OTHER
    }
}

@Immutable
data class DeliveryGlanceState(
    val key: String,
    val packageName: String,
    val brand: DeliveryBrand,
    val title: String,
    val statusText: String,
    val etaText: String?,
    val progress: Float, // 0f..1f, -1f if indeterminate
    val contentIntent: PendingIntent?,
    val previewBitmap: Bitmap? = null,
    val postTimeMillis: Long = System.currentTimeMillis()
)

@Immutable
data class MapsNavigationGlanceState(
    val instruction: String,
    val details: String,
    val etaText: String?,
    val maneuverIcon: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val contentIntent: PendingIntent? = null
)

@Immutable
data class CalendarGlanceState(
    val eventId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String?,
    val isAllDay: Boolean,
    val isOngoing: Boolean,
    val isDemo: Boolean = false
)

@Immutable
data class AlarmGlanceState(
    val triggerTimeMillis: Long,
    val showIntent: PendingIntent? = null,
    val isDemo: Boolean = false,
    val fixedTimeLabel: String? = null,
    val fixedCountdownLabel: String? = null
)

@Immutable
data class BatteryGlanceState(
    val level: Int = 100,
    val isCharging: Boolean = false,
    val isPlugged: Boolean = false,
    val isFull: Boolean = false,
    val chargeTimeRemainingMillis: Long = -1L
)

@Immutable
data class HydrationGlanceState(
    val consumedMl: Int = 0,
    val goalMl: Int = 2500,
    val glassSizeMl: Int = 250,
    val isDue: Boolean = false,
    val isSnoozed: Boolean = false,
    val isGoalMet: Boolean = false
) {
    val progress: Float get() = if (goalMl <= 0) 0f else (consumedMl.toFloat() / goalMl).coerceIn(0f, 1f)
}

@Immutable
data class GlanceDemoState(
    val demoMapsNavigation: Boolean = false,
    val demoTorchOn: Boolean = false,
    val demoDeliveryOrder: Boolean = false,
    val demoCalendarEvent: Boolean = false,
    val demoAlarm: Boolean = false,
    val demoMusicPlaying: Boolean = false,
    val demoMusicTrackIndex: Int = 0,
    val demoMusicIsPlaying: Boolean = true,
    val demoHydrationDue: Boolean = false,
    val demoHydrationSnoozed: Boolean = false,
    val demoBatteryAlert: Int = 0 // 0=Off, 1=Low 15%, 2=Charging 68%, 3=Full 100%
) {
    val anyActive: Boolean
        get() = demoMapsNavigation ||
            demoTorchOn ||
            demoDeliveryOrder ||
            demoCalendarEvent ||
            demoAlarm ||
            demoMusicPlaying ||
            demoHydrationDue ||
            demoBatteryAlert != 0
}

object WmoWeatherMapper {
    @DrawableRes
    fun iconResFor(code: Int, isDay: Boolean): Int = when (code) {
        0 -> if (isDay) R.drawable.ic_weather_sunny else R.drawable.ic_weather_clear_night
        1, 2 -> R.drawable.ic_weather_partly_cloudy
        3 -> R.drawable.ic_weather_cloudy
        45, 48 -> R.drawable.ic_weather_fog
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_weather_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
        95, 96, 99 -> R.drawable.ic_weather_storm
        else -> if (isDay) R.drawable.ic_weather_partly_cloudy else R.drawable.ic_weather_cloudy
    }

    fun labelFor(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "Clear" else "Clear night"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71, 73, 75 -> "Snow"
        77 -> "Snow grains"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Severe storm"
        else -> "Fair"
    }
}

fun formatChargeTimeRemaining(millis: Long): String {
    if (millis <= 0L) return ""
    val totalMinutes = ((millis + 59_999L) / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0 && mins > 0 -> "~$hours hr $mins min until full"
        hours > 0 -> "~$hours hr until full"
        else -> "~$mins min until full"
    }
}

fun formatRelativeCountdown(targetMillis: Long, nowMillis: Long): String {
    val diffMs = (targetMillis - nowMillis).coerceAtLeast(0L)
    val totalMinutes = ((diffMs + 59_999L) / 60_000L)
    if (totalMinutes <= 0L) return "Now"
    if (totalMinutes < 60L) return "In $totalMinutes min"
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return if (mins > 0L) "In $hours hr $mins min" else "In $hours hr"
}
