package com.example.pixelclonelauncher.data.glance

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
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

    private val _clockTimer = MutableStateFlow<ClockTimerGlanceState?>(null)
    val clockTimer: StateFlow<ClockTimerGlanceState?> = _clockTimer.asStateFlow()

    private val _batteryState = MutableStateFlow(BatteryGlanceState())
    val batteryState: StateFlow<BatteryGlanceState> = _batteryState.asStateFlow()

    private val _weatherState = MutableStateFlow(WeatherGlanceState())
    val weatherState: StateFlow<WeatherGlanceState> = _weatherState.asStateFlow()

    private val _demoState = MutableStateFlow(GlanceDemoState())
    val demoState: StateFlow<GlanceDemoState> = _demoState.asStateFlow()

    private var activeMediaControllerRef: WeakReference<MediaController>? = null
    private var fallbackPlayPauseIntent: PendingIntent? = null
    private var fallbackSkipNextIntent: PendingIntent? = null

    private data class CachedAppInfo(val label: String, val icon: Bitmap?)
    private val appInfoCache = HashMap<String, CachedAppInfo>()

    fun resolveAppInfo(context: Context, packageName: String): Pair<String, Bitmap?> {
        if (packageName.isBlank()) return "" to null
        synchronized(appInfoCache) {
            appInfoCache[packageName]?.let { return it.label to it.icon }
        }
        val pm = context.applicationContext.packageManager
        val resolved = runCatching {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(appInfo).toString()
            val iconDrawable = pm.getApplicationIcon(packageName)
            val iconBitmap = drawableToSmallBitmap(iconDrawable, 48)
            CachedAppInfo(label = label, icon = iconBitmap)
        }.getOrElse {
            CachedAppInfo(label = "", icon = null)
        }
        synchronized(appInfoCache) {
            appInfoCache[packageName] = resolved
        }
        return resolved.label to resolved.icon
    }

    private fun drawableToSmallBitmap(drawable: Drawable, targetPx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            return if (src.width > targetPx || src.height > targetPx) {
                src.scale(targetPx, targetPx, filter = true)
            } else {
                src
            }
        }
        val bitmap = createBitmap(targetPx, targetPx)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun setNotificationListenerConnected(connected: Boolean) {
        _isNotificationListenerConnected.value = connected
        if (!connected) {
            activeMediaControllerRef = null
            fallbackPlayPauseIntent = null
            fallbackSkipNextIntent = null
            _realMusicState.value = MusicGlanceState()
            _clockTimer.value = null
            _deliveryOrders.value = emptyList()
            _mapsNavigation.value = null
        }
    }

    fun setActiveMediaController(controller: MediaController?) {
        activeMediaControllerRef = controller?.let { WeakReference(it) }
    }

    fun updateMediaFallbackIntents(
        playPause: PendingIntent?,
        skipNext: PendingIntent?
    ) {
        fallbackPlayPauseIntent = playPause
        fallbackSkipNextIntent = skipNext
    }

    fun updateClockTimer(timer: ClockTimerGlanceState?) {
        _clockTimer.value = timer
    }

    fun updateMusicState(state: MusicGlanceState) {
        if (!state.hasActiveSession) {
            fallbackPlayPauseIntent = null
            fallbackSkipNextIntent = null
        } else {
            if (state.playPauseIntent != null) fallbackPlayPauseIntent = state.playPauseIntent
            if (state.skipNextIntent != null) fallbackSkipNextIntent = state.skipNextIntent
        }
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
    private fun resolveLiveMediaController(context: Context?): MediaController? {
        val cached = activeMediaControllerRef?.get()
        if (cached != null && runCatching { cached.playbackState }.isSuccess) {
            return cached
        }
        val appCtx = context?.applicationContext ?: return null
        val targetPkg = _realMusicState.value.packageName
        return runCatching {
            val mgr = appCtx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return null
            val component = ComponentName(appCtx, LauncherNotificationListenerService::class.java)
            val sessions = mgr.getActiveSessions(component)
            sessions.firstOrNull { targetPkg.isNotBlank() && it.packageName == targetPkg }
                ?: sessions.firstOrNull {
                    val st = it.playbackState?.state
                    st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
                }
                ?: sessions.firstOrNull()
        }.getOrNull()?.also { found ->
            activeMediaControllerRef = WeakReference(found)
        }
    }

    private fun dispatchMediaKey(context: Context?, keyCode: Int): Boolean {
        val appCtx = context?.applicationContext ?: return false
        return runCatching {
            val audioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false
            val now = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            true
        }.getOrDefault(false)
    }

    fun togglePlayPause(context: Context? = null) {
        val real = _realMusicState.value
        val controller = resolveLiveMediaController(context)
        if (controller != null) {
            val state = runCatching { controller.playbackState?.state }.getOrNull()
            val isActive = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            val handled = runCatching {
                if (isActive) {
                    controller.transportControls.pause()
                } else {
                    controller.transportControls.play()
                }
                true
            }.getOrDefault(false)
            if (handled) return
        }

        val pending = real.playPauseIntent ?: fallbackPlayPauseIntent
        if (pending != null && runCatching { pending.send(); true }.getOrDefault(false)) {
            return
        }

        if (real.hasActiveSession) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return
        }

        if (_demoState.value.demoMusicPlaying) {
            _demoState.update { it.copy(demoMusicIsPlaying = !it.demoMusicIsPlaying) }
        }
    }

    fun skipNext(context: Context? = null) {
        val real = _realMusicState.value
        val controller = resolveLiveMediaController(context)
        if (controller != null) {
            val handled = runCatching {
                controller.transportControls.skipToNext()
                true
            }.getOrDefault(false)
            if (handled) return
        }

        val pending = real.skipNextIntent ?: fallbackSkipNextIntent
        if (pending != null && runCatching { pending.send(); true }.getOrDefault(false)) {
            return
        }

        if (real.hasActiveSession) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            return
        }

        if (_demoState.value.demoMusicPlaying) {
            _demoState.update {
                it.copy(
                    demoMusicTrackIndex = (it.demoMusicTrackIndex + 1) % mockTracks.size,
                    demoMusicIsPlaying = true
                )
            }
        }
    }

    fun skipPrevious(context: Context? = null) {
        val real = _realMusicState.value
        val controller = resolveLiveMediaController(context)
        if (controller != null) {
            val handled = runCatching {
                controller.transportControls.skipToPrevious()
                true
            }.getOrDefault(false)
            if (handled) return
        }
        if (real.hasActiveSession) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return
        }
        if (_demoState.value.demoMusicPlaying) {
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
        val pkg = _realMusicState.value.packageName
        GlanceIntentLauncher.sendPendingIntentSafely(context, sessionActivity) {
            if (GlanceIntentLauncher.launchPackageOrIntent(context, null, pkg)) {
                return@sendPendingIntentSafely
            }
            val selector = runCatching {
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            }.getOrNull()
            if (GlanceIntentLauncher.launchPackageOrIntent(context, selector)) {
                return@sendPendingIntentSafely
            }
            val fallback = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MUSIC)
            }
            GlanceIntentLauncher.launchPackageOrIntent(context, fallback)
        }
    }

    fun openDeliveryOrder(context: Context, order: DeliveryGlanceState, onFallbackFailed: () -> Unit = {}) {
        GlanceIntentLauncher.sendPendingIntentSafely(context, order.contentIntent) {
            if (!GlanceIntentLauncher.launchPackageOrIntent(context, null, order.packageName)) {
                onFallbackFailed()
            }
        }
    }

    fun openMapsNavigation(context: Context, nav: MapsNavigationGlanceState, onFallbackFailed: () -> Unit = {}) {
        GlanceIntentLauncher.sendPendingIntentSafely(context, nav.contentIntent) {
            if (!GlanceIntentLauncher.launchPackageOrIntent(context, null, LauncherNotificationListenerService.MAPS_PACKAGE)) {
                onFallbackFailed()
            }
        }
    }

    fun getDemoMusicState(context: Context? = null): MusicGlanceState? {
        val demo = _demoState.value
        if (!demo.demoMusicPlaying) return null
        val (title, artist) = mockTracks[demo.demoMusicTrackIndex.coerceIn(0, mockTracks.lastIndex)]
        val demoPkgAndIcon: Pair<String, Bitmap?> = if (context != null) {
            val candidates = listOf(
                "com.google.android.apps.youtube.music",
                "com.spotify.music"
            )
            var found: Pair<String, Bitmap?> = "" to null
            for (pkg in candidates) {
                val (_, icon) = resolveAppInfo(context, pkg)
                if (icon != null) {
                    found = pkg to icon
                    break
                }
            }
            found
        } else {
            "" to null
        }
        return MusicGlanceState(
            title = title,
            artist = artist,
            packageName = demoPkgAndIcon.first,
            appName = "YT Music",
            appIcon = demoPkgAndIcon.second,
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
