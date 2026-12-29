package com.example.pixelclonelauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Bundle

/**
 * Safely launches activities using [LauncherApps.startMainActivity] with standard intent fallback.
 */
class AppLauncher(
    private val context: Context,
    private val launcherApps: LauncherApps
) {
    fun launch(
        app: AppInfo,
        sourceBounds: Rect? = null,
        options: Bundle? = null
    ): Boolean {
        return try {
            launcherApps.startMainActivity(app.componentName, app.userHandle, sourceBounds, options)
            true
        } catch (_: SecurityException) {
            fallbackLaunch(app)
        } catch (_: ActivityNotFoundException) {
            fallbackLaunch(app)
        } catch (_: IllegalArgumentException) {
            fallbackLaunch(app)
        }
    }

    private fun fallbackLaunch(app: AppInfo): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.componentName
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
