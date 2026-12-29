package com.example.pixelclonelauncher.data.apps

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Bundle
import android.view.View

/**
 * Safely launches activities using [LauncherApps.startMainActivity] with smooth icon-anchored
 * clip-reveal/scale-up launch options and standard intent fallback.
 */
class AppLauncher(
    private val context: Context,
    private val launcherApps: LauncherApps
) {
    fun launch(
        app: AppInfo,
        sourceBounds: Rect? = null,
        options: Bundle? = null,
        anchorView: View? = null
    ): Boolean {
        val launchOptions = options ?: buildOriginOptions(anchorView, sourceBounds)
        return try {
            launcherApps.startMainActivity(app.componentName, app.userHandle, sourceBounds, launchOptions)
            true
        } catch (_: SecurityException) {
            fallbackLaunch(app, launchOptions)
        } catch (_: ActivityNotFoundException) {
            fallbackLaunch(app, launchOptions)
        } catch (_: IllegalArgumentException) {
            fallbackLaunch(app, launchOptions)
        }
    }

    private fun buildOriginOptions(anchorView: View?, sourceBounds: Rect?): Bundle? {
        if (sourceBounds == null || sourceBounds.isEmpty) return null
        val targetView = anchorView ?: return null
        val loc = IntArray(2)
        targetView.getLocationOnScreen(loc)
        val startX = (sourceBounds.left - loc[0]).coerceAtLeast(0)
        val startY = (sourceBounds.top - loc[1]).coerceAtLeast(0)
        val width = sourceBounds.width().coerceAtLeast(1)
        val height = sourceBounds.height().coerceAtLeast(1)
        return runCatching {
            ActivityOptions.makeClipRevealAnimation(targetView, startX, startY, width, height)
                .toBundle()
        }.getOrElse {
            runCatching {
                ActivityOptions.makeScaleUpAnimation(targetView, startX, startY, width, height)
                    .toBundle()
            }.getOrNull()
        }
    }

    private fun fallbackLaunch(app: AppInfo, options: Bundle?): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.componentName
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return runCatching {
            context.startActivity(intent, options)
            true
        }.getOrDefault(false)
    }
}
