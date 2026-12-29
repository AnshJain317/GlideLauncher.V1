package com.example.pixelclonelauncher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/**
 * Lightweight optional AccessibilityService for non-root global launcher actions:
 * - Double-tap empty Home space -> GLOBAL_ACTION_LOCK_SCREEN
 * - Swipe down on Home -> GLOBAL_ACTION_NOTIFICATIONS
 *
 * canRetrieveWindowContent="false" so it never reads any screen content.
 */
class LauncherAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally unused; we only perform global actions requested by Home gestures.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instanceRef = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instanceRef = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<LauncherAccessibilityService>? = null

        fun isServiceEnabled(context: Context): Boolean {
            if (instanceRef?.get() != null) return true
            return runCatching {
                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val expected = ComponentName(context, LauncherAccessibilityService::class.java)
                enabledServices.split(":").any { entry ->
                    val parsed = ComponentName.unflattenFromString(entry)
                    parsed != null &&
                        parsed.packageName == expected.packageName &&
                        parsed.className == expected.className
                }
            }.getOrDefault(false)
        }

        fun performLockScreen(): Boolean {
            val service = instanceRef?.get() ?: return false
            return runCatching {
                service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }.getOrDefault(false)
        }

        fun performExpandNotifications(): Boolean {
            val service = instanceRef?.get() ?: return false
            return runCatching {
                service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            }.getOrDefault(false)
        }
    }
}
