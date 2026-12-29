package com.example.pixelclonelauncher.ui.home

import android.app.ActivityOptions
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Process
import android.os.UserHandle
import android.util.LruCache
import android.view.View
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Small in-memory LRU cache and safe launcher helper for pinned app shortcuts on Home & Dock.
 * All LauncherApps queries run strictly off the main thread.
 */
object PinnedShortcutHelper {
    private val iconCache = LruCache<String, ImageBitmap>(64)

    private fun cacheKey(pkg: String, shortcutId: String, userHandle: UserHandle): String =
        "${userHandle.hashCode()}/$pkg/$shortcutId"

    fun getCachedIcon(
        pkg: String,
        shortcutId: String,
        userHandle: UserHandle = Process.myUserHandle()
    ): ImageBitmap? = iconCache.get(cacheKey(pkg, shortcutId, userHandle))

    suspend fun loadShortcutIcon(
        context: Context,
        pkg: String,
        shortcutId: String,
        userHandle: UserHandle = Process.myUserHandle()
    ): ImageBitmap? {
        val key = cacheKey(pkg, shortcutId, userHandle)
        iconCache.get(key)?.let { return it }

        val appContext = context.applicationContext
        val bitmap = withContext(Dispatchers.IO) {
            val launcherApps = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                ?: return@withContext null
            if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) {
                return@withContext null
            }
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(pkg)
                setShortcutIds(listOf(shortcutId))
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            val info = try {
                launcherApps.getShortcuts(query, userHandle)?.firstOrNull()
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalStateException) {
                null
            } ?: return@withContext null

            runCatching {
                launcherApps.getShortcutIconDrawable(
                    info,
                    appContext.resources.displayMetrics.densityDpi
                )?.toBitmap(width = 144, height = 144)?.asImageBitmap()
            }.getOrNull()
        }

        if (bitmap != null) {
            iconCache.put(key, bitmap)
        }
        return bitmap
    }

    fun launchPinnedShortcut(
        context: Context,
        pkg: String,
        shortcutId: String,
        userHandle: UserHandle = Process.myUserHandle(),
        sourceBounds: Rect? = null,
        anchorView: View? = null
    ): Boolean {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: return false
        val options = if (sourceBounds != null && !sourceBounds.isEmpty && anchorView != null) {
            val loc = IntArray(2)
            anchorView.getLocationOnScreen(loc)
            val startX = (sourceBounds.left - loc[0]).coerceAtLeast(0)
            val startY = (sourceBounds.top - loc[1]).coerceAtLeast(0)
            runCatching {
                ActivityOptions.makeClipRevealAnimation(
                    anchorView,
                    startX,
                    startY,
                    sourceBounds.width().coerceAtLeast(1),
                    sourceBounds.height().coerceAtLeast(1)
                ).toBundle()
            }.getOrNull()
        } else {
            null
        }
        return try {
            launcherApps.startShortcut(pkg, shortcutId, sourceBounds, options, userHandle)
            true
        } catch (_: SecurityException) {
            Toast.makeText(context, "Unable to open shortcut", Toast.LENGTH_SHORT).show()
            false
        } catch (_: IllegalStateException) {
            Toast.makeText(context, "Shortcut is no longer available", Toast.LENGTH_SHORT).show()
            false
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to open shortcut", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
