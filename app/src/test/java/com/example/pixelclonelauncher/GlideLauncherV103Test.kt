package com.example.pixelclonelauncher

import android.content.pm.ApplicationInfo
import android.media.session.PlaybackState
import androidx.compose.animation.core.SpringSpec
import com.example.pixelclonelauncher.data.apps.IconCacheKey
import com.example.pixelclonelauncher.data.glance.MediaControlDispatcher
import com.example.pixelclonelauncher.data.glance.MediaControlRoute
import com.example.pixelclonelauncher.data.glance.MediaSessionCandidate
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.ui.theme.LauncherMotionConfig
import com.example.pixelclonelauncher.util.AppUninstallHelper
import com.example.pixelclonelauncher.util.DevicePerformanceDetector
import com.example.pixelclonelauncher.util.DisplayRefreshProfile
import com.example.pixelclonelauncher.util.PerformanceTier
import com.example.pixelclonelauncher.util.RefreshRateController
import com.example.pixelclonelauncher.util.RefreshRateTier
import com.example.pixelclonelauncher.util.ScreenOffTimeoutCoordinator
import com.example.pixelclonelauncher.util.TimeoutPersistence
import com.example.pixelclonelauncher.util.UninstallOutcome
import com.example.pixelclonelauncher.util.UninstallStep
import com.example.pixelclonelauncher.util.VisualEffectsMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideLauncherV103Test {

    // --- Pillar 2: Uninstall Helper ---

    @Test
    fun uninstallCheck_allowsUserAndUpdatedSystemApps_blocksSystemAndSelf() {
        assertTrue(AppUninstallHelper.canUninstallPackage(applicationFlags = 0, isSelfPackage = false))
        assertFalse(AppUninstallHelper.canUninstallPackage(applicationFlags = 0, isSelfPackage = true))
        assertFalse(
            AppUninstallHelper.canUninstallPackage(
                applicationFlags = ApplicationInfo.FLAG_SYSTEM,
                isSelfPackage = false
            )
        )
        assertTrue(
            AppUninstallHelper.canUninstallPackage(
                applicationFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP,
                isSelfPackage = false
            )
        )
        assertFalse(
            AppUninstallHelper.canUninstallPackage(
                applicationFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP,
                isSelfPackage = true
            )
        )
    }

    @Test
    fun uninstallFallbackOrder_executesDeleteThenLegacyThenAppInfo() {
        assertEquals(
            listOf(
                UninstallStep.ACTION_DELETE,
                UninstallStep.ACTION_UNINSTALL_PACKAGE,
                UninstallStep.APP_DETAILS_SETTINGS
            ),
            AppUninstallHelper.fallbackStepOrder()
        )

        val log1 = mutableListOf<String>()
        assertEquals(
            UninstallOutcome.LAUNCHED_ACTION_DELETE,
            AppUninstallHelper.runFallbackOrder(
                tryActionDelete = { log1.add("delete"); true },
                tryLegacyUninstall = { log1.add("legacy"); true },
                tryAppInfo = { log1.add("info"); true }
            )
        )
        assertEquals(listOf("delete"), log1)

        val log2 = mutableListOf<String>()
        assertEquals(
            UninstallOutcome.LAUNCHED_LEGACY_UNINSTALL,
            AppUninstallHelper.runFallbackOrder(
                tryActionDelete = { log2.add("delete"); false },
                tryLegacyUninstall = { log2.add("legacy"); true },
                tryAppInfo = { log2.add("info"); true }
            )
        )
        assertEquals(listOf("delete", "legacy"), log2)

        val log3 = mutableListOf<String>()
        assertEquals(
            UninstallOutcome.OPENED_APP_INFO_FALLBACK,
            AppUninstallHelper.runFallbackOrder(
                tryActionDelete = { log3.add("delete"); false },
                tryLegacyUninstall = { log3.add("legacy"); false },
                tryAppInfo = { log3.add("info"); true }
            )
        )
        assertEquals(listOf("delete", "legacy", "info"), log3)

        assertEquals(
            UninstallOutcome.FAILED,
            AppUninstallHelper.runFallbackOrder(
                tryActionDelete = { false },
                tryLegacyUninstall = { false },
                tryAppInfo = { false }
            )
        )
    }

    // --- Pillar 3: Two-Tier Icon Engine & DevicePerformanceProfile ---

    @Test
    fun iconCacheKey_invalidatesOnVersionUpdateSizeOrDensityChange() {
        val base = IconCacheKey.buildRamKey("0/com.example.app/.Main", 10L, 1000L, 420, 144, "circle")
        val updatedVersion = IconCacheKey.buildRamKey("0/com.example.app/.Main", 11L, 1000L, 420, 144, "circle")
        val updatedTime = IconCacheKey.buildRamKey("0/com.example.app/.Main", 10L, 2000L, 420, 144, "circle")
        val updatedDensity = IconCacheKey.buildRamKey("0/com.example.app/.Main", 10L, 1000L, 480, 144, "circle")
        val updatedSize = IconCacheKey.buildRamKey("0/com.example.app/.Main", 10L, 1000L, 420, 160, "circle")
        assertNotEquals(base, updatedVersion)
        assertNotEquals(base, updatedTime)
        assertNotEquals(base, updatedDensity)
        assertNotEquals(base, updatedSize)

        val disk1 = IconCacheKey.buildDiskFileName("com.example.app", "0/com.example.app/.Main", 10L, 1000L, 420, 144)
        val disk2 = IconCacheKey.buildDiskFileName("com.example.app", "0/com.example.app/.Main", 11L, 1000L, 420, 144)
        assertTrue(disk1.startsWith(IconCacheKey.buildDiskFilePrefix("com.example.app")))
        assertTrue(disk2.startsWith(IconCacheKey.buildDiskFilePrefix("com.example.app")))
        assertNotEquals(disk1, disk2)
        assertTrue(IconCacheKey.isStaleEntry(disk1, setOf(disk2)))
        assertFalse(IconCacheKey.isStaleEntry(disk2, setOf(disk2)))
    }

    @Test
    fun iconCacheMemoryCap_scalesSafelyAcrossLowMidAndHighRamDevices() {
        val lowRam = IconCacheKey.computeRamCacheBytes(memoryClassMb = 128, isLowRamDevice = true)
        val midRam = IconCacheKey.computeRamCacheBytes(memoryClassMb = 256, isLowRamDevice = false)
        val highRam = IconCacheKey.computeRamCacheBytes(memoryClassMb = 512, isLowRamDevice = false)

        assertTrue("lowRam=$lowRam", lowRam in (8 * 1024 * 1024)..(16 * 1024 * 1024))
        assertTrue("midRam=$midRam", midRam in (24 * 1024 * 1024)..(48 * 1024 * 1024))
        assertEquals(48 * 1024 * 1024, highRam)
    }

    @Test
    fun devicePerformanceProfile_autoDisablesBlurOnMaliG52AndLowRamAndPowerSave() {
        // Galaxy M32 / Redmi 10 Prime class (Helio G80/G88 / Mali-G52, 90Hz)
        val maliProfile = DevicePerformanceDetector.classify(
            mode = VisualEffectsMode.AUTO,
            sdkInt = 33,
            isLowRamDevice = false,
            memoryClassMb = 256,
            isPowerSaveMode = false,
            isCrossWindowBlurSupported = true,
            socHint = "MT6769T Mali-G52",
            displayRefreshRateHz = 90f
        )
        assertEquals(PerformanceTier.LITE, maliProfile.tier)
        assertFalse(maliProfile.blurAllowed)
        assertEquals(2, maliProfile.maxPrewarmConcurrency)

        // Flagship in Auto allows blur
        val highProfile = DevicePerformanceDetector.classify(
            mode = VisualEffectsMode.AUTO,
            sdkInt = 35,
            isLowRamDevice = false,
            memoryClassMb = 512,
            isPowerSaveMode = false,
            isCrossWindowBlurSupported = true,
            socHint = "Dimensity 7300",
            displayRefreshRateHz = 120f
        )
        assertEquals(PerformanceTier.HIGH, highProfile.tier)
        assertTrue(highProfile.blurAllowed)
        assertEquals(3, highProfile.maxPrewarmConcurrency)

        // Battery Saver forces blur off even in FULL mode
        val powerSaveProfile = DevicePerformanceDetector.classify(
            mode = VisualEffectsMode.FULL,
            sdkInt = 35,
            isLowRamDevice = false,
            memoryClassMb = 512,
            isPowerSaveMode = true,
            isCrossWindowBlurSupported = true,
            socHint = "Dimensity 7300",
            displayRefreshRateHz = 120f
        )
        assertFalse(powerSaveProfile.blurAllowed)
    }

    // --- Pillar 4: Adaptive Refresh Rate Engine ---

    @Test
    fun refreshRateController_classifiesTiersAndComputesPreferredRate() {
        assertEquals(RefreshRateTier.STANDARD_60, RefreshRateController.classifyTier(60f))
        assertEquals(RefreshRateTier.HIGH_90, RefreshRateController.classifyTier(90f))
        assertEquals(RefreshRateTier.ULTRA_120_PLUS, RefreshRateController.classifyTier(120f))
        assertEquals(RefreshRateTier.ULTRA_120_PLUS, RefreshRateController.classifyTier(144f))

        val profile90 = DisplayRefreshProfile(90f, 90f, RefreshRateTier.HIGH_90, isPowerSaveMode = false)
        assertEquals(90f, RefreshRateController.computePreferredRefreshRate(profile90, AnimationSpeed.SNAPPY_05X), 0.01f)
        assertEquals(0f, RefreshRateController.computePreferredRefreshRate(profile90, AnimationSpeed.OFF), 0.01f)
        assertEquals(
            0f,
            RefreshRateController.computePreferredRefreshRate(
                profile90.copy(isPowerSaveMode = true),
                AnimationSpeed.SNAPPY_05X
            ),
            0.01f
        )
    }

    @Test
    fun launcherMotion_adaptsSpringStiffnessAcrossRefreshRateTiers() {
        val spring60 = LauncherMotionConfig(AnimationSpeed.SNAPPY_05X, RefreshRateTier.STANDARD_60)
            .drawerOpenSpring() as SpringSpec<Float>
        val spring90 = LauncherMotionConfig(AnimationSpeed.SNAPPY_05X, RefreshRateTier.HIGH_90)
            .drawerOpenSpring() as SpringSpec<Float>
        val spring120 = LauncherMotionConfig(AnimationSpeed.SNAPPY_05X, RefreshRateTier.ULTRA_120_PLUS)
            .drawerOpenSpring() as SpringSpec<Float>

        assertTrue(spring90.stiffness > spring60.stiffness)
        assertTrue(spring120.stiffness > spring90.stiffness)
    }

    // --- Pillar 5: Apple Music Multi-Session Ranking & Verify-and-Escalate ---

    @Test
    fun mediaSessionRanking_prefersPlayingThenBufferingThenPausedThenMetadata() {
        val candidates = listOf(
            MediaSessionCandidate("com.apple.android.music", PlaybackState.STATE_PAUSED, hasMetadata = false),
            MediaSessionCandidate("com.apple.android.music", PlaybackState.STATE_PAUSED, hasMetadata = true),
            MediaSessionCandidate("com.apple.android.music", PlaybackState.STATE_BUFFERING, hasMetadata = true),
            MediaSessionCandidate("com.apple.android.music", PlaybackState.STATE_PLAYING, hasMetadata = false)
        )
        assertEquals(3, MediaControlDispatcher.selectBestSessionIndex(candidates, "com.apple.android.music"))

        val withoutPlaying = candidates.take(3)
        assertEquals(2, MediaControlDispatcher.selectBestSessionIndex(withoutPlaying, "com.apple.android.music"))

        val pausedOnly = candidates.take(2)
        assertEquals(1, MediaControlDispatcher.selectBestSessionIndex(pausedOnly, "com.apple.android.music"))
    }

    @Test
    fun mediaEscalation_cancelsImmediatelyWhenCallbackConfirmsStateChange() = runBlocking {
        var tier2Called = false
        var tier3Called = false
        val route = MediaControlDispatcher.runVerifyAndEscalateChain(
            step1DelayMs = 1L,
            step2DelayMs = 1L,
            hasStateChanged = { true },
            tryControllerMediaButton = { tier2Called = true; true },
            tryAudioManagerAndPendingIntent = { tier3Called = true; true }
        )
        assertEquals(MediaControlRoute.ACTIVE_SESSION_CONTROLLER, route)
        assertFalse(tier2Called)
        assertFalse(tier3Called)
    }

    @Test
    fun mediaEscalation_escalatesToTier2ThenStopsIfConfirmed() = runBlocking {
        var checks = 0
        var tier2Called = false
        var tier3Called = false
        val route = MediaControlDispatcher.runVerifyAndEscalateChain(
            step1DelayMs = 1L,
            step2DelayMs = 1L,
            hasStateChanged = {
                checks++
                checks >= 2
            },
            tryControllerMediaButton = { tier2Called = true; true },
            tryAudioManagerAndPendingIntent = { tier3Called = true; true }
        )
        assertEquals(MediaControlRoute.MEDIA_BUTTON_EVENT, route)
        assertTrue(tier2Called)
        assertFalse(tier3Called)
    }

    @Test
    fun mediaEscalation_escalatesToTier3WhenPlayerSilentlyIgnoresTiers1And2() = runBlocking {
        var tier2Called = false
        var tier3Called = false
        val route = MediaControlDispatcher.runVerifyAndEscalateChain(
            step1DelayMs = 1L,
            step2DelayMs = 1L,
            hasStateChanged = { false },
            tryControllerMediaButton = { tier2Called = true; true },
            tryAudioManagerAndPendingIntent = { tier3Called = true; true }
        )
        assertEquals(MediaControlRoute.AUDIO_MANAGER_KEY_EVENT, route)
        assertTrue(tier2Called)
        assertTrue(tier3Called)
    }

    // --- Pillar 6: Banking-Safe Screen-Off Timeout Save/Restore ---

    @Test
    fun screenOffTimeoutCoordinator_savesRestoresAndRecoversAfterProcessRestart() {
        var persisted = -1
        var systemTimeout = 120_000
        val persistence = object : TimeoutPersistence {
            override fun getSavedTimeoutMs(): Int = persisted
            override fun saveOriginalTimeoutMs(timeoutMs: Int) { persisted = timeoutMs }
            override fun clearSavedTimeout() { persisted = -1 }
        }
        val coordinator = ScreenOffTimeoutCoordinator(
            persistence = persistence,
            readSystemTimeoutMs = { systemTimeout },
            writeSystemTimeoutMs = { v -> systemTimeout = v; true }
        )

        assertTrue(coordinator.beginTemporaryShortTimeout(1000))
        assertEquals(120_000, persisted)
        assertEquals(1000, systemTimeout)
        assertTrue(coordinator.hasPendingRestore())

        // Calling begin again must NOT overwrite the backed-up original timeout with 1000ms
        assertTrue(coordinator.beginTemporaryShortTimeout(1000))
        assertEquals(120_000, persisted)

        // Simulate process restart with a brand new coordinator instance reading same persistence
        val restartedCoordinator = ScreenOffTimeoutCoordinator(
            persistence = persistence,
            readSystemTimeoutMs = { systemTimeout },
            writeSystemTimeoutMs = { v -> systemTimeout = v; true }
        )
        assertTrue(restartedCoordinator.restoreIfPending())
        assertEquals(120_000, systemTimeout)
        assertEquals(-1, persisted)
        assertFalse(restartedCoordinator.hasPendingRestore())

        // Idempotent second restore is a no-op
        assertFalse(restartedCoordinator.restoreIfPending())
    }
}
