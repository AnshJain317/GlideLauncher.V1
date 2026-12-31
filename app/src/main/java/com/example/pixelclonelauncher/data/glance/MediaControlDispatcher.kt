package com.example.pixelclonelauncher.data.glance

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Pure descriptor of a media session used for deterministic, unit-testable controller selection.
 */
data class MediaSessionCandidate(
    val packageName: String,
    val playbackState: Int?,
    val hasMetadata: Boolean = true
)

enum class PlayPauseCommand {
    PAUSE,
    PLAY,
    MEDIA_BUTTON
}

enum class MediaControlRoute {
    ACTIVE_SESSION_CONTROLLER,
    TOKEN_CONTROLLER,
    MEDIA_BUTTON_EVENT,
    AUDIO_MANAGER_KEY_EVENT,
    NOTIFICATION_ACTION_PENDING_INTENT,
    NONE
}

enum class MediaBadgeVisual {
    APP_ICON,
    NOTIFICATION_SMALL_ICON,
    MUSIC_NOTE_VECTOR
}

data class MediaControlDispatchOutcome(
    val handled: Boolean,
    val route: MediaControlRoute
)

@Immutable
data class MediaActionDiagnostic(
    val action: String,
    val targetPackage: String,
    val activeSessionCount: Int,
    val tierSucceeded: String,
    val status: String,
    val exceptionSummary: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Snapshot of media state taken immediately before dispatching a command so the verify-and-escalate
 * loop can detect whether the player actually responded.
 */
data class MediaStateSnapshot(
    val packageName: String,
    val playbackState: Int?,
    val trackTitle: String
)

/**
 * Bulletproof fresh-lookup media control dispatcher for the At a Glance Music Widget.
 *
 * Keeps instant `transportControls` for Spotify, YouTube, YouTube Music, and Cast/TV while adding
 * a non-destructive verify-and-escalate chain for players like Apple Music (`com.apple.android.music`)
 * that silently drop `transportControls` calls without throwing an exception:
 * 1. Call `controller.transportControls.pause()` / `play()` / `skipToNext()`.
 * 2. After ~300 ms, ONLY if `MediaController.Callback` has NOT reported a state/metadata change,
 *    send paired `ACTION_DOWN` + `ACTION_UP` via `controller.dispatchMediaButtonEvent(...)`.
 * 3. After ~250 ms, ONLY if still unchanged, send paired `ACTION_DOWN` + `ACTION_UP` via
 *    `AudioManager.dispatchMediaKeyEvent(...)` and try any matching `Notification.Action.actionIntent`.
 * 4. Cancel pending escalation immediately the moment `MediaController.Callback` confirms change.
 */
object MediaControlDispatcher {
    const val TAG = "GlideMedia"
    const val ESCALATION_STEP_1_DELAY_MS = 300L
    const val ESCALATION_STEP_2_DELAY_MS = 250L

    private val escalationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var activeEscalationJob: Job? = null

    @Volatile
    private var activeSnapshot: MediaStateSnapshot? = null

    private val _lastDiagnostic = MutableStateFlow<MediaActionDiagnostic?>(null)
    val lastDiagnostic: StateFlow<MediaActionDiagnostic?> = _lastDiagnostic.asStateFlow()

    /**
     * Ranks matching sessions by state:
     * `STATE_PLAYING` > `STATE_BUFFERING` > `STATE_PAUSED` > non-empty metadata.
     * Falls back to other active sessions only when [targetPackageName] is blank or unmatched.
     */
    fun selectBestSessionIndex(
        candidates: List<MediaSessionCandidate>,
        targetPackageName: String
    ): Int {
        if (candidates.isEmpty()) return -1

        fun rankCandidate(candidate: MediaSessionCandidate): Int {
            val stateRank = when (candidate.playbackState) {
                PlaybackState.STATE_PLAYING -> 400
                PlaybackState.STATE_BUFFERING -> 300
                PlaybackState.STATE_PAUSED -> 200
                else -> 100
            }
            val metaRank = if (candidate.hasMetadata) 10 else 0
            return stateRank + metaRank
        }

        if (targetPackageName.isNotBlank()) {
            var bestMatchIdx = -1
            var bestMatchRank = -1
            for (i in candidates.indices) {
                val c = candidates[i]
                if (c.packageName == targetPackageName) {
                    val r = rankCandidate(c)
                    if (r > bestMatchRank) {
                        bestMatchRank = r
                        bestMatchIdx = i
                    }
                }
            }
            if (bestMatchIdx >= 0) return bestMatchIdx
        }

        val playingStates = setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING)
        val activeStates = setOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_PAUSED
        )

        val anyPlaying = candidates.indexOfFirst { it.playbackState in playingStates }
        if (anyPlaying >= 0) return anyPlaying

        val anyActive = candidates.indexOfFirst { it.playbackState in activeStates }
        if (anyActive >= 0) return anyActive

        return if (targetPackageName.isBlank()) 0 else -1
    }

    /**
     * Decides whether a Play/Pause tap should send pause(), play(), or a media button event.
     */
    fun resolvePlayPauseCommand(playbackState: Int?): PlayPauseCommand = when (playbackState) {
        null -> PlayPauseCommand.MEDIA_BUTTON
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> PlayPauseCommand.PAUSE
        else -> PlayPauseCommand.PLAY
    }

    /**
     * Resolves which visual should populate the playing-app badge (or fallback tile).
     */
    fun resolveBadgeVisual(
        hasAppIcon: Boolean,
        hasNotificationSmallIcon: Boolean
    ): MediaBadgeVisual = when {
        hasAppIcon -> MediaBadgeVisual.APP_ICON
        hasNotificationSmallIcon -> MediaBadgeVisual.NOTIFICATION_SMALL_ICON
        else -> MediaBadgeVisual.MUSIC_NOTE_VECTOR
    }

    /**
     * Executes the prioritized fallback chain purely over lambdas so ordering and short-circuiting
     * can be unit-tested on the JVM.
     */
    fun executeFallbackChain(
        tryActiveSessionController: () -> Boolean,
        tryTokenController: () -> Boolean,
        tryPendingIntent: () -> Boolean,
        tryAudioManagerKey: () -> Boolean
    ): MediaControlDispatchOutcome {
        if (tryActiveSessionController()) {
            return MediaControlDispatchOutcome(true, MediaControlRoute.ACTIVE_SESSION_CONTROLLER)
        }
        if (tryTokenController()) {
            return MediaControlDispatchOutcome(true, MediaControlRoute.TOKEN_CONTROLLER)
        }
        if (tryPendingIntent()) {
            return MediaControlDispatchOutcome(true, MediaControlRoute.NOTIFICATION_ACTION_PENDING_INTENT)
        }
        if (tryAudioManagerKey()) {
            return MediaControlDispatchOutcome(true, MediaControlRoute.AUDIO_MANAGER_KEY_EVENT)
        }
        return MediaControlDispatchOutcome(false, MediaControlRoute.NONE)
    }

    /**
     * Pure suspend verify-and-escalate engine testable with fake delays on the JVM.
     */
    suspend fun runVerifyAndEscalateChain(
        step1DelayMs: Long = ESCALATION_STEP_1_DELAY_MS,
        step2DelayMs: Long = ESCALATION_STEP_2_DELAY_MS,
        hasStateChanged: () -> Boolean,
        tryControllerMediaButton: () -> Boolean,
        tryAudioManagerAndPendingIntent: () -> Boolean,
        onDiagnosticUpdate: (tier: String, status: String) -> Unit = { _, _ -> }
    ): MediaControlRoute {
        delay(step1DelayMs)
        if (hasStateChanged()) {
            onDiagnosticUpdate("Tier 1: transportControls", "Confirmed")
            return MediaControlRoute.ACTIVE_SESSION_CONTROLLER
        }

        val btnOk = tryControllerMediaButton()
        onDiagnosticUpdate(
            "Tier 2: dispatchMediaButtonEvent",
            if (btnOk) "Sent (verifying)" else "Ignored/Failed"
        )

        delay(step2DelayMs)
        if (hasStateChanged()) {
            onDiagnosticUpdate("Tier 2: dispatchMediaButtonEvent", "Confirmed")
            return MediaControlRoute.MEDIA_BUTTON_EVENT
        }

        val sysOk = tryAudioManagerAndPendingIntent()
        onDiagnosticUpdate(
            "Tier 3: AudioManager / PendingIntent",
            if (sysOk) "Sent" else "Failed"
        )
        return if (sysOk) MediaControlRoute.AUDIO_MANAGER_KEY_EVENT else MediaControlRoute.NONE
    }

    /**
     * Called from `LauncherNotificationListenerService`'s `MediaController.Callback` whenever
     * playback state or metadata changes. Cancels any pending escalation immediately to guarantee
     * zero double-toggling.
     */
    fun onSessionStateObserved(
        packageName: String?,
        newState: Int?,
        newTitle: String?
    ) {
        val snap = activeSnapshot ?: return
        if (packageName != null && snap.packageName.isNotBlank() && packageName != snap.packageName) {
            return
        }
        val stateChanged = newState != null && newState != snap.playbackState
        val titleChanged = !newTitle.isNullOrBlank() && newTitle != snap.trackTitle
        if (stateChanged || titleChanged) {
            activeEscalationJob?.cancel()
            activeEscalationJob = null
            activeSnapshot = null
            val currentDiag = _lastDiagnostic.value
            if (currentDiag != null && currentDiag.targetPackage == snap.packageName) {
                _lastDiagnostic.value = currentDiag.copy(
                    status = "Confirmed by callback",
                    timestampMs = System.currentTimeMillis()
                )
            }
        }
    }

    fun clearDiagnostic() {
        _lastDiagnostic.value = null
    }

    fun dispatchPlayPause(
        context: Context?,
        musicState: MusicGlanceState,
        storedToken: MediaSession.Token?,
        fallbackPlayPauseIntent: PendingIntent?,
        onControllerResolved: (MediaController) -> Unit = {}
    ): MediaControlDispatchOutcome {
        cancelPendingEscalation()
        val appCtx = context?.applicationContext
        val targetPkg = musicState.packageName
        val pending = musicState.playPauseIntent ?: fallbackPlayPauseIntent
        val token = musicState.sessionToken ?: storedToken
        var sessionCount = 0
        var lastError: String? = null
        var resolvedController: MediaController? = null

        val queryResult = queryFreshActiveControllerWithCount(appCtx, targetPkg)
        sessionCount = queryResult.second
        resolvedController = queryResult.first

        val controller = resolvedController ?: run {
            val ctx = appCtx
            if (ctx != null && token != null) {
                runCatching { MediaController(ctx, token) }
                    .onFailure { lastError = it.javaClass.simpleName + ": " + it.message }
                    .getOrNull()
            } else {
                null
            }
        }

        if (controller != null) {
            onControllerResolved(controller)
            val preState = runCatching { controller.playbackState?.state }.getOrNull()
            val preTitle = extractTitle(controller) ?: musicState.title
            val snapshot = MediaStateSnapshot(targetPkg, preState, preTitle)
            val command = resolvePlayPauseCommand(preState)

            val transportSent = sendPlayPauseToController(
                controller = controller,
                uiThinksPlaying = musicState.isPlaying,
                source = if (resolvedController != null) "MediaSessionManager" else "SessionToken",
                onError = { lastError = it }
            )

            publishDiagnostic(
                action = "Play/Pause ($command)",
                targetPackage = targetPkg,
                activeSessionCount = sessionCount,
                tierSucceeded = if (transportSent) "Tier 1: transportControls" else "Tier 1 failed",
                status = if (transportSent) "Dispatched (watching)" else "Escalating",
                exceptionSummary = lastError
            )

            scheduleEscalation(
                snapshot = snapshot,
                actionLabel = "Play/Pause",
                activeSessionCount = sessionCount,
                controller = controller,
                primaryKeyCode = when (command) {
                    PlayPauseCommand.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
                    PlayPauseCommand.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
                    PlayPauseCommand.MEDIA_BUTTON -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                },
                fallbackKeyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                appCtx = appCtx,
                pendingIntent = pending
            )

            return MediaControlDispatchOutcome(
                handled = true,
                route = if (resolvedController != null) {
                    MediaControlRoute.ACTIVE_SESSION_CONTROLLER
                } else {
                    MediaControlRoute.TOKEN_CONTROLLER
                }
            )
        }

        val outcome = executeFallbackChain(
            tryActiveSessionController = { false },
            tryTokenController = { false },
            tryPendingIntent = { sendPendingIntent(pending, "PlayPause") },
            tryAudioManagerKey = {
                dispatchAudioManagerMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "PlayPause")
            }
        )
        publishDiagnostic(
            action = "Play/Pause",
            targetPackage = targetPkg,
            activeSessionCount = sessionCount,
            tierSucceeded = outcome.route.name,
            status = if (outcome.handled) "Fallback dispatched" else "No active route",
            exceptionSummary = lastError
        )
        return outcome
    }

    fun dispatchSkipNext(
        context: Context?,
        musicState: MusicGlanceState,
        storedToken: MediaSession.Token?,
        fallbackSkipNextIntent: PendingIntent?,
        onControllerResolved: (MediaController) -> Unit = {}
    ): MediaControlDispatchOutcome {
        cancelPendingEscalation()
        val appCtx = context?.applicationContext
        val targetPkg = musicState.packageName
        val pending = musicState.skipNextIntent ?: fallbackSkipNextIntent
        val token = musicState.sessionToken ?: storedToken
        var lastError: String? = null

        val (activeController, sessionCount) = queryFreshActiveControllerWithCount(appCtx, targetPkg)
        val controller = activeController ?: run {
            val ctx = appCtx
            if (ctx != null && token != null) {
                runCatching { MediaController(ctx, token) }
                    .onFailure { lastError = it.javaClass.simpleName + ": " + it.message }
                    .getOrNull()
            } else {
                null
            }
        }

        if (controller != null) {
            onControllerResolved(controller)
            val preState = runCatching { controller.playbackState?.state }.getOrNull()
            val preTitle = extractTitle(controller) ?: musicState.title
            val snapshot = MediaStateSnapshot(targetPkg, preState, preTitle)

            val transportSent = sendSkipNextToController(
                controller = controller,
                source = if (activeController != null) "MediaSessionManager" else "SessionToken",
                onError = { lastError = it }
            )

            publishDiagnostic(
                action = "SkipNext",
                targetPackage = targetPkg,
                activeSessionCount = sessionCount,
                tierSucceeded = if (transportSent) "Tier 1: transportControls" else "Tier 1 failed",
                status = if (transportSent) "Dispatched (watching)" else "Escalating",
                exceptionSummary = lastError
            )

            scheduleEscalation(
                snapshot = snapshot,
                actionLabel = "SkipNext",
                activeSessionCount = sessionCount,
                controller = controller,
                primaryKeyCode = KeyEvent.KEYCODE_MEDIA_NEXT,
                fallbackKeyCode = KeyEvent.KEYCODE_MEDIA_NEXT,
                appCtx = appCtx,
                pendingIntent = pending
            )

            return MediaControlDispatchOutcome(
                handled = true,
                route = if (activeController != null) {
                    MediaControlRoute.ACTIVE_SESSION_CONTROLLER
                } else {
                    MediaControlRoute.TOKEN_CONTROLLER
                }
            )
        }

        val outcome = executeFallbackChain(
            tryActiveSessionController = { false },
            tryTokenController = { false },
            tryPendingIntent = { sendPendingIntent(pending, "SkipNext") },
            tryAudioManagerKey = {
                dispatchAudioManagerMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_NEXT, "SkipNext")
            }
        )
        publishDiagnostic(
            action = "SkipNext",
            targetPackage = targetPkg,
            activeSessionCount = sessionCount,
            tierSucceeded = outcome.route.name,
            status = if (outcome.handled) "Fallback dispatched" else "No active route",
            exceptionSummary = lastError
        )
        return outcome
    }

    fun dispatchSkipPrevious(
        context: Context?,
        musicState: MusicGlanceState,
        storedToken: MediaSession.Token?,
        onControllerResolved: (MediaController) -> Unit = {}
    ): MediaControlDispatchOutcome {
        val appCtx = context?.applicationContext
        val targetPkg = musicState.packageName
        val token = musicState.sessionToken ?: storedToken
        val (activeController, sessionCount) = queryFreshActiveControllerWithCount(appCtx, targetPkg)

        val outcome = executeFallbackChain(
            tryActiveSessionController = {
                val controller = activeController ?: return@executeFallbackChain false
                onControllerResolved(controller)
                runCatching {
                    controller.transportControls.skipToPrevious()
                    Log.d(TAG, "skipToPrevious via MediaSessionManager (${controller.packageName})")
                    true
                }.getOrDefault(false)
            },
            tryTokenController = {
                val ctx = appCtx ?: return@executeFallbackChain false
                val sessionToken = token ?: return@executeFallbackChain false
                val controller = runCatching { MediaController(ctx, sessionToken) }.getOrNull()
                    ?: return@executeFallbackChain false
                onControllerResolved(controller)
                runCatching {
                    controller.transportControls.skipToPrevious()
                    Log.d(TAG, "skipToPrevious via SessionToken (${controller.packageName})")
                    true
                }.getOrDefault(false)
            },
            tryPendingIntent = { false },
            tryAudioManagerKey = {
                dispatchAudioManagerMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "SkipPrevious")
            }
        )
        publishDiagnostic(
            action = "SkipPrevious",
            targetPackage = targetPkg,
            activeSessionCount = sessionCount,
            tierSucceeded = outcome.route.name,
            status = if (outcome.handled) "Dispatched" else "No active route"
        )
        return outcome
    }

    private fun scheduleEscalation(
        snapshot: MediaStateSnapshot,
        actionLabel: String,
        activeSessionCount: Int,
        controller: MediaController,
        primaryKeyCode: Int,
        fallbackKeyCode: Int,
        appCtx: Context?,
        pendingIntent: PendingIntent?
    ) {
        activeSnapshot = snapshot
        activeEscalationJob = escalationScope.launch {
            runVerifyAndEscalateChain(
                step1DelayMs = ESCALATION_STEP_1_DELAY_MS,
                step2DelayMs = ESCALATION_STEP_2_DELAY_MS,
                hasStateChanged = {
                    val liveState = runCatching { controller.playbackState?.state }.getOrNull()
                    val liveTitle = extractTitle(controller)
                    activeSnapshot == null ||
                        (liveState != null && liveState != snapshot.playbackState) ||
                        (!liveTitle.isNullOrBlank() && liveTitle != snapshot.trackTitle)
                },
                tryControllerMediaButton = {
                    val primaryOk = sendMediaButtonEventPair(controller, primaryKeyCode)
                    if (primaryOk || primaryKeyCode == fallbackKeyCode) {
                        primaryOk
                    } else {
                        sendMediaButtonEventPair(controller, fallbackKeyCode)
                    }
                },
                tryAudioManagerAndPendingIntent = {
                    val audioOk = dispatchAudioManagerMediaKey(appCtx, fallbackKeyCode, actionLabel)
                    val intentOk = sendPendingIntent(pendingIntent, actionLabel)
                    audioOk || intentOk
                },
                onDiagnosticUpdate = { tier, status ->
                    publishDiagnostic(
                        action = actionLabel,
                        targetPackage = snapshot.packageName,
                        activeSessionCount = activeSessionCount,
                        tierSucceeded = tier,
                        status = status
                    )
                }
            )
            if (activeSnapshot == snapshot) {
                activeSnapshot = null
            }
        }
    }

    private fun cancelPendingEscalation() {
        activeEscalationJob?.cancel()
        activeEscalationJob = null
        activeSnapshot = null
    }

    private fun publishDiagnostic(
        action: String,
        targetPackage: String,
        activeSessionCount: Int,
        tierSucceeded: String,
        status: String,
        exceptionSummary: String? = null
    ) {
        val diag = MediaActionDiagnostic(
            action = action,
            targetPackage = targetPackage.ifBlank { "unknown" },
            activeSessionCount = activeSessionCount,
            tierSucceeded = tierSucceeded,
            status = status,
            exceptionSummary = exceptionSummary
        )
        _lastDiagnostic.value = diag
        Log.d(
            TAG,
            "diag action=${diag.action} pkg=${diag.targetPackage} sessions=${diag.activeSessionCount} tier=${diag.tierSucceeded} status=${diag.status} err=${diag.exceptionSummary}"
        )
    }

    private fun extractTitle(controller: MediaController): String? {
        val meta = runCatching { controller.metadata }.getOrNull() ?: return null
        return meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
    }

    private fun queryFreshActiveControllerWithCount(
        context: Context?,
        targetPkg: String
    ): Pair<MediaController?, Int> {
        val ctx = context ?: return null to 0
        val manager = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return null to 0
        val component = ComponentName(ctx, LauncherNotificationListenerService::class.java)
        val sessions = try {
            manager.getActiveSessions(component)
        } catch (se: SecurityException) {
            Log.d(TAG, "getActiveSessions SecurityException: ${se.message}")
            return null to 0
        } catch (t: Throwable) {
            Log.d(TAG, "getActiveSessions error: ${t.message}")
            return null to 0
        }
        val matchingCount = if (targetPkg.isNotBlank()) {
            sessions.count { it.packageName == targetPkg }
        } else {
            sessions.size
        }
        val candidates = sessions.map { controller ->
            val state = runCatching { controller.playbackState?.state }.getOrNull()
            val hasMeta = !extractTitle(controller).isNullOrBlank()
            MediaSessionCandidate(
                packageName = controller.packageName.orEmpty(),
                playbackState = state,
                hasMetadata = hasMeta
            )
        }
        val idx = selectBestSessionIndex(candidates, targetPkg)
        if (idx !in sessions.indices) {
            Log.d(TAG, "No matching active session for pkg=$targetPkg (total=${sessions.size})")
            return null to matchingCount
        }
        return sessions[idx] to matchingCount
    }

    private fun sendPlayPauseToController(
        controller: MediaController,
        uiThinksPlaying: Boolean,
        source: String,
        onError: (String) -> Unit
    ): Boolean {
        val liveState = runCatching { controller.playbackState?.state }.getOrNull()
        val command = resolvePlayPauseCommand(liveState)
        Log.d(TAG, "Play/Pause via $source pkg=${controller.packageName} liveState=$liveState command=$command")

        val transportOk = when (command) {
            PlayPauseCommand.PAUSE -> runCatching {
                controller.transportControls.pause()
                true
            }.onFailure {
                val msg = "pause() failed: ${it.message}"
                Log.d(TAG, msg)
                onError(msg)
            }.getOrDefault(false)

            PlayPauseCommand.PLAY -> runCatching {
                controller.transportControls.play()
                true
            }.onFailure {
                val msg = "play() failed: ${it.message}"
                Log.d(TAG, msg)
                onError(msg)
            }.getOrDefault(false)

            PlayPauseCommand.MEDIA_BUTTON -> {
                val buttonOk = sendMediaButtonEventPair(controller, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                if (buttonOk) {
                    true
                } else {
                    runCatching {
                        if (uiThinksPlaying) {
                            controller.transportControls.pause()
                        } else {
                            controller.transportControls.play()
                        }
                        true
                    }.onFailure { onError("mediaButton/transport failed: ${it.message}") }
                        .getOrDefault(false)
                }
            }
        }
        if (transportOk) return true
        return sendMediaButtonEventPair(controller, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    private fun sendSkipNextToController(
        controller: MediaController,
        source: String,
        onError: (String) -> Unit
    ): Boolean {
        Log.d(TAG, "SkipNext via $source pkg=${controller.packageName}")
        val transportOk = runCatching {
            controller.transportControls.skipToNext()
            true
        }.onFailure {
            val msg = "skipToNext() failed: ${it.message}"
            Log.d(TAG, msg)
            onError(msg)
        }.getOrDefault(false)
        if (transportOk) return true
        return sendMediaButtonEventPair(controller, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    private fun sendMediaButtonEventPair(controller: MediaController, keyCode: Int): Boolean {
        return runCatching {
            val now = SystemClock.uptimeMillis()
            val downOk = controller.dispatchMediaButtonEvent(
                KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
            )
            val upOk = controller.dispatchMediaButtonEvent(
                KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
            )
            Log.d(TAG, "controller.dispatchMediaButtonEvent($keyCode) down=$downOk up=$upOk")
            downOk || upOk
        }.onFailure {
            Log.d(TAG, "dispatchMediaButtonEvent failed: ${it.message}")
        }.getOrDefault(false)
    }

    private fun sendPendingIntent(pendingIntent: PendingIntent?, label: String): Boolean {
        if (pendingIntent == null) return false
        return runCatching {
            pendingIntent.send()
            Log.d(TAG, "$label dispatched via Notification.Action PendingIntent")
            true
        }.onFailure {
            Log.d(TAG, "$label PendingIntent send failed: ${it.message}")
        }.getOrDefault(false)
    }

    private fun dispatchAudioManagerMediaKey(context: Context?, keyCode: Int, label: String): Boolean {
        val ctx = context ?: return false
        return runCatching {
            val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false
            val now = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            Log.d(TAG, "$label dispatched via AudioManager media key ($keyCode)")
            true
        }.onFailure {
            Log.d(TAG, "$label AudioManager dispatch failed: ${it.message}")
        }.getOrDefault(false)
    }
}
