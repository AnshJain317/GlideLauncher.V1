package com.example.pixelclonelauncher.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.core.net.toUri
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut

/**
 * Standard, non-OEM implicit Android intents for the Search Pill and At a Glance slot.
 * Every launcher call gracefully falls back and catches missing handlers so the launcher never crashes.
 */
object SearchIntents {

    fun openCalendar(context: Context) {
        val calendarIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALENDAR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val uriFallback = Intent(Intent.ACTION_VIEW).apply {
            data = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, calendarIntent) && !tryStart(context, uriFallback)) {
            showUnavailable(context)
        }
    }

    fun openWallpaperPicker(context: Context) {
        val setWallpaper = Intent(Intent.ACTION_SET_WALLPAPER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(
            setWallpaper,
            context.getString(R.string.menu_wallpaper_style)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, chooser) && !tryStart(context, setWallpaper)) {
            showUnavailable(context)
        }
    }

    fun openSearch(
        context: Context,
        provider: SearchBarProvider = SearchBarProvider.GOOGLE,
        fallbackOpenDrawerSearch: () -> Unit
    ) {
        when (provider) {
            SearchBarProvider.GOOGLE -> {
                val webSearch = Intent(Intent.ACTION_WEB_SEARCH).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val assist = Intent(Intent.ACTION_ASSIST).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (!tryStart(context, webSearch) && !tryStart(context, assist)) {
                    fallbackOpenDrawerSearch()
                }
            }

            SearchBarProvider.DUCKDUCKGO -> {
                val ddgApp = context.packageManager.getLaunchIntentForPackage("com.duckduckgo.mobile.android")
                    ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                if (ddgApp == null || !tryStart(context, ddgApp)) {
                    if (!openUrl(context, "https://duckduckgo.com/")) {
                        fallbackOpenDrawerSearch()
                    }
                }
            }

            SearchBarProvider.BRAVE -> {
                val braveApp = context.packageManager.getLaunchIntentForPackage("com.brave.browser")
                    ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                if (braveApp == null || !tryStart(context, braveApp)) {
                    if (!openUrl(context, "https://search.brave.com/")) {
                        fallbackOpenDrawerSearch()
                    }
                }
            }

            SearchBarProvider.LOCAL_APP_SEARCH -> {
                fallbackOpenDrawerSearch()
            }
        }
    }

    /**
     * Attempts to expand the notification shade via StatusBarManager fallback (works on some OEMs
     * with EXPAND_STATUS_BAR permission). Returns true if the call succeeded without exception.
     */
    @Suppress("PrivateApi")
    fun tryExpandNotificationsViaStatusBar(context: Context): Boolean {
        return runCatching {
            val service = context.getSystemService("statusbar") ?: return false
            val clazz = Class.forName("android.app.StatusBarManager")
            val method = clazz.getMethod("expandNotificationsPanel")
            method.invoke(service)
            true
        }.getOrDefault(false)
    }

    fun openVoiceSearch(context: Context) {
        val voiceSearch = Intent(RecognizerIntent.ACTION_WEB_SEARCH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val voiceCommand = Intent(Intent.ACTION_VOICE_COMMAND).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, voiceSearch) && !tryStart(context, voiceCommand)) {
            showUnavailable(context)
        }
    }

    fun openVisualSearch(context: Context) {
        val lensWeb = Intent(Intent.ACTION_VIEW, "https://lens.google.com/".toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val cameraFallback = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val deepLink = Intent(Intent.ACTION_VIEW, "googleapp://lens".toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, deepLink) &&
            !tryStart(context, lensWeb) &&
            !tryStart(context, cameraFallback)
        ) {
            showUnavailable(context)
        }
    }

    fun openPillShortcut(context: Context, shortcut: SearchPillShortcut) {
        val launched = when (shortcut) {
            SearchPillShortcut.GEMINI_LIVE -> {
                tryStart(context, newTask(Intent.ACTION_ASSIST)) ||
                    tryStart(context, newTask(Intent.ACTION_VOICE_COMMAND))
            }

            SearchPillShortcut.TRANSLATE -> {
                tryStart(context, newTask(Intent.ACTION_TRANSLATE)) ||
                    openUrl(context, "https://translate.google.com/")
            }

            SearchPillShortcut.SONG_SEARCH -> {
                tryStart(context, newTask(Intent.ACTION_VOICE_COMMAND)) ||
                    openUrl(context, "https://www.google.com/search?q=identify+song")
            }

            SearchPillShortcut.WEATHER -> {
                openUrl(context, "https://www.google.com/search?q=weather")
            }

            SearchPillShortcut.DICTIONARY -> {
                tryStart(context, newTask(Intent.ACTION_DEFINE)) ||
                    openUrl(context, "https://www.google.com/search?q=define")
            }
        }
        if (!launched) {
            showUnavailable(context)
        }
    }

    private fun newTask(action: String): Intent = Intent(action).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun openUrl(context: Context, url: String): Boolean =
        tryStart(
            context,
            Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun showUnavailable(context: Context) {
        Toast.makeText(context, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
    }
}
