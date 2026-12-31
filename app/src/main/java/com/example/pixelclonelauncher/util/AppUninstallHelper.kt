package com.example.pixelclonelauncher.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.example.pixelclonelauncher.R

enum class UninstallOutcome {
    LAUNCHED_ACTION_DELETE,
    LAUNCHED_LEGACY_UNINSTALL,
    OPENED_APP_INFO_FALLBACK,
    OPENED_APP_INFO_SELF,
    SYSTEM_APP_BLOCKED,
    FAILED
}

enum class UninstallStep {
    ACTION_DELETE,
    ACTION_UNINSTALL_PACKAGE,
    APP_DETAILS_SETTINGS
}

/**
 * Bulletproof app uninstall & App Info helper shared by App Drawer, Home Screen, and Dock.
 *
 * Handles:
 * - Self-uninstall guard (opens App Info instead of trying to delete Glide Launcher itself).
 * - System app check (`FLAG_SYSTEM` vs `FLAG_UPDATED_SYSTEM_APP`) with user-facing toast.
 * - Activity context unwrapping so system dialogs attach smoothly without task flicker.
 * - Multi-user / work-profile `Intent.EXTRA_USER` support.
 * - Deterministic fallback chain: `ACTION_DELETE` -> `ACTION_UNINSTALL_PACKAGE` -> App Info.
 */
object AppUninstallHelper {
    private const val TAG = "GlideUninstall"

