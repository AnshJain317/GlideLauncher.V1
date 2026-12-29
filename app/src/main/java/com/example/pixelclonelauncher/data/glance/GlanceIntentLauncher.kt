package com.example.pixelclonelauncher.data.glance

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle

/**
 * Shared Android 14–17 safe launcher for At a Glance Smartspace PendingIntents and fallback
 * activity intents. Opts into Background Activity Launch (BAL) allowances so PendingIntents
 * from Alarms, Notifications, Maps, and MediaSessions reliably open from the Home screen.
 */
object GlanceIntentLauncher {

    private fun buildBalOptionsBundle(): Bundle? {
        return when {
            Build.VERSION.SDK_INT >= 36 -> runCatching {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
                    )
                    .toBundle()
            }.getOrNull()

            Build.VERSION.SDK_INT >= 34 -> runCatching {
                @Suppress("DEPRECATION")
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
            }.getOrNull()

            else -> null
        }
    }

    /**
     * Attempts to send [pendingIntent] with Android 14–17 BAL opt-in options.
     * Calls [fallback] immediately if [pendingIntent] is null or throws any exception.
     */
    fun sendPendingIntentSafely(
        context: Context,
        pendingIntent: PendingIntent?,
        fallback: () -> Unit
    ) {
        if (pendingIntent == null) {
            fallback()
            return
        }
        val optionsBundle = buildBalOptionsBundle()
        val sent = try {
            if (Build.VERSION.SDK_INT >= 34) {
                pendingIntent.send(optionsBundle)
            } else {
                pendingIntent.send(context, 0, null, null, null, null, optionsBundle)
            }
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
        if (!sent) {
            fallback()
        }
    }

    /**
     * Starts [intent] (with [Intent.FLAG_ACTIVITY_NEW_TASK]), or falls back to launching
     * [packageName]'s main launcher activity if [intent] is null, unresolved, or throws.
     */
    fun launchPackageOrIntent(
        context: Context,
        intent: Intent?,
        packageName: String? = null
    ): Boolean {
        if (intent != null) {
            val prepared = Intent(intent).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, prepared)) return true
        }
        if (!packageName.isNullOrBlank()) {
            val pkgIntent = runCatching {
                context.packageManager.getLaunchIntentForPackage(packageName)
            }.getOrNull()
            if (pkgIntent != null) {
                pkgIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (tryStartActivity(context, pkgIntent)) return true
            }
        }
        return false
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
