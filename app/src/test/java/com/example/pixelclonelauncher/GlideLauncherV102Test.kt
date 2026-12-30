package com.example.pixelclonelauncher

import android.media.session.PlaybackState
import androidx.compose.animation.core.SpringSpec
import com.example.pixelclonelauncher.data.glance.MediaBadgeVisual
import com.example.pixelclonelauncher.data.glance.MediaControlDispatcher
import com.example.pixelclonelauncher.data.glance.MediaControlRoute
import com.example.pixelclonelauncher.data.glance.MediaSessionCandidate
import com.example.pixelclonelauncher.data.glance.PlayPauseCommand
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.ui.onboarding.CorePermissionsStatus
import com.example.pixelclonelauncher.ui.onboarding.shouldShowPermissionSetup
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_ALBUM_ART_SIZE_DP
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_APP_BADGE_SIZE_DP
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_ART_CONTAINER_SIZE_DP
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_CONTROL_ICON_SIZE_DP
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_CONTROL_TOUCH_TARGET_DP
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_MARQUEE_INITIAL_DELAY_MS
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_MARQUEE_REPEAT_DELAY_MS
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_MARQUEE_SPACING_FRACTION
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_MARQUEE_VELOCITY_DP
import com.example.pixelclonelauncher.ui.home.glance.MUSIC_TITLE_MAX_WIDTH_DP
import com.example.pixelclonelauncher.ui.theme.LauncherMotionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideLauncherV102Test {

    @Test
    fun mediaSessionSelection_prefersMatchingPlayingThenPausedThenActive() {
        val candidates = listOf(
            MediaSessionCandidate("com.other.podcast", PlaybackState.STATE_PAUSED),
            MediaSessionCandidate("com.spotify.music", PlaybackState.STATE_PAUSED),
            MediaSessionCandidate("com.spotify.music", PlaybackState.STATE_PLAYING),
            MediaSessionCandidate("com.google.android.apps.youtube.music", PlaybackState.STATE_PLAYING)
        )
        assertEquals(2, MediaControlDispatcher.selectBestSessionIndex(candidates, "com.spotify.music"))
        assertEquals(3, MediaControlDispatcher.selectBestSessionIndex(candidates, "com.google.android.apps.youtube.music"))
        // Blank package falls back to first actively playing session
        assertEquals(2, MediaControlDispatcher.selectBestSessionIndex(candidates, ""))
        // Unmatched package falls back to playing session if active
        assertEquals(2, MediaControlDispatcher.selectBestSessionIndex(candidates, "com.missing.app"))
        // Empty candidate list returns -1
        assertEquals(-1, MediaControlDispatcher.selectBestSessionIndex(emptyList(), "com.spotify.music"))
    }

    @Test
    fun mediaPlayPauseCommand_matchesLivePlaybackState() {
        assertEquals(PlayPauseCommand.PAUSE, MediaControlDispatcher.resolvePlayPauseCommand(PlaybackState.STATE_PLAYING))
        assertEquals(PlayPauseCommand.PAUSE, MediaControlDispatcher.resolvePlayPauseCommand(PlaybackState.STATE_BUFFERING))
        assertEquals(PlayPauseCommand.PLAY, MediaControlDispatcher.resolvePlayPauseCommand(PlaybackState.STATE_PAUSED))
        assertEquals(PlayPauseCommand.PLAY, MediaControlDispatcher.resolvePlayPauseCommand(PlaybackState.STATE_STOPPED))
        assertEquals(PlayPauseCommand.MEDIA_BUTTON, MediaControlDispatcher.resolvePlayPauseCommand(null))
    }

    @Test
    fun mediaFallbackChain_executesInPriorityOrderAndShortCircuits() {
        val order = mutableListOf<String>()
        val first = MediaControlDispatcher.executeFallbackChain(
            tryActiveSessionController = { order.add("active"); true },
            tryTokenController = { order.add("token"); true },
            tryPendingIntent = { order.add("pending"); true },
            tryAudioManagerKey = { order.add("audio"); true }
        )
        assertTrue(first.handled)
        assertEquals(MediaControlRoute.ACTIVE_SESSION_CONTROLLER, first.route)
        assertEquals(listOf("active"), order)

        val order2 = mutableListOf<String>()
        val second = MediaControlDispatcher.executeFallbackChain(
            tryActiveSessionController = { order2.add("active"); false },
            tryTokenController = { order2.add("token"); true },
            tryPendingIntent = { order2.add("pending"); true },
            tryAudioManagerKey = { order2.add("audio"); true }
        )
        assertTrue(second.handled)
        assertEquals(MediaControlRoute.TOKEN_CONTROLLER, second.route)
        assertEquals(listOf("active", "token"), order2)

        val order3 = mutableListOf<String>()
        val third = MediaControlDispatcher.executeFallbackChain(
            tryActiveSessionController = { order3.add("active"); false },
            tryTokenController = { order3.add("token"); false },
            tryPendingIntent = { order3.add("pending"); true },
            tryAudioManagerKey = { order3.add("audio"); true }
        )
        assertTrue(third.handled)
        assertEquals(MediaControlRoute.NOTIFICATION_ACTION_PENDING_INTENT, third.route)
        assertEquals(listOf("active", "token", "pending"), order3)

        val order4 = mutableListOf<String>()
        val fourth = MediaControlDispatcher.executeFallbackChain(
            tryActiveSessionController = { order4.add("active"); false },
            tryTokenController = { order4.add("token"); false },
            tryPendingIntent = { order4.add("pending"); false },
            tryAudioManagerKey = { order4.add("audio"); true }
        )
        assertTrue(fourth.handled)
        assertEquals(MediaControlRoute.AUDIO_MANAGER_KEY_EVENT, fourth.route)
        assertEquals(listOf("active", "token", "pending", "audio"), order4)

        val none = MediaControlDispatcher.executeFallbackChain(
            tryActiveSessionController = { false },
            tryTokenController = { false },
            tryPendingIntent = { false },
            tryAudioManagerKey = { false }
        )
        assertFalse(none.handled)
        assertEquals(MediaControlRoute.NONE, none.route)
    }

    @Test
    fun mediaAppBadgeFallback_followsAppIconThenSmallIconThenMusicNote() {
        assertEquals(
            MediaBadgeVisual.APP_ICON,
            MediaControlDispatcher.resolveBadgeVisual(hasAppIcon = true, hasNotificationSmallIcon = true)
        )
        assertEquals(
            MediaBadgeVisual.APP_ICON,
            MediaControlDispatcher.resolveBadgeVisual(hasAppIcon = true, hasNotificationSmallIcon = false)
        )
        assertEquals(
            MediaBadgeVisual.NOTIFICATION_SMALL_ICON,
            MediaControlDispatcher.resolveBadgeVisual(hasAppIcon = false, hasNotificationSmallIcon = true)
        )
        assertEquals(
            MediaBadgeVisual.MUSIC_NOTE_VECTOR,
            MediaControlDispatcher.resolveBadgeVisual(hasAppIcon = false, hasNotificationSmallIcon = false)
        )
    }

    @Test
    fun musicWidgetOption2DimensionsAndMarqueeConfig_matchSpecification() {
        assertEquals(135, MUSIC_TITLE_MAX_WIDTH_DP)
        assertEquals(34, MUSIC_ALBUM_ART_SIZE_DP)
        assertEquals(38, MUSIC_ART_CONTAINER_SIZE_DP)
        assertEquals(15, MUSIC_APP_BADGE_SIZE_DP)
        assertEquals(36, MUSIC_CONTROL_TOUCH_TARGET_DP)
        assertEquals(22, MUSIC_CONTROL_ICON_SIZE_DP)
        assertEquals(1f, MUSIC_MARQUEE_SPACING_FRACTION, 0.0001f)
        assertEquals(36, MUSIC_MARQUEE_VELOCITY_DP)
        assertEquals(1000, MUSIC_MARQUEE_INITIAL_DELAY_MS)
        assertEquals(1200, MUSIC_MARQUEE_REPEAT_DELAY_MS)
    }

    @Test
    fun launcherMotion120HzSprings_matchPresets() {
        val snappy = LauncherMotionConfig(AnimationSpeed.SNAPPY_05X)
        val smooth = LauncherMotionConfig(AnimationSpeed.SMOOTH_10X)
        val off = LauncherMotionConfig(AnimationSpeed.OFF)

        val snappyOpen = snappy.drawerOpenSpring() as SpringSpec<Float>
        assertEquals(0.88f, snappyOpen.dampingRatio, 0.0001f)
        assertEquals(620f, snappyOpen.stiffness, 0.01f)

        val snappyClose = snappy.drawerCloseSpring() as SpringSpec<Float>
        assertEquals(0.88f, snappyClose.dampingRatio, 0.0001f)
        assertEquals(620f, snappyClose.stiffness, 0.01f)

        val smoothOpen = smooth.drawerOpenSpring() as SpringSpec<Float>
        assertEquals(0.86f, smoothOpen.dampingRatio, 0.0001f)
        assertEquals(340f, smoothOpen.stiffness, 0.01f)

        val smoothClose = smooth.drawerCloseSpring() as SpringSpec<Float>
        assertEquals(0.86f, smoothClose.dampingRatio, 0.0001f)
        assertEquals(340f, smoothClose.stiffness, 0.01f)

        assertTrue(off.isOff)
        assertFalse(off.drawerOpenSpring() is SpringSpec<Float>)
    }

    @Test
    fun permissionSetup_persistenceAndBackupDefaultCompatibility() {
        val defaultSettings = LauncherSettings()
        assertFalse(defaultSettings.hasCompletedPermissionSetup)
        assertFalse(defaultSettings.hasPromptedDefaultHome)

        val noneGranted = CorePermissionsStatus(
            hasLocation = false,
            hasCalendar = false,
            hasNotificationAccess = false
        )
        val missingNotifOnly = CorePermissionsStatus(
            hasLocation = true,
            hasCalendar = true,
            hasNotificationAccess = false
        )
        val allGranted = CorePermissionsStatus(
            hasLocation = true,
            hasCalendar = true,
            hasNotificationAccess = true
        )

        // First launch with missing permissions -> show setup hub
        assertTrue(shouldShowPermissionSetup(hasCompletedPermissionSetup = false, status = noneGranted))
        assertTrue(shouldShowPermissionSetup(hasCompletedPermissionSetup = false, status = missingNotifOnly))

        // Already granted -> skip setup automatically
        assertFalse(shouldShowPermissionSetup(hasCompletedPermissionSetup = false, status = allGranted))

        // Completed or skipped -> never re-prompt automatically even if revoked
        assertFalse(shouldShowPermissionSetup(hasCompletedPermissionSetup = true, status = noneGranted))
        assertFalse(shouldShowPermissionSetup(hasCompletedPermissionSetup = true, status = missingNotifOnly))

        // Batch runtime permission request includes only missing runtime permissions
        assertEquals(
            listOf(
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.READ_CALENDAR
            ),
            noneGranted.missingRuntimePermissions()
        )
        assertTrue(missingNotifOnly.missingRuntimePermissions().isEmpty())
        assertTrue(allGranted.missingRuntimePermissions().isEmpty())
    }
}
