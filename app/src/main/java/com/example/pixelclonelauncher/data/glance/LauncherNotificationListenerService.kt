package com.example.pixelclonelauncher.data.glance

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.pixelclonelauncher.data.notifications.NotificationBadgeStore
import com.example.pixelclonelauncher.data.notifications.NotificationPreviewItem
import com.example.pixelclonelauncher.data.notifications.PackageNotificationBadge
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.os.BundleCompat

/**
 * NotificationListenerService powering Live Delivery Orders (Swiggy, Zomato, Blinkit, Zepto, Uber),
 * Google Maps Turn-by-Turn Navigation, and MediaSessionManager Now Playing.
 * Stays safely idle when notification access isn't granted.
 */
class LauncherNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var trackedController: MediaController? = null

    private val deliveryKeywords = listOf(
        "arriving in", "picked up", "on the way", "out for delivery",
        "preparing your order", "order is being prepared", "being prepared",
        "order is ready", "order confirmed", "order placed", "packed your order",
        "dispatched", "driver is", "delivery partner", "reaching in", "en route"
    )
    private val etaRegex = Regex(
        """(?i)(arriving in\s+\d+\s*(?:mins?|minutes?|hr|hrs)|\b\d+\s*(?:mins?|minutes?)\b|\b\d+\s*hr(?:\s*\d+\s*min)?\b)"""
    )

    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val ctrl = trackedController
            val title = ctrl?.metadata?.let {
                it.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: it.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            }
            MediaControlDispatcher.onSessionStateObserved(
                packageName = ctrl?.packageName,
                newState = state?.state,
                newTitle = title
            )
            publishMusicFromController(ctrl)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val ctrl = trackedController
            val title = metadata?.let {
                it.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: it.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            }
            MediaControlDispatcher.onSessionStateObserved(
                packageName = ctrl?.packageName,
                newState = ctrl?.playbackState?.state,
                newTitle = title
            )
            publishMusicFromController(ctrl)
        }

        override fun onSessionDestroyed() {
            detachMediaController()
            refreshActiveMediaSessions()
        }
    }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            selectBestMediaController(controllers)
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        GlanceLiveBridge.setNotificationListenerConnected(true)
        NotificationBadgeStore.attachListener(this)

        scanAllActiveNotifications()

        runCatching {
            val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            mediaSessionManager = mgr
            val component = ComponentName(this, LauncherNotificationListenerService::class.java)
            mgr?.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            val initial = mgr?.getActiveSessions(component)
            selectBestMediaController(initial)
        }
    }

    override fun onListenerDisconnected() {
        detachMediaController()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        mediaSessionManager = null
        NotificationBadgeStore.detachListener(this)
        NotificationBadgeStore.clearAll()
        GlanceLiveBridge.setNotificationListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scanAllActiveNotifications()
        refreshActiveMediaSessions()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Re-scan immediately and exclude the removed key in case activeNotifications hasn't dropped it yet.
        val removedKey = sbn?.key
        scanAllActiveNotifications(excludedKey = removedKey)
        refreshActiveMediaSessions(excludedKey = removedKey)
    }

    private fun refreshActiveMediaSessions(excludedKey: String? = null) {
        val mgr = mediaSessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
        val fromManager = runCatching {
            val component = ComponentName(this, LauncherNotificationListenerService::class.java)
            mgr?.getActiveSessions(component).orEmpty()
        }.getOrDefault(emptyList())

        // Also pull MediaSession.Token directly from active media notifications as a resilient fallback.
        val notificationTokens = extractMediaControllersFromNotifications(excludedKey = excludedKey)
        val merged = LinkedHashMap<MediaSession.Token, MediaController>()
        for (c in fromManager) {
            merged[c.sessionToken] = c
        }
        for (c in notificationTokens) {
            merged.putIfAbsent(c.sessionToken, c)
        }
        selectBestMediaController(merged.values.toList(), excludedKey = excludedKey)
    }

    private fun extractMediaControllersFromNotifications(excludedKey: String? = null): List<MediaController> {
        val notifications = runCatching { activeNotifications }.getOrNull().orEmpty()
        val list = mutableListOf<MediaController>()
        for (sbn in notifications) {
            if (excludedKey != null && sbn.key == excludedKey) continue
            val extras = sbn.notification?.extras ?: continue
            val token = BundleCompat.getParcelable(
                extras,
                Notification.EXTRA_MEDIA_SESSION,
                MediaSession.Token::class.java
            ) ?: continue
            runCatching { MediaController(this, token) }.getOrNull()?.let { list.add(it) }
        }
        return list
    }

    private fun findMediaNotificationMetadata(
        packageName: String,
        excludedKey: String? = null
    ): Triple<PendingIntent?, PendingIntent?, Bitmap?> {
        val notifications = runCatching { activeNotifications }.getOrNull().orEmpty()
        val mediaSbn = notifications.firstOrNull { sbn ->
            (excludedKey == null || sbn.key != excludedKey) &&
                sbn.packageName == packageName &&
                (sbn.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
                    sbn.notification?.category == Notification.CATEGORY_TRANSPORT)
        } ?: notifications.firstOrNull { sbn ->
            (excludedKey == null || sbn.key != excludedKey) &&
                sbn.packageName == packageName &&
                sbn.notification?.actions?.any { action ->
                    val label = action.title?.toString()?.lowercase().orEmpty()
                    label.contains("pause") || label.contains("play") || label.contains("next")
                } == true
        } ?: return Triple(null, null, null)

        val smallIconBitmap = runCatching {
            mediaSbn.notification?.smallIcon?.loadDrawable(this)?.let { drawableToBitmap(it, 48) }
        }.getOrNull()

        val actions = mediaSbn.notification?.actions ?: return Triple(null, null, smallIconBitmap)
        var playPause: PendingIntent? = null
        var next: PendingIntent? = null
        for (action in actions) {
            val title = action.title?.toString()?.lowercase().orEmpty()
            val intent = action.actionIntent ?: continue
            if (playPause == null && (title.contains("pause") || title.contains("play") || title.contains("resume"))) {
                playPause = intent
            } else if (next == null && (title.contains("next") || title.contains("skip"))) {
                next = intent
            }
        }
        return Triple(playPause, next, smallIconBitmap)
    }

    private fun selectBestMediaController(
        controllers: List<MediaController>?,
        excludedKey: String? = null
    ) {
        if (controllers.isNullOrEmpty()) {
            detachMediaController()
            GlanceLiveBridge.updateMusicState(MusicGlanceState())
            return
        }

        // Prefer actively playing or buffering sessions first, then paused sessions that STILL
        // have an active notification (so cleared/dismissed media hides immediately).
        val activeNotifPackages = runCatching {
            activeNotifications
                ?.filter { excludedKey == null || it.key != excludedKey }
                ?.mapNotNull { it.packageName }
                ?.toSet()
        }.getOrNull().orEmpty()

        val best = controllers.firstOrNull { controller ->
            val st = controller.playbackState?.state
            (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) &&
                hasUsableMetadata(controller)
        } ?: controllers.firstOrNull { controller ->
            controller.playbackState?.state == PlaybackState.STATE_PAUSED &&
                controller.packageName in activeNotifPackages &&
                hasUsableMetadata(controller)
        }

        if (best == null) {
            detachMediaController()
            GlanceLiveBridge.updateMusicState(MusicGlanceState())
            return
        }

        if (trackedController?.sessionToken != best.sessionToken) {
            detachMediaController()
            trackedController = best
            runCatching { best.registerCallback(mediaCallback) }
        }
        GlanceLiveBridge.setActiveMediaController(best)
        publishMusicFromController(best, excludedKey = excludedKey)
    }

    private fun detachMediaController() {
        trackedController?.let { controller ->
            runCatching { controller.unregisterCallback(mediaCallback) }
        }
        trackedController = null
        GlanceLiveBridge.setActiveMediaController(null)
    }

    private fun hasUsableMetadata(controller: MediaController): Boolean {
        val meta = controller.metadata ?: return false
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        return !title.isNullOrBlank()
    }

    private fun publishMusicFromController(
        controller: MediaController?,
        excludedKey: String? = null
    ) {
        if (controller == null) {
            GlanceLiveBridge.updateMusicState(MusicGlanceState())
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        if (title.isBlank()) {
            GlanceLiveBridge.updateMusicState(MusicGlanceState())
            return
        }
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val state = controller.playbackState?.state
        val isPlayingOrBuffering = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        val isPaused = state == PlaybackState.STATE_PAUSED
        val pkg = controller.packageName.orEmpty()

        // Strictly hide Music Now Playing when stopped/none/destroyed or when paused without a live notification.
        if (!isPlayingOrBuffering && !isPaused) {
            GlanceLiveBridge.updateMusicState(MusicGlanceState())
            return
        }
        if (isPaused) {
            val hasLiveNotification = runCatching {
                activeNotifications?.any {
                    (excludedKey == null || it.key != excludedKey) && it.packageName == pkg
                } == true
            }.getOrDefault(false)
            if (!hasLiveNotification) {
                GlanceLiveBridge.updateMusicState(MusicGlanceState())
                return
            }
        }

        val (appName, appIcon) = GlanceLiveBridge.resolveAppInfo(this, pkg)
        val (playPauseIntent, skipNextIntent, smallIconBitmap) = findMediaNotificationMetadata(
            pkg,
            excludedKey = excludedKey
        )

        GlanceLiveBridge.updateMediaFallbackIntents(playPauseIntent, skipNextIntent)
        GlanceLiveBridge.updateMusicState(
            MusicGlanceState(
                title = title,
                artist = artist,
                packageName = pkg,
                appName = appName,
                appIcon = appIcon,
                fallbackSmallIcon = smallIconBitmap,
                albumArt = art,
                isPlaying = isPlayingOrBuffering,
                hasActiveSession = true,
                sessionToken = controller.sessionToken,
                playPauseIntent = playPauseIntent,
                skipNextIntent = skipNextIntent
            )
        )
    }

    private fun scanAllActiveNotifications(excludedKey: String? = null) {
        val notifications = runCatching { activeNotifications }.getOrNull().orEmpty()
        val rankingMap = runCatching { currentRanking }.getOrNull()
        val ranking = Ranking()
        val deliveries = mutableListOf<DeliveryGlanceState>()
        var mapsNav: MapsNavigationGlanceState? = null
        var clockTimer: ClockTimerGlanceState? = null
        val badgeItemsByPkg = LinkedHashMap<String, MutableList<NotificationPreviewItem>>()
        val ownPackage = packageName

        for (sbn in notifications) {
            if (excludedKey != null && sbn.key == excludedKey) continue
            val pkg = sbn.packageName ?: continue
            val notification = sbn.notification ?: continue

            if (pkg == MAPS_PACKAGE) {
                val parsed = parseMapsNavigation(notification)
                if (parsed != null && mapsNav == null) {
                    mapsNav = parsed
                }
            } else if (pkg in DELIVERY_PACKAGES) {
                val parsed = parseDeliveryNotification(sbn, notification, pkg)
                if (parsed != null) {
                    deliveries.add(parsed)
                }
            } else if (pkg in CLOCK_PACKAGES ||
                notification.category == Notification.CATEGORY_ALARM ||
                notification.category == Notification.CATEGORY_STOPWATCH
            ) {
                val parsedTimer = parseClockTimerNotification(sbn, notification, pkg)
                if (parsedTimer != null && (clockTimer == null || parsedTimer.isRingingAlarm)) {
                    clockTimer = parsedTimer
                }
            }

            // Strict Stock Pixel Badge Filtering (No Spam Dots)
            if (pkg == ownPackage) continue
            val flags = notification.flags
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
            if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) continue
            if ((flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) continue

            if (rankingMap != null && rankingMap.getRanking(sbn.key, ranking)) {
                if (!ranking.canShowBadge() || ranking.isSuspended) continue
            }

            val fields = extractTextFields(notification)
            val previewTitle = fields.title
                .ifBlank { notification.extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty() }
                .ifBlank { fields.ticker }
            val previewText = fields.bigText
                .ifBlank { fields.text }
                .ifBlank { fields.subText }
                .ifBlank { fields.infoText }
            if (previewTitle.isBlank() && previewText.isBlank()) continue

            val preview = NotificationPreviewItem(
                key = sbn.key,
                title = previewTitle.ifBlank { previewText },
                text = if (previewTitle.isBlank()) "" else previewText,
                postTime = sbn.postTime,
                contentIntent = notification.contentIntent,
                isClearable = sbn.isClearable
            )
            badgeItemsByPkg.getOrPut(pkg) { mutableListOf() }.add(preview)
        }

        val badgesMap = LinkedHashMap<String, PackageNotificationBadge>(badgeItemsByPkg.size)
        for ((pkg, items) in badgeItemsByPkg) {
            val sorted = items.sortedByDescending { it.postTime }
            badgesMap[pkg] = PackageNotificationBadge(
                packageName = pkg,
                count = sorted.size,
                previews = sorted
            )
        }

        deliveries.sortByDescending { it.postTimeMillis }
        GlanceLiveBridge.updateDeliveryOrders(deliveries)
        GlanceLiveBridge.updateMapsNavigation(mapsNav)
        GlanceLiveBridge.updateClockTimer(clockTimer)
        NotificationBadgeStore.updateBadges(badgesMap)
    }

    private fun extractTextFields(notification: Notification): ExtractedFields {
        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val infoText = extras?.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim().orEmpty()
        val ticker = notification.tickerText?.toString()?.trim().orEmpty()
        return ExtractedFields(title, text, bigText, subText, infoText, ticker)
    }

    private data class ExtractedFields(
        val title: String,
        val text: String,
        val bigText: String,
        val subText: String,
        val infoText: String,
        val ticker: String
    ) {
        val combinedLower: String get() = "$title $text $bigText $subText $infoText $ticker".lowercase()
    }

    private fun parseMapsNavigation(notification: Notification): MapsNavigationGlanceState? {
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isNavCategory = notification.category == Notification.CATEGORY_NAVIGATION
        if (!isOngoing && !isNavCategory) return null

        val fields = extractTextFields(notification)
        val primary = fields.title.ifBlank { fields.bigText }.ifBlank { fields.text }.ifBlank { fields.ticker }
        val secondary = when {
            fields.title.isNotBlank() && fields.text.isNotBlank() -> fields.text
            fields.title.isNotBlank() && fields.bigText.isNotBlank() -> fields.bigText
            else -> fields.infoText
        }
        val eta = fields.subText.ifBlank { fields.infoText }.takeIf { it.isNotBlank() }
        if (primary.isBlank() && secondary.isBlank()) return null

        val iconBitmap = extractNotificationIconBitmap(notification)
        val previewPicture = extractNotificationPicture(this, notification)
        return MapsNavigationGlanceState(
            instruction = primary.ifBlank { secondary },
            details = if (primary.isBlank()) "" else secondary,
            etaText = eta,
            maneuverIcon = iconBitmap,
            previewBitmap = previewPicture,
            contentIntent = notification.contentIntent
        )
    }

    private fun parseClockTimerNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        pkg: String
    ): ClockTimerGlanceState? {
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isAlarmCat = notification.category == Notification.CATEGORY_ALARM
        val isStopwatchCat = notification.category == Notification.CATEGORY_STOPWATCH
        val fields = extractTextFields(notification)
        val combined = fields.combinedLower
        val looksLikeTimerOrAlarm = isAlarmCat ||
            isStopwatchCat ||
            combined.contains("timer") ||
            combined.contains("stopwatch") ||
            combined.contains("alarm") ||
            combined.contains("snooz")
        if (!looksLikeTimerOrAlarm) return null
        if (!isOngoing && !isAlarmCat && !isStopwatchCat && !combined.contains("snooz")) return null

        val primaryLabel = fields.title.ifBlank { fields.text }.ifBlank { "Clock" }
        val detail = when {
            fields.title.isNotBlank() && fields.text.isNotBlank() -> fields.text
            fields.subText.isNotBlank() -> fields.subText
            else -> ""
        }
        return ClockTimerGlanceState(
            key = sbn.key,
            packageName = pkg,
            label = primaryLabel,
            detail = detail,
            isRingingAlarm = isAlarmCat && !combined.contains("upcoming"),
            contentIntent = notification.contentIntent,
            postTimeMillis = sbn.postTime
        )
    }

    private fun parseDeliveryNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        pkg: String
    ): DeliveryGlanceState? {
        val extras = notification.extras ?: return null
        val fields = extractTextFields(notification)

        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progressVal = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val hasProgress = progressMax > 0
        val hasTrackingKeyword = deliveryKeywords.any { fields.combinedLower.contains(it) }

        if (!isOngoing && !hasProgress && !hasTrackingKeyword) return null
        val primaryTitle = fields.title.ifBlank { fields.ticker }
        val statusText = fields.bigText.ifBlank { fields.text }.ifBlank { fields.subText }.ifBlank { fields.infoText }
        if (primaryTitle.isBlank() && statusText.isBlank()) return null

        val normalizedProgress = if (hasProgress) {
            (progressVal.toFloat() / progressMax.toFloat()).coerceIn(0f, 1f)
        } else {
            -1f
        }
        val etaMatch = etaRegex.find(
            "${fields.title} $statusText ${fields.subText} ${fields.infoText}"
        )?.value?.trim()

        val brand = DeliveryBrand.fromPackage(pkg)
        val previewPicture = extractNotificationPicture(this, notification)
        return DeliveryGlanceState(
            key = sbn.key,
            packageName = pkg,
            brand = brand,
            title = primaryTitle.ifBlank { "${brand.displayName} order" },
            statusText = statusText,
            etaText = etaMatch,
            progress = normalizedProgress,
            contentIntent = notification.contentIntent,
            previewBitmap = previewPicture,
            postTimeMillis = sbn.postTime
        )
    }

    /**
     * Extracts a real notification big picture (if attached) across EXTRA_PICTURE_ICON,
     * EXTRA_PICTURE, and EXTRA_LARGE_ICON_BIG, scaled down to max 240px wide to keep memory tiny.
     */
    private fun extractNotificationPicture(context: Context, notification: Notification): Bitmap? {
        val extras = notification.extras ?: return null
        return runCatching {
            val pictureIcon: Icon? = BundleCompat.getParcelable(
                extras,
                Notification.EXTRA_PICTURE_ICON,
                Icon::class.java
            )
            val fromIcon = pictureIcon?.loadDrawable(context)?.let { drawableToBitmap(it, 240) }
            val rawBitmap = fromIcon ?: (
                BundleCompat.getParcelable(extras, Notification.EXTRA_PICTURE, Bitmap::class.java)
                    ?: BundleCompat.getParcelable(extras, Notification.EXTRA_LARGE_ICON_BIG, Bitmap::class.java)
                )
            rawBitmap?.let { scaleDownMaxWidth(it, 240) }
        }.getOrNull()
    }

    private fun scaleDownMaxWidth(bitmap: Bitmap, maxWidthPx: Int): Bitmap {
        if (bitmap.width <= maxWidthPx || bitmap.width <= 0 || bitmap.height <= 0) return bitmap
        val ratio = maxWidthPx.toFloat() / bitmap.width.toFloat()
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return bitmap.scale(maxWidthPx, targetH, filter = true)
    }

    private fun extractNotificationIconBitmap(notification: Notification): Bitmap? {
        return runCatching {
            val large: Icon? = notification.getLargeIcon()
            val small: Icon? = notification.smallIcon
            val drawable: Drawable? = large?.loadDrawable(this) ?: small?.loadDrawable(this)
            drawable?.let { drawableToBitmap(it, 72) }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else sizePx
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else sizePx
        val bitmap = createBitmap(width.coerceAtMost(128), height.coerceAtMost(128))
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        const val MAPS_PACKAGE = "com.google.android.apps.maps"
        val CLOCK_PACKAGES = setOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock",
            "com.coloros.alarmclock",
            "com.oplus.alarmclock"
        )
        val DELIVERY_PACKAGES = setOf(
            "in.swiggy.android",
            "com.application.zomato",
            "com.grofers.customerapp",
            "com.zeptoconsumerapp",
            "com.ubercab"
        )

        fun isNotificationAccessEnabled(context: Context): Boolean {
            return runCatching {
                val flat = Settings.Secure.getString(
                    context.contentResolver,
                    "enabled_notification_listeners"
                ) ?: return false
                val expected = ComponentName(context, LauncherNotificationListenerService::class.java)
                flat.split(":").any { entry ->
                    val parsed = ComponentName.unflattenFromString(entry)
                    parsed != null &&
                        parsed.packageName == expected.packageName &&
                        parsed.className == expected.className
                }
            }.getOrDefault(false)
        }

        /**
         * Safely asks Android to rebind the NotificationListenerService when access is granted
         * but the service hasn't bound yet (e.g. after returning from Settings on ON_RESUME).
         */
        fun requestRebindIfEnabled(context: Context) {
            if (!isNotificationAccessEnabled(context)) return
            if (GlanceLiveBridge.isNotificationListenerConnected.value) return
            runCatching {
                val component = ComponentName(context, LauncherNotificationListenerService::class.java)
                requestRebind(component)
            }
        }
    }
}
