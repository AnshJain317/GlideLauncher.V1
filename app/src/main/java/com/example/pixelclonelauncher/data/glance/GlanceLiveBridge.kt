package com.example.pixelclonelauncher.data.glance

import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

/**
 * Central singleton StateFlow hub connecting system monitors, NotificationListenerService,
 * MediaSessionManager, and Emulator Demo Mode to the At a Glance UI.
 */
object GlanceLiveBridge {

    private val mockTracks = listOf(
        Pair("Starlight Drift", "Pixel Lo-Fi Collective"),
        Pair("Golden Hour Echo", "Glasswave"),
        Pair("Midnight Highway", "Aurora Beats")
    )

    private val _isNotificationListenerConnected = MutableStateFlow(false)
    val isNotificationListenerConnected: StateFlow<Boolean> = _isNotificationListenerConnected.asStateFlow()

    private val _realMusicState = MutableStateFlow(MusicGlanceState())
    val realMusicState: StateFlow<MusicGlanceState> = _realMusicState.asStateFlow()

    private val _deliveryOrders = MutableStateFlow<List<DeliveryGlanceState>>(emptyList())
    val deliveryOrders: StateFlow<List<DeliveryGlanceState>> = _deliveryOrders.asStateFlow()

    private val _mapsNavigation = MutableStateFlow<MapsNavigationGlanceState?>(null)
    val mapsNavigation: StateFlow<MapsNavigationGlanceState?> = _mapsNavigation.asStateFlow()

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    private val _calendarEvent = MutableStateFlow<CalendarGlanceState?>(null)
    val calendarEvent: StateFlow<CalendarGlanceState?> = _calendarEvent.asStateFlow()

    private val _nextAlarm = MutableStateFlow<AlarmGlanceState?>(null)
    val nextAlarm: StateFlow<AlarmGlanceState?> = _nextAlarm.asStateFlow()

    private val _batteryState = MutableStateFlow(BatteryGlanceState())
    val batteryState: StateFlow<BatteryGlanceState> = _batteryState.asStateFlow()

    private val _weatherState = MutableStateFlow(WeatherGlanceState())
    val weatherState: StateFlow<WeatherGlanceState> = _weatherState.asStateFlow()

    private val _demoState = MutableStateFlow(GlanceDemoState())
    val demoState: StateFlow<GlanceDemoState> = _demoState.asStateFlow()

    private var activeMediaControllerRef: WeakReference<MediaController>? = null

    fun setNotificationListenerConnected(connected: Boolean) {
        _isNotificationListenerConnected.value = connected
        if (!connected) {
            activeMediaControllerRef = null
            _realMusicState.value = MusicGlanceState()
            _deliveryOrders.value = emptyList()
            _mapsNavigation.value = null
        }
    }

    fun setActiveMediaController(controller: MediaController?) {
        activeMediaControllerRef = controller?.let { WeakReference(it) }
    }

    fun updateMusicState(state: MusicGlanceState) {
        _realMusicState.value = state
    }

    fun updateDeliveryOrders(orders: List<DeliveryGlanceState>) {
        _deliveryOrders.value = orders
    }

    fun updateMapsNavigation(nav: MapsNavigationGlanceState?) {
        _mapsNavigation.value = nav
    }

    fun updateTorchOn(isOn: Boolean) {
        _isTorchOn.value = isOn
    }

    fun updateCalendarEvent(event: CalendarGlanceState?) {
        _calendarEvent.value = event
    }

    fun updateNextAlarm(alarm: AlarmGlanceState?) {
        _nextAlarm.value = alarm
    }

    fun updateBatteryState(state: BatteryGlanceState) {
        _batteryState.value = state
    }

    fun updateWeatherState(state: WeatherGlanceState) {
        _weatherState.value = state
    }

    // --- Media Actions ---
    fun togglePlayPause() {
        val real = _realMusicState.value
        val controller = activeMediaControllerRef?.get()
        if (real.hasActiveSession && controller != null) {
            runCatching {
                if (real.isPlaying) {
                    controller.transportControls.pause()
                } else {
                    controller.transportControls.play()
                }
            }
        } else if (_demoState.value.demoMusicPlaying) {
            _demoState.update { it.copy(demoMusicIsPlaying = !it.demoMusicIsPlaying) }
        }
    }

    fun skipNext() {
        val real = _realMusicState.value
        val controller = activeMediaControllerRef?.get()
        if (real.hasActiveSession && controller != null) {
            runCatching { controller.transportControls.skipToNext() }
        } else if (_demoState.value.demoMusicPlaying) {
            _demoState.update {
                it.copy(
                    demoMusicTrackIndex = (it.demoMusicTrackIndex + 1) % mockTracks.size,
                    demoMusicIsPlaying = true
                )
            }
        }
    }

    fun skipPrevious() {
        val real = _realMusicState.value
        val controller = activeMediaControllerRef?.get()
        if (real.hasActiveSession && controller != null) {
            runCatching { controller.transportControls.skipToPrevious() }
        } else if (_demoState.value.demoMusicPlaying) {
            _demoState.update {
                it.copy(
                    demoMusicTrackIndex = (it.demoMusicTrackIndex - 1 + mockTracks.size) % mockTracks.size,
                    demoMusicIsPlaying = true
                )
            }
        }
    }

    fun openMusicApp(context: Context) {
        val controller = activeMediaControllerRef?.get()
        val sessionActivity = runCatching { controller?.sessionActivity }.getOrNull()
        if (sessionActivity != null) {
            val sent = runCatching { sessionActivity.send() }.isSuccess
            if (sent) return
        }
        val pkg = _realMusicState.value.packageName
        if (pkg.isNotBlank()) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(launch) }
                return
            }
        }
        val fallback = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }

    fun getDemoMusicState(): MusicGlanceState? {
        val demo = _demoState.value
        if (!demo.demoMusicPlaying) return null
        val (title, artist) = mockTracks[demo.demoMusicTrackIndex.coerceIn(0, mockTracks.lastIndex)]
        return MusicGlanceState(
            title = title,
            artist = artist,
            packageName = "",
            albumArt = null,
            isPlaying = demo.demoMusicIsPlaying,
            hasActiveSession = true
        )
    }

    // --- Demo Mode Mutators ---
    fun updateDemoState(transform: (GlanceDemoState) -> GlanceDemoState) {
        _demoState.update(transform)
    }

    fun turnOffDemoTorch() {
        _demoState.update { it.copy(demoTorchOn = false) }
    }

    fun snoozeDemoHydration() {
        _demoState.update { it.copy(demoHydrationSnoozed = true) }
    }

    fun clearAllDemos() {
        _demoState.value = GlanceDemoState()
    }
}
