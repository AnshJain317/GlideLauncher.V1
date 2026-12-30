package com.example.pixelclonelauncher.data.glance

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

/**
 * Pure descriptor of a media session used for deterministic, unit-testable controller selection.
 */
data class MediaSessionCandidate(
    val packageName: String,
    val playbackState: Int?
)

enum class PlayPauseCommand {
    PAUSE,
    PLAY,
    MEDIA_BUTTON
}

enum class MediaControlRoute {
    ACTIVE_SESSION_CONTROLLER,
    TOKEN_CONTROLLER,
    NOTIFICATION_ACTION_PENDING_INTENT,
    AUDIO_MANAGER_KEY_EVENT,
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

/**
 * Bulletproof fresh-lookup media control dispatcher for the At a Glance Music Widget.
 *
 * Priority chain on every Play/Pause or Next tap:
 * 1. Fresh [MediaSessionManager.getActiveSessions] controller matched by package name.
 * 2. Fresh [MediaController] constructed from the stored [MediaSession.Token].
 * 3. Dual controller strategy: `transportControls.pause()/play()` (or `skipToNext()`),
 *    falling back to paired `controller.dispatchMediaButtonEvent()` when state is null or fails.
 * 4. Matching notification action [PendingIntent].
 * 5. Paired `AudioManager.dispatchMediaKeyEvent()` (`ACTION_DOWN` + `ACTION_UP`).
 */
object MediaControlDispatcher {
    const val TAG = "GlideMedia"

    /**
     * Selects the index of the best matching session from [candidates] for [targetPackageName].
     * Prefers active playing/buffering/paused sessions matching [targetPackageName],
     * falling back to active sessions when [targetPackageName] is blank.
     * Returns -1 when no suitable candidate exists.
     */
    fun selectBestSessionIndex(
        candidates: List<MediaSessionCandidate>,
        targetPackageName: String
    ): Int {
        if (candidates.isEmpty()) return -1

        val activeStates = setOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_PAUSED
        )
        val playingStates = setOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING
        )

        if (targetPackageName.isNotBlank()) {
            val matchingPlaying = candidates.indexOfFirst {
                it.packageName == targetPackageName && it.playbackState in playingStates
            }
            if (matchingPlaying >= 0) return matchingPlaying

            val matchingActive = candidates.indexOfFirst {
                it.packageName == targetPackageName && it.playbackState in activeStates
            }
            if (matchingActive >= 0) return matchingActive

            val matchingAny = candidates.indexOfFirst { it.packageName == targetPackageName }
            if (matchingAny >= 0) return matchingAny
        }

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
     * Executes the prioritized fallback chain purely over lambdas so the exact ordering and
     * short-circuit behavior can be unit-tested on the JVM.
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

