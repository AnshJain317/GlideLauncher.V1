package com.example.pixelclonelauncher.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.core.graphics.createBitmap
import com.example.pixelclonelauncher.R

/**
 * Debug-only MediaSession + MediaStyle notification harness for live emulator QA.
 * Lives strictly under `app/src/debug/` so zero test code ever compiles into `release` builds.
 *
 * Trigger with:
 *   adb shell am broadcast -a com.glidelauncher.debug.MEDIA_ACTION --es cmd start
 *   adb shell am broadcast -a com.glidelauncher.debug.MEDIA_ACTION --es cmd pause
 *   adb shell am broadcast -a com.glidelauncher.debug.MEDIA_ACTION --es cmd play
 *   adb shell am broadcast -a com.glidelauncher.debug.MEDIA_ACTION --es cmd next
 *   adb shell am broadcast -a com.glidelauncher.debug.MEDIA_ACTION --es cmd stop
 */
class DebugMediaHarnessReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MEDIA_COMMAND) return
        val cmd = intent.getStringExtra(EXTRA_CMD)?.lowercase().orEmpty()
        Log.d(TAG, "Received debug media cmd='$cmd'")
        val appCtx = context.applicationContext
        when (cmd) {
            "start" -> startSession(appCtx)
            "pause" -> setPlaying(appCtx, false)
            "play" -> setPlaying(appCtx, true)
            "next" -> skipToNext(appCtx)
            "stop" -> stopSession(appCtx)
            else -> Log.d(TAG, "Unknown debug media cmd='$cmd'")
        }
    }

    companion object {
        const val ACTION_MEDIA_COMMAND = "com.glidelauncher.debug.MEDIA_ACTION"
        const val EXTRA_CMD = "cmd"
        private const val TAG = "GlideMediaHarness"
        private const val CHANNEL_ID = "glide_debug_media_channel"
        private const val NOTIFICATION_ID = 9102

        private data class DebugTrack(
            val title: String,
            val artist: String,
            val colorStart: Int,
            val colorEnd: Int
        )

        private val tracks = listOf(
            DebugTrack(
                title = "Blinding Lights (Deluxe Edition - Remastered)",
                artist = "The Weeknd",
                colorStart = Color.rgb(220, 42, 74),
                colorEnd = Color.rgb(36, 18, 72)
            ),
            DebugTrack(
                title = "Starboy (Remastered Live Edition)",
                artist = "The Weeknd ft. Daft Punk",
                colorStart = Color.rgb(30, 120, 235),
                colorEnd = Color.rgb(25, 22, 60)
            ),
            DebugTrack(
                title = "Midnight City (Extended Synth Mix)",
                artist = "M83",
                colorStart = Color.rgb(165, 58, 224),
                colorEnd = Color.rgb(18, 28, 66)
            )
        )

        private var session: MediaSession? = null
        private var currentTrackIndex = 0
        private var isPlaying = false

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Debug Media Harness",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Debug-only MediaSession notification for emulator verification"
                }
                nm.createNotificationChannel(channel)
            }
        }

        private fun createAlbumArtBitmap(track: DebugTrack): Bitmap {
            val size = 256
            val bitmap = createBitmap(size, size)
            val canvas = Canvas(bitmap)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, size.toFloat(), size.toFloat(),
                    track.colorStart,
                    track.colorEnd,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(65, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 10f
            }
            canvas.drawCircle(size / 2f, size / 2f, 74f, ringPaint)

            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 255, 255, 255)
                style = Paint.Style.FILL
            }
            canvas.drawCircle(size * 0.43f, size * 0.62f, 18f, dotPaint)
            canvas.drawRect(size * 0.48f, size * 0.30f, size * 0.54f, size * 0.62f, dotPaint)
            canvas.drawRect(size * 0.48f, size * 0.30f, size * 0.64f, size * 0.36f, dotPaint)
            return bitmap
        }

        private fun startSession(context: Context) {
            ensureChannel(context)
            stopSession(context)

            currentTrackIndex = 0
            isPlaying = true

            val created = MediaSession(context, "GlideDebugMediaSession").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        Log.d(TAG, "Callback.onPlay()")
                        setPlaying(context, true)
                    }

                    override fun onPause() {
                        Log.d(TAG, "Callback.onPause()")
                        setPlaying(context, false)
                    }

                    override fun onSkipToNext() {
                        Log.d(TAG, "Callback.onSkipToNext()")
                        skipToNext(context)
                    }

                    override fun onSkipToPrevious() {
                        Log.d(TAG, "Callback.onSkipToPrevious()")
                        currentTrackIndex = (currentTrackIndex - 1 + tracks.size) % tracks.size
                        isPlaying = true
                        publishState(context)
                    }

                    override fun onStop() {
                        Log.d(TAG, "Callback.onStop()")
                        stopSession(context)
                    }

                    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                        @Suppress("DEPRECATION")
                        val keyEvent = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                        if (keyEvent?.action == KeyEvent.ACTION_DOWN) {
                            when (keyEvent.keyCode) {
                                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> setPlaying(context, !isPlaying)
                                KeyEvent.KEYCODE_MEDIA_PLAY -> setPlaying(context, true)
                                KeyEvent.KEYCODE_MEDIA_PAUSE -> setPlaying(context, false)
                                KeyEvent.KEYCODE_MEDIA_NEXT -> skipToNext(context)
                            }
                            return true
                        }
                        return super.onMediaButtonEvent(mediaButtonIntent)
                    }
                }, Handler(Looper.getMainLooper()))
                isActive = true
            }
            session = created
            publishState(context)
            Log.d(TAG, "STARTED track='${tracks[currentTrackIndex].title}' state=PLAYING")
        }

        private fun setPlaying(context: Context, playing: Boolean) {
            if (session == null) return
            isPlaying = playing
            publishState(context)
            Log.d(TAG, "STATE -> ${if (playing) "PLAYING" else "PAUSED"}")
        }

        private fun skipToNext(context: Context) {
            if (session == null) return
            currentTrackIndex = (currentTrackIndex + 1) % tracks.size
            isPlaying = true
            publishState(context)
            Log.d(TAG, "NEXT -> '${tracks[currentTrackIndex].title}' by '${tracks[currentTrackIndex].artist}'")
        }

        private fun stopSession(context: Context) {
            session?.let { s ->
                runCatching {
                    s.setPlaybackState(
                        PlaybackState.Builder()
                            .setState(PlaybackState.STATE_STOPPED, 0L, 0f)
                            .build()
                    )
                    s.isActive = false
                    s.release()
                }
            }
            session = null
            isPlaying = false
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
            Log.d(TAG, "STOPPED session and cancelled notification")
        }

        private fun buildActionPendingIntent(context: Context, cmd: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, DebugMediaHarnessReceiver::class.java).apply {
                action = ACTION_MEDIA_COMMAND
                putExtra(EXTRA_CMD, cmd)
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun publishState(context: Context) {
            val activeSession = session ?: return
            val track = tracks[currentTrackIndex]
            val art = createAlbumArtBitmap(track)

            val metadata = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000L)
                .build()
            activeSession.setMetadata(metadata)

            val stateCode = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            val playbackState = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_STOP
                )
                .setState(stateCode, 42_000L, if (isPlaying) 1f else 0f)
                .build()
            activeSession.setPlaybackState(playbackState)

            val toggleCmd = if (isPlaying) "pause" else "play"
            val toggleTitle = if (isPlaying) "Pause" else "Play"
            val toggleIcon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            val toggleIntent = buildActionPendingIntent(context, toggleCmd, 101)
            val nextIntent = buildActionPendingIntent(context, "next", 102)

            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_note)
                .setContentTitle(track.title)
                .setContentText(track.artist)
                .setLargeIcon(art)
                .setOngoing(isPlaying)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(Notification.Action.Builder(toggleIcon, toggleTitle, toggleIntent).build())
                .addAction(Notification.Action.Builder(R.drawable.ic_skip_next, "Next", nextIntent).build())
                .setStyle(
                    Notification.MediaStyle()
                        .setMediaSession(activeSession.sessionToken)
                        .setShowActionsInCompactView(0, 1)
                )
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID, notification)
        }
    }
}