    /**
     * Pure JVM-testable check for whether an installed app with [applicationFlags] can be uninstalled.
     * Updated system apps (`FLAG_UPDATED_SYSTEM_APP`) are allowed because Android lets users
     * uninstall their updates.
     */
    fun canUninstallPackage(applicationFlags: Int, isSelfPackage: Boolean): Boolean {
        if (isSelfPackage) return false
        val isSystem = (applicationFlags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystem = (applicationFlags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        return !isSystem || isUpdatedSystem
    }

    /**
     * Pure JVM-testable fallback chain executor verifying `ACTION_DELETE` ->
     * `ACTION_UNINSTALL_PACKAGE` -> `ACTION_APPLICATION_DETAILS_SETTINGS`.
     */
    fun runFallbackOrder(
        tryActionDelete: () -> Boolean,
        tryLegacyUninstall: () -> Boolean,
        tryAppInfo: () -> Boolean
    ): UninstallOutcome = when {
        tryActionDelete() -> UninstallOutcome.LAUNCHED_ACTION_DELETE
        tryLegacyUninstall() -> UninstallOutcome.LAUNCHED_LEGACY_UNINSTALL
        tryAppInfo() -> UninstallOutcome.OPENED_APP_INFO_FALLBACK
        else -> UninstallOutcome.FAILED
    }

    fun fallbackStepOrder(): List<UninstallStep> = listOf(
        UninstallStep.ACTION_DELETE,
        UninstallStep.ACTION_UNINSTALL_PACKAGE,
        UninstallStep.APP_DETAILS_SETTINGS
    )

    fun createDeleteIntent(
        packageName: String,
        userHandle: UserHandle? = null,
        includeNewTaskFlag: Boolean = true,
        includeUserExtra: Boolean = false
    ): Intent = Intent(Intent.ACTION_DELETE).apply {
        data = Uri.fromParts("package", packageName, null)
        if (includeNewTaskFlag) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (includeUserExtra && userHandle != null) {
            putExtra(Intent.EXTRA_USER, userHandle)
        }
    }

    @Suppress("DEPRECATION")
    fun createLegacyUninstallIntent(
        packageName: String,
        userHandle: UserHandle? = null,
        includeNewTaskFlag: Boolean = true,
        includeUserExtra: Boolean = false
    ): Intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE).apply {
        data = Uri.fromParts("package", packageName, null)
        if (includeNewTaskFlag) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (includeUserExtra && userHandle != null) {
            putExtra(Intent.EXTRA_USER, userHandle)
        }
    }

    fun createAppInfoIntent(
        packageName: String,
        includeNewTaskFlag: Boolean = true
    ): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", packageName, null)
        if (includeNewTaskFlag) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openAppInfo(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val activity = findActivity(context)
        val launchCtx = activity ?: context
        val intent = createAppInfoIntent(
            packageName = packageName,
            includeNewTaskFlag = activity == null
        )
        return try {
            launchCtx.startActivity(intent)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to open App Info for $packageName", t)
            Toast.makeText(context, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun uninstallApp(
        context: Context,
        packageName: String,
        userHandle: UserHandle? = null,
        knownCanUninstall: Boolean? = null
    ): UninstallOutcome {
        if (packageName.isBlank()) return UninstallOutcome.FAILED

        // 1. Self-uninstall guard -> open App Info instead
        if (packageName == context.packageName) {
            openAppInfo(context, packageName)
            return UninstallOutcome.OPENED_APP_INFO_SELF
        }

        // 2. Verify removability via PackageManager flags when possible
        val canUninstall = resolveCanUninstall(context, packageName, knownCanUninstall)
        if (!canUninstall) {
            Toast.makeText(context, R.string.system_app_cannot_uninstall, Toast.LENGTH_SHORT).show()
            return UninstallOutcome.SYSTEM_APP_BLOCKED
        }

        val activity = findActivity(context)
        val launchCtx = activity ?: context
        val needNewTask = activity == null
        val isOtherProfile = userHandle != null && userHandle != Process.myUserHandle()

        val outcome = runFallbackOrder(
            tryActionDelete = {
                tryLaunch(
                    launchCtx,
                    createDeleteIntent(
                        packageName = packageName,
                        userHandle = userHandle,
                        includeNewTaskFlag = needNewTask,
                        includeUserExtra = isOtherProfile
                    ),
                    "ACTION_DELETE",
                    packageName
                )
            },
            tryLegacyUninstall = {
                tryLaunch(
                    launchCtx,
                    createLegacyUninstallIntent(
                        packageName = packageName,
                        userHandle = userHandle,
                        includeNewTaskFlag = needNewTask,
                        includeUserExtra = isOtherProfile
                    ),
                    "ACTION_UNINSTALL_PACKAGE",
                    packageName
                )
            },
            tryAppInfo = {
                tryLaunch(
                    launchCtx,
                    createAppInfoIntent(
                        packageName = packageName,
                        includeNewTaskFlag = needNewTask
                    ),
                    "ACTION_APPLICATION_DETAILS_SETTINGS",
                    packageName
                )
            }
        )

        if (outcome == UninstallOutcome.FAILED) {
            Toast.makeText(context, R.string.uninstall_unavailable, Toast.LENGTH_SHORT).show()
        }
        return outcome
    }

    private fun resolveCanUninstall(
        context: Context,
        packageName: String,
        knownCanUninstall: Boolean?
    ): Boolean {
        val pm = context.packageManager
        val flags = runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            appInfo.flags
        }.getOrNull()

        return if (flags != null) {
            canUninstallPackage(flags, isSelfPackage = packageName == context.packageName)
        } else {
            // For work-profile packages not visible directly in personal PM, trust LauncherApps snapshot.
            knownCanUninstall ?: true
        }
    }

    private fun tryLaunch(
        context: Context,
        intent: Intent,
        stepLabel: String,
        packageName: String
    ): Boolean {
        return try {
            context.startActivity(intent)
            Log.d(TAG, "$stepLabel launched for $packageName")
            true
        } catch (anf: ActivityNotFoundException) {
            Log.w(TAG, "$stepLabel ActivityNotFoundException for $packageName: ${anf.message}")
            false
        } catch (se: SecurityException) {
            Log.w(TAG, "$stepLabel SecurityException for $packageName: ${se.message}")
            false
        } catch (t: Throwable) {
            Log.w(TAG, "$stepLabel unexpected error for $packageName: ${t.message}")
            false
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