    fun dispatchPlayPause(
        context: Context?,
        musicState: MusicGlanceState,
        storedToken: MediaSession.Token?,
        fallbackPlayPauseIntent: PendingIntent?,
        onControllerResolved: (MediaController) -> Unit = {}
    ): MediaControlDispatchOutcome {
        val appCtx = context?.applicationContext
        val targetPkg = musicState.packageName
        val pending = musicState.playPauseIntent ?: fallbackPlayPauseIntent
        val token = musicState.sessionToken ?: storedToken

        val outcome = executeFallbackChain(
            tryActiveSessionController = {
                val controller = queryFreshActiveController(appCtx, targetPkg) ?: return@executeFallbackChain false
                onControllerResolved(controller)
                val ok = sendPlayPauseToController(controller, musicState.isPlaying, "MediaSessionManager")
                ok
            },
            tryTokenController = {
                val ctx = appCtx ?: return@executeFallbackChain false
                val sessionToken = token ?: return@executeFallbackChain false
                val controller = runCatching { MediaController(ctx, sessionToken) }
                    .onFailure { Log.d(TAG, "Token MediaController creation failed: ${it.message}") }
                    .getOrNull() ?: return@executeFallbackChain false
                onControllerResolved(controller)
                sendPlayPauseToController(controller, musicState.isPlaying, "SessionToken")
            },
            tryPendingIntent = {
                sendPendingIntent(pending, "PlayPause")
            },
            tryAudioManagerKey = {
                dispatchAudioManagerMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "PlayPause")
            }
        )
        Log.d(TAG, "dispatchPlayPause pkg=$targetPkg handled=${outcome.handled} route=${outcome.route}")
        return outcome
    }

    fun dispatchSkipNext(
        context: Context?,
        musicState: MusicGlanceState,
        storedToken: MediaSession.Token?,
        fallbackSkipNextIntent: PendingIntent?,
        onControllerResolved: (MediaController) -> Unit = {}
    ): MediaControlDispatchOutcome {
        val appCtx = context?.applicationContext
        val targetPkg = musicState.packageName
        val pending = musicState.skipNextIntent ?: fallbackSkipNextIntent
        val token = musicState.sessionToken ?: storedToken

        val outcome = executeFallbackChain(
            tryActiveSessionController = {
                val controller = queryFreshActiveController(appCtx, targetPkg) ?: return@executeFallbackChain false
                onControllerResolved(controller)
                sendSkipNextToController(controller, "MediaSessionManager")
            },
            tryTokenController = {
                val ctx = appCtx ?: return@executeFallbackChain false
                val sessionToken = token ?: return@executeFallbackChain false
                val controller = runCatching { MediaController(ctx, sessionToken) }
                    .onFailure { Log.d(TAG, "Token MediaController creation failed: ${it.message}") }
                    .getOrNull() ?: return@executeFallbackChain false
                onControllerResolved(controller)
                sendSkipNextToController(controller, "SessionToken")
            },
            tryPendingIntent = {
                sendPendingIntent(pending, "SkipNext")
            },
            tryAudioManagerKey = {
                dispatchAudioManagerMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_NEXT, "SkipNext")
            }
        )
        Log.d(TAG, "dispatchSkipNext pkg=$targetPkg handled=${outcome.handled} route=${outcome.route}")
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

        val outcome = executeFallbackChain(
            tryActiveSessionController = {
                val controller = queryFreshActiveController(appCtx, targetPkg) ?: return@executeFallbackChain false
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
        Log.d(TAG, "dispatchSkipPrevious pkg=$targetPkg handled=${outcome.handled} route=${outcome.route}")
        return outcome
    }

    private fun queryFreshActiveController(context: Context?, targetPkg: String): MediaController? {
        val ctx = context ?: return null
        val manager = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return null
        val component = ComponentName(ctx, LauncherNotificationListenerService::class.java)
        val sessions = try {
            manager.getActiveSessions(component)
        } catch (se: SecurityException) {
            Log.d(TAG, "getActiveSessions SecurityException: ${se.message}")
            return null
        } catch (t: Throwable) {
            Log.d(TAG, "getActiveSessions error: ${t.message}")
            return null
        }
        val candidates = sessions.map { controller ->
            val state = runCatching { controller.playbackState?.state }.getOrNull()
            MediaSessionCandidate(
                packageName = controller.packageName.orEmpty(),
                playbackState = state
            )
        }
        val idx = selectBestSessionIndex(candidates, targetPkg)
        if (idx !in sessions.indices) {
            Log.d(TAG, "No matching active session for pkg=$targetPkg (total=${sessions.size})")
            return null
        }
        return sessions[idx]
    }

    private fun sendPlayPauseToController(
        controller: MediaController,
        uiThinksPlaying: Boolean,
        source: String
    ): Boolean {
        val liveState = runCatching { controller.playbackState?.state }.getOrNull()
        val command = resolvePlayPauseCommand(liveState)
        Log.d(TAG, "Play/Pause via $source pkg=${controller.packageName} liveState=$liveState command=$command")

        val transportOk = when (command) {
            PlayPauseCommand.PAUSE -> runCatching {
                controller.transportControls.pause()
                true
            }.onFailure {
                Log.d(TAG, "transportControls.pause() failed via $source: ${it.message}")
            }.getOrDefault(false)

            PlayPauseCommand.PLAY -> runCatching {
                controller.transportControls.play()
                true
            }.onFailure {
                Log.d(TAG, "transportControls.play() failed via $source: ${it.message}")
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
                    }.getOrDefault(false)
                }
            }
        }
        if (transportOk) return true
        return sendMediaButtonEventPair(controller, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    private fun sendSkipNextToController(
        controller: MediaController,
        source: String
    ): Boolean {
        Log.d(TAG, "SkipNext via $source pkg=${controller.packageName}")
        val transportOk = runCatching {
            controller.transportControls.skipToNext()
            true
        }.onFailure {
            Log.d(TAG, "transportControls.skipToNext() failed via $source: ${it.message}")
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
