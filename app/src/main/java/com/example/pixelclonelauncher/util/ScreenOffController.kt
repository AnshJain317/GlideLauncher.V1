package com.example.pixelclonelauncher.util

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.example.pixelclonelauncher.service.LauncherDeviceAdminReceiver
import com.example.pixelclonelauncher.ui.ScreenOffActivity

/**
 * Banking-safe screen-off method choices (zero AccessibilityService required).
 */
enum class ScreenOffMethod(
    val storageValue: String,
    val displayName: String,
    val subtitle: String
) {
    BANKING_SAFE_TIMEOUT(
        storageValue = "banking_safe_timeout",
        displayName = "Banking-Safe Screen Timeout",
        subtitle = "Keeps fingerprint/face unlock & works cleanly with BHIM / SBI YONO (default)"
    ),
    DEVICE_ADMIN(
        storageValue = "device_admin",
        displayName = "Instant Lock (Device Admin)",
        subtitle = "Locks instantly; Android requires PIN/pattern next unlock & disable before uninstalling"
    );

    companion object {
        fun fromStorageValue(value: String?): ScreenOffMethod =
            entries.firstOrNull { it.storageValue == value } ?: BANKING_SAFE_TIMEOUT
    }
}

/**
 * Pure JVM-testable persistence interface for timeout save/restore logic.
 */
interface TimeoutPersistence {
    fun getSavedTimeoutMs(): Int
    fun saveOriginalTimeoutMs(timeoutMs: Int)
    fun clearSavedTimeout()
}

/**
 * Deterministic state machine guaranteeing the user's original `SCREEN_OFF_TIMEOUT` is ALWAYS
 * restored across screen-off, user tap-to-cancel, activity stop/destroy, or process restart.
 */
class ScreenOffTimeoutCoordinator(
    private val persistence: TimeoutPersistence,
    private val readSystemTimeoutMs: () -> Int,
    private val writeSystemTimeoutMs: (Int) -> Boolean
) {
    /**
     * Persists original system timeout (only if no backup is already saved) and lowers it to
     * [shortTimeoutMs]. Returns `true` if the lowered timeout was written successfully.
     */
    fun beginTemporaryShortTimeout(shortTimeoutMs: Int = DEFAULT_SHORT_TIMEOUT_MS): Boolean {
        val currentSaved = persistence.getSavedTimeoutMs()
        if (currentSaved <= 0) {
            val original = readSystemTimeoutMs().coerceAtLeast(FALLBACK_RESTORE_TIMEOUT_MS)
            persistence.saveOriginalTimeoutMs(original)
        }
        val wrote = writeSystemTimeoutMs(shortTimeoutMs)
        if (!wrote) {
            persistence.clearSavedTimeout()
        }
        return wrote
    }

    /**
     * Restores the saved original timeout if present and clears the persisted marker.
     * Safe to call multiple times (idempotent).
     */
    fun restoreIfPending(): Boolean {
        val saved = persistence.getSavedTimeoutMs()
        if (saved <= 0) return false
        val restored = writeSystemTimeoutMs(saved)
        if (restored) {
            persistence.clearSavedTimeout()
        }
        return restored
    }

    fun hasPendingRestore(): Boolean = persistence.getSavedTimeoutMs() > 0

    companion object {
        const val DEFAULT_SHORT_TIMEOUT_MS = 1000
        const val FALLBACK_RESTORE_TIMEOUT_MS = 30_000
    }
}

object ScreenOffController {
    private const val PREFS_NAME = "glide_screen_off_state"
    private const val KEY_ORIGINAL_TIMEOUT_MS = "original_screen_off_timeout_ms"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun createCoordinator(context: Context): ScreenOffTimeoutCoordinator {
        val appCtx = context.applicationContext
        val sp = prefs(appCtx)
        val persistence = object : TimeoutPersistence {
            override fun getSavedTimeoutMs(): Int = sp.getInt(KEY_ORIGINAL_TIMEOUT_MS, -1)
            override fun saveOriginalTimeoutMs(timeoutMs: Int) {
                sp.edit().putInt(KEY_ORIGINAL_TIMEOUT_MS, timeoutMs).commit()
            }
            override fun clearSavedTimeout() {
                sp.edit().remove(KEY_ORIGINAL_TIMEOUT_MS).commit()
            }
        }
        return ScreenOffTimeoutCoordinator(
            persistence = persistence,
            readSystemTimeoutMs = {
                runCatching {
                    Settings.System.getInt(appCtx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
                }.getOrDefault(ScreenOffTimeoutCoordinator.FALLBACK_RESTORE_TIMEOUT_MS)
            },
            writeSystemTimeoutMs = { valueMs ->
                runCatching {
                    if (Settings.System.canWrite(appCtx)) {
                        Settings.System.putInt(
                            appCtx.contentResolver,
                            Settings.System.SCREEN_OFF_TIMEOUT,
                            valueMs
                        )
                    } else {
                        false
                    }
                }.getOrDefault(false)
            }
        )
    }

    fun canWriteSystemSettings(context: Context): Boolean =
        runCatching { Settings.System.canWrite(context.applicationContext) }.getOrDefault(false)

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val admin = ComponentName(context.applicationContext, LauncherDeviceAdminReceiver::class.java)
        return runCatching { dpm.isAdminActive(admin) }.getOrDefault(false)
    }

    fun openWriteSettingsScreen(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openDeviceAdminActivation(context: Context) {
        val admin = ComponentName(context.applicationContext, LauncherDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Allows double-tap on Home to lock the screen instantly. Android requires PIN/pattern on next unlock and disabling admin before uninstalling."
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun removeDeviceAdmin(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return
        val admin = ComponentName(context.applicationContext, LauncherDeviceAdminReceiver::class.java)
        runCatching {
            if (dpm.isAdminActive(admin)) {
                dpm.removeActiveAdmin(admin)
            }
        }
    }

    /**
     * Executes the user's configured screen-off method. Returns `true` if initiated immediately,
     * or `false` when permission setup is required (caller should show setup guidance dialog).
     */
    fun triggerScreenOff(context: Context, method: ScreenOffMethod): Boolean {
        return when (method) {
            ScreenOffMethod.BANKING_SAFE_TIMEOUT -> {
                if (!canWriteSystemSettings(context)) {
                    false
                } else {
                    val intent = Intent(context, ScreenOffActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                        )
                    }
                    runCatching {
                        context.startActivity(intent)
                        true
                    }.getOrElse {
                        Toast.makeText(context, "Unable to turn screen off", Toast.LENGTH_SHORT).show()
                        false
                    }
                }
            }

            ScreenOffMethod.DEVICE_ADMIN -> {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                val admin = ComponentName(context.applicationContext, LauncherDeviceAdminReceiver::class.java)
                if (dpm != null && runCatching { dpm.isAdminActive(admin) }.getOrDefault(false)) {
                    runCatching {
                        dpm.lockNow()
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
            }
        }
    }

    fun beginShortTimeout(context: Context): Boolean =
        createCoordinator(context).beginTemporaryShortTimeout()

    fun restoreTimeoutIfNeeded(context: Context): Boolean =
        createCoordinator(context).restoreIfPending()
}
