package com.example.pixelclonelauncher.data.notifications

import android.app.PendingIntent
import androidx.compose.runtime.Immutable
import com.example.pixelclonelauncher.data.glance.LauncherNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

@Immutable
data class NotificationPreviewItem(
    val key: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?,
    val isClearable: Boolean
)

@Immutable
data class PackageNotificationBadge(
    val packageName: String,
    val count: Int,
    val previews: List<NotificationPreviewItem>
)

/**
 * Reactive hub publishing stock-Pixel filtered notification badge counts and long-press
 * previews from the existing [LauncherNotificationListenerService].
 */
object NotificationBadgeStore {

    private val _badgesByPackage = MutableStateFlow<Map<String, PackageNotificationBadge>>(emptyMap())
    val badgesByPackage: StateFlow<Map<String, PackageNotificationBadge>> = _badgesByPackage.asStateFlow()

    @Volatile
    private var listenerRef: WeakReference<LauncherNotificationListenerService>? = null

    fun attachListener(service: LauncherNotificationListenerService) {
        listenerRef = WeakReference(service)
    }

    fun detachListener(service: LauncherNotificationListenerService) {
        if (listenerRef?.get() === service) {
            listenerRef = null
        }
    }

    fun updateBadges(badges: Map<String, PackageNotificationBadge>) {
        _badgesByPackage.value = badges
    }

    fun clearAll() {
        _badgesByPackage.value = emptyMap()
    }

    /**
     * Dismisses the notification with [key] via the connected [LauncherNotificationListenerService]
     * and optimistically removes it from local state so the UI updates instantly.
     */
    fun dismissNotification(key: String) {
        val service = listenerRef?.get() ?: return
        runCatching { service.cancelNotification(key) }

        val current = _badgesByPackage.value
        if (current.isEmpty()) return

        var changed = false
        val updated = LinkedHashMap<String, PackageNotificationBadge>(current.size)
        for ((pkg, badge) in current) {
            val remaining = badge.previews.filterNot { it.key == key }
            if (remaining.size != badge.previews.size) {
                changed = true
                if (remaining.isNotEmpty()) {
                    updated[pkg] = badge.copy(
                        count = remaining.size,
                        previews = remaining
                    )
                }
            } else {
                updated[pkg] = badge
            }
        }
        if (changed) {
            _badgesByPackage.value = updated
        }
    }

    fun badgeForPackage(
        badges: Map<String, PackageNotificationBadge>,
        packageName: String?
    ): PackageNotificationBadge? {
        if (packageName.isNullOrBlank()) return null
        return badges[packageName]
    }

    fun countForPackage(
        badges: Map<String, PackageNotificationBadge>,
        packageName: String?
    ): Int = badgeForPackage(badges, packageName)?.count ?: 0

    fun aggregateCountForPackages(
        badges: Map<String, PackageNotificationBadge>,
        packageNames: Iterable<String>
    ): Int {
        if (badges.isEmpty()) return 0
        val seen = HashSet<String>()
        var total = 0
        for (pkg in packageNames) {
            if (seen.add(pkg)) {
                total += badges[pkg]?.count ?: 0
            }
        }
        return total
    }
}
