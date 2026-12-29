package com.example.pixelclonelauncher.data.search

import android.Manifest
import android.app.SearchManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.glance.CalendarMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class SettingsSearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val intentAction: String,
    val keywords: List<String> = emptyList(),
    val fallbackAction: String? = null
)

@Immutable
data class CalendarSearchResult(
    val eventId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val location: String?,
    val formattedWhen: String
)

@Immutable
data class ContactSearchResult(
    val contactId: Long,
    val lookupKey: String,
    val displayName: String,
    val phoneNumber: String?,
    val initials: String
)

enum class DeepLinkTarget {
    WEB,
    PLAY_STORE,
    YOUTUBE,
    MAPS
}

@Immutable
data class DeepLinkChipItem(
    val target: DeepLinkTarget,
    val label: String
)

@Immutable
data class UniversalSearchResults(
    val query: String = "",
    val shortcuts: List<DrawerShortcutResult> = emptyList(),
    val settings: List<SettingsSearchResult> = emptyList(),
    val calendarEvents: List<CalendarSearchResult> = emptyList(),
    val contacts: List<ContactSearchResult> = emptyList(),
    val deepLinks: List<DeepLinkChipItem> = emptyList()
) {
    val hasAnySection: Boolean
        get() = shortcuts.isNotEmpty() ||
            settings.isNotEmpty() ||
            calendarEvents.isNotEmpty() ||
            contacts.isNotEmpty()

    val hasAnyUniversalResult: Boolean
        get() = hasAnySection || deepLinks.isNotEmpty()
}

/**
 * Provides on-device universal search results for the App Drawer:
 * - App Shortcuts (up to 3, cached safely via [ShortcutSearchCache])
 * - Android Settings intents (up to 3 from curated local list, zero permissions)
 * - Calendar Events (up to 2 upcoming, ONLY when READ_CALENDAR is already granted)
 * - Contacts (up to 3, ONLY when READ_CONTACTS is already granted AND [searchContactsInDrawer] is enabled)
 * - "Search in apps" deep-link chips filtered to installed targets (always shown for non-blank query)
 */
class UniversalSearchProvider(
    context: Context,
    private val shortcutSearchCache: ShortcutSearchCache
) {
    private val appContext = context.applicationContext

    suspend fun search(
        rawQuery: String,
        allApps: List<AppInfo>,
        searchContactsEnabled: Boolean
    ): UniversalSearchResults = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            return@withContext UniversalSearchResults()
        }

        val deepLinks = buildDeepLinkChips()
        if (query.length < 2) {
            return@withContext UniversalSearchResults(
                query = query,
                deepLinks = deepLinks
            )
        }

        val shortcuts = shortcutSearchCache.searchShortcuts(
            rawQuery = query,
            allApps = allApps,
            maxResults = MAX_SHORTCUTS
        )
        val settings = searchSettings(query, maxResults = MAX_SETTINGS)
        val calendarEvents = if (hasPermission(Manifest.permission.READ_CALENDAR)) {
            searchUpcomingCalendarEvents(query, maxResults = MAX_CALENDAR_EVENTS)
        } else {
            emptyList()
        }
        val contacts = if (searchContactsEnabled && hasPermission(Manifest.permission.READ_CONTACTS)) {
            searchContacts(query, maxResults = MAX_CONTACTS)
        } else {
            emptyList()
        }

        UniversalSearchResults(
            query = query,
            shortcuts = shortcuts,
            settings = settings,
            calendarEvents = calendarEvents,
            contacts = contacts,
            deepLinks = deepLinks
        )
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private fun searchSettings(query: String, maxResults: Int): List<SettingsSearchResult> {
        val lowerQ = query.lowercase(Locale.ROOT)
        val scored = ArrayList<Pair<SettingsSearchResult, Int>>()
        for (item in CURATED_SETTINGS) {
            var bestScore = DrawerSearchEngine.scoreText(item.title, query)
            if (bestScore < DrawerSearchEngine.TIER_SUBSTRING) {
                for (kw in item.keywords) {
                    val kwScore = DrawerSearchEngine.scoreText(kw, query)
                    // Slightly discount keyword hits relative to direct title matches
                    val adjusted = if (kwScore >= DrawerSearchEngine.TIER_EXACT) {
                        DrawerSearchEngine.TIER_PREFIX - 10
                    } else if (kwScore > 0) {
                        kwScore - 40
                    } else {
                        0
                    }
                    if (adjusted > bestScore) bestScore = adjusted
                }
            }
            if (bestScore == 0 && item.subtitle.lowercase(Locale.ROOT).contains(lowerQ)) {
                bestScore = DrawerSearchEngine.TIER_SUBSEQUENCE
            }
            if (bestScore >= DrawerSearchEngine.TIER_FUZZY_TYPO) {
                scored.add(item to bestScore)
            }
        }
        scored.sortWith { a, b ->
            val cmp = b.second.compareTo(a.second)
            if (cmp != 0) cmp else a.first.title.compareTo(b.first.title)
        }
        return scored.take(maxResults).map { it.first }
    }

    private fun searchUpcomingCalendarEvents(
        query: String,
        maxResults: Int
    ): List<CalendarSearchResult> {
        val now = System.currentTimeMillis()
        val queryStart = now - 24 * 3_600_000L
        val endWindow = now + CALENDAR_LOOKAHEAD_DAYS * 24L * 3_600_000L
        val localToday = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

        return runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, queryStart)
            ContentUris.appendId(builder, endWindow)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.STATUS
            )
            val selection = "${CalendarContract.Instances.VISIBLE} = 1 AND " +
                "${CalendarContract.Instances.STATUS} != ${CalendarContract.Events.STATUS_CANCELED}"
            val sortOrder = "${CalendarContract.Instances.BEGIN} ASC"

            val scored = ArrayList<Pair<CalendarSearchResult, Int>>()
            val seenEventIds = HashSet<Long>()

            appContext.contentResolver.query(
                builder.build(),
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val eventIdCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val beginCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val locCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)

                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(eventIdCol)
                    if (eventId in seenEventIds) continue
                    val title = cursor.getString(titleCol)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val begin = cursor.getLong(beginCol)
                    val end = cursor.getLong(endCol)
                    val isAllDay = cursor.getInt(allDayCol) == 1
                    val location = cursor.getString(locCol)?.trim()?.takeIf { it.isNotEmpty() }

                    val formattedWhen = if (isAllDay) {
                        val startUtcDate = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                        val endUtcExclusive = Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate()
                        if (!endUtcExclusive.isAfter(localToday)) continue
                        when {
                            !localToday.isBefore(startUtcDate) -> "Today • All day"
                            startUtcDate == localToday.plusDays(1) -> "Tomorrow • All day"
                            else -> "${startUtcDate.format(dateFmt)} • All day"
                        }
                    } else {
                        if (end <= now) continue
                        val startLocal = Instant.ofEpochMilli(begin).atZone(zone)
                        val startDate = startLocal.toLocalDate()
                        val dayLabel = when {
                            begin <= now -> "Now"
                            startDate == localToday -> "Today"
                            startDate == localToday.plusDays(1) -> "Tomorrow"
                            else -> startDate.format(dateFmt)
                        }
                        if (begin <= now) {
                            "Ongoing • until ${Instant.ofEpochMilli(end).atZone(zone).format(timeFmt)}"
                        } else {
                            "$dayLabel, ${startLocal.format(timeFmt)}"
                        }
                    }

                    val titleScore = DrawerSearchEngine.scoreText(title, query)
                    val locScore = location?.let { DrawerSearchEngine.scoreText(it, query) - 60 } ?: 0
                    val score = maxOf(titleScore, locScore)
                    if (score >= DrawerSearchEngine.TIER_FUZZY_TYPO) {
                        seenEventIds.add(eventId)
                        scored.add(
                            CalendarSearchResult(
                                eventId = eventId,
                                title = title,
                                startMillis = begin,
                                endMillis = end,
                                isAllDay = isAllDay,
                                location = location,
                                formattedWhen = formattedWhen
                            ) to score
                        )
                    }
                }
            }

            scored.sortWith { a, b ->
                val cmp = b.second.compareTo(a.second)
                if (cmp != 0) cmp else a.first.startMillis.compareTo(b.first.startMillis)
            }
            scored.take(maxResults).map { it.first }
        }.getOrDefault(emptyList())
    }

    private fun searchContacts(query: String, maxResults: Int): List<ContactSearchResult> {
        return runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ?"
            val args = arrayOf("%$query%")

            val results = LinkedHashMap<Long, ContactSearchResult>()
            val scored = ArrayList<Pair<ContactSearchResult, Int>>()

            appContext.contentResolver.query(
                uri,
                projection,
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.STARRED} DESC, " +
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val lookupCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idCol)
                    if (results.containsKey(contactId)) continue
                    val name = cursor.getString(nameCol)?.trim().orEmpty()
                    if (name.isEmpty()) continue
                    val lookupKey = cursor.getString(lookupCol).orEmpty()
                    val number = cursor.getString(numCol)?.trim()?.takeIf { it.isNotEmpty() }
                    val score = DrawerSearchEngine.scoreText(name, query).coerceAtLeast(1)
                    val entry = ContactSearchResult(
                        contactId = contactId,
                        lookupKey = lookupKey,
                        displayName = name,
                        phoneNumber = number,
                        initials = computeInitials(name)
                    )
                    results[contactId] = entry
                    scored.add(entry to score)
                    if (scored.size >= 24) break
                }
            }

            scored.sortWith { a, b ->
                val cmp = b.second.compareTo(a.second)
                if (cmp != 0) cmp else a.first.displayName.compareTo(b.first.displayName, ignoreCase = true)
            }
            scored.take(maxResults).map { it.first }
        }.getOrDefault(emptyList())
    }

    private fun buildDeepLinkChips(): List<DeepLinkChipItem> {
        val chips = ArrayList<DeepLinkChipItem>(4)
        val hasGoogleApp = isPackageInstalled(PKG_GOOGLE_APP)
        if (canResolve(Intent(Intent.ACTION_WEB_SEARCH)) || canResolveUrl("https://www.google.com/search?q=test")) {
            chips.add(
                DeepLinkChipItem(
                    target = DeepLinkTarget.WEB,
                    label = if (hasGoogleApp) "Google" else "Web"
                )
            )
        }
        if (canResolve(Intent(Intent.ACTION_VIEW, "market://search?q=test".toUri()))) {
            chips.add(DeepLinkChipItem(target = DeepLinkTarget.PLAY_STORE, label = "Play Store"))
        }
        if (isPackageInstalled(PKG_YOUTUBE) || canResolveUrl("https://www.youtube.com/results?search_query=test")) {
            chips.add(DeepLinkChipItem(target = DeepLinkTarget.YOUTUBE, label = "YouTube"))
        }
        if (isPackageInstalled(PKG_MAPS) || canResolve(Intent(Intent.ACTION_VIEW, "geo:0,0?q=test".toUri()))) {
            chips.add(DeepLinkChipItem(target = DeepLinkTarget.MAPS, label = "Maps"))
        }
        return chips
    }

    private fun canResolve(intent: Intent): Boolean = runCatching {
        val pm = appContext.packageManager
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        resolved != null
    }.getOrDefault(false)

    private fun canResolveUrl(url: String): Boolean =
        canResolve(Intent(Intent.ACTION_VIEW, url.toUri()))

    private fun isPackageInstalled(pkg: String): Boolean = runCatching {
        val pm = appContext.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
        true
    }.getOrDefault(false)

    companion object {
        private const val MAX_SHORTCUTS = 3
        private const val MAX_SETTINGS = 3
        private const val MAX_CALENDAR_EVENTS = 2
        private const val MAX_CONTACTS = 3
        private const val CALENDAR_LOOKAHEAD_DAYS = 30

        private const val PKG_GOOGLE_APP = "com.google.android.googlequicksearchbox"
        private const val PKG_YOUTUBE = "com.google.android.youtube"
        private const val PKG_MAPS = "com.google.android.apps.maps"

        fun isSpeechRecognitionAvailable(context: Context): Boolean = runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
            }
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                ) != null
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
            }
        }.getOrDefault(false)

        fun launchSetting(context: Context, result: SettingsSearchResult): Boolean {
            val primary = Intent(result.intentAction).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, primary)) return true
            val fallback = result.fallbackAction?.let { action ->
                Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            if (fallback != null && tryStart(context, fallback)) return true
            val rootSettings = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return tryStart(context, rootSettings).also { ok ->
                if (!ok) showUnavailable(context)
            }
        }

        fun launchCalendarEvent(context: Context, event: CalendarSearchResult) {
            CalendarMonitor.openCalendarEvent(context, event.eventId)
        }

        fun openContact(context: Context, contact: ContactSearchResult): Boolean {
            val uri = if (contact.lookupKey.isNotEmpty()) {
                ContactsContract.Contacts.getLookupUri(contact.contactId, contact.lookupKey)
            } else {
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.contactId)
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return tryStart(context, intent).also { if (!it) showUnavailable(context) }
        }

        fun dialContact(context: Context, phoneNumber: String): Boolean {
            val intent = Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(phoneNumber)}".toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return tryStart(context, intent).also { if (!it) showUnavailable(context) }
        }

        fun messageContact(context: Context, phoneNumber: String): Boolean {
            val intent = Intent(Intent.ACTION_SENDTO, "smsto:${Uri.encode(phoneNumber)}".toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return tryStart(context, intent).also { if (!it) showUnavailable(context) }
        }

        fun launchWebSearch(context: Context, query: String): Boolean {
            val encoded = Uri.encode(query.trim())
            val webIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(SearchManager.QUERY, query.trim())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, webIntent)) return true
            return tryStart(
                context,
                Intent(Intent.ACTION_VIEW, "https://www.google.com/search?q=$encoded".toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            ).also { if (!it) showUnavailable(context) }
        }

        fun launchDeepLink(context: Context, target: DeepLinkTarget, rawQuery: String): Boolean {
            val query = rawQuery.trim()
            if (query.isEmpty()) return false
            val encoded = Uri.encode(query)

            val ok = when (target) {
                DeepLinkTarget.WEB -> launchWebSearch(context, query)

                DeepLinkTarget.PLAY_STORE -> {
                    tryStart(
                        context,
                        Intent(Intent.ACTION_VIEW, "market://search?q=$encoded".toUri()).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    ) || tryStart(
                        context,
                        Intent(
                            Intent.ACTION_VIEW,
                            "https://play.google.com/store/search?q=$encoded&c=apps".toUri()
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    )
                }

                DeepLinkTarget.YOUTUBE -> {
                    tryStart(
                        context,
                        Intent(Intent.ACTION_SEARCH).apply {
                            `package` = PKG_YOUTUBE
                            putExtra(SearchManager.QUERY, query)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    ) || tryStart(
                        context,
                        Intent(
                            Intent.ACTION_VIEW,
                            "https://www.youtube.com/results?search_query=$encoded".toUri()
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    )
                }

                DeepLinkTarget.MAPS -> {
                    tryStart(
                        context,
                        Intent(Intent.ACTION_VIEW, "geo:0,0?q=$encoded".toUri()).apply {
                            `package` = PKG_MAPS
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    ) || tryStart(
                        context,
                        Intent(Intent.ACTION_VIEW, "geo:0,0?q=$encoded".toUri()).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    ) || tryStart(
                        context,
                        Intent(
                            Intent.ACTION_VIEW,
                            "https://www.google.com/maps/search/?api=1&query=$encoded".toUri()
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    )
                }
            }

            if (!ok) showUnavailable(context)
            return ok
        }

        private fun computeInitials(name: String): String {
            val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "?"
                parts.size == 1 -> parts[0].take(1).uppercase(Locale.getDefault())
                else -> (parts[0].take(1) + parts.last().take(1)).uppercase(Locale.getDefault())
            }
        }

        private fun tryStart(context: Context, intent: Intent): Boolean = try {
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }

        private fun showUnavailable(context: Context) {
            Toast.makeText(context, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
        }

        // Curated local list of ~26 common Android Settings intents (zero permissions required).
        private val CURATED_SETTINGS: List<SettingsSearchResult> = listOf(
            SettingsSearchResult(
                id = "wifi",
                title = "Wi-Fi",
                subtitle = "Network & internet settings",
                intentAction = Settings.ACTION_WIFI_SETTINGS,
                keywords = listOf("wifi", "wi-fi", "wireless", "internet", "network", "wlan")
            ),
            SettingsSearchResult(
                id = "bluetooth",
                title = "Bluetooth",
                subtitle = "Connected devices & pairing",
                intentAction = Settings.ACTION_BLUETOOTH_SETTINGS,
                keywords = listOf("bluetooth", "bt", "headphones", "earbuds", "pair", "devices")
            ),
            SettingsSearchResult(
                id = "display",
                title = "Display",
                subtitle = "Brightness, timeout & screen size",
                intentAction = Settings.ACTION_DISPLAY_SETTINGS,
                keywords = listOf("display", "screen", "brightness", "timeout", "refresh", "font")
            ),
            SettingsSearchResult(
                id = "sound",
                title = "Sound & vibration",
                subtitle = "Volume, ringtone & haptics",
                intentAction = Settings.ACTION_SOUND_SETTINGS,
                keywords = listOf("sound", "audio", "volume", "ringtone", "vibration", "haptics", "mute")
            ),
            SettingsSearchResult(
                id = "battery",
                title = "Battery",
                subtitle = "Usage, saver & charging",
                intentAction = Intent.ACTION_POWER_USAGE_SUMMARY,
                keywords = listOf("battery", "power", "charging", "saver", "percent"),
                fallbackAction = Settings.ACTION_BATTERY_SAVER_SETTINGS
            ),
            SettingsSearchResult(
                id = "storage",
                title = "Storage",
                subtitle = "Free up space & manage files",
                intentAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                keywords = listOf("storage", "space", "memory", "disk", "gb", "files")
            ),
            SettingsSearchResult(
                id = "apps",
                title = "Apps",
                subtitle = "All apps, permissions & storage",
                intentAction = Settings.ACTION_APPLICATION_SETTINGS,
                keywords = listOf("apps", "applications", "uninstall", "permissions", "manage apps")
            ),
            SettingsSearchResult(
                id = "notifications",
                title = "Notifications",
                subtitle = "App alerts, history & bubbles",
                intentAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
                } else {
                    Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                },
                keywords = listOf("notifications", "alerts", "badges", "sound", "banners"),
                fallbackAction = Settings.ACTION_SETTINGS
            ),
            SettingsSearchResult(
                id = "wallpaper",
                title = "Wallpaper & style",
                subtitle = "Wallpaper, colors & themed icons",
                intentAction = Intent.ACTION_SET_WALLPAPER,
                keywords = listOf("wallpaper", "style", "theme", "colors", "background")
            ),
            SettingsSearchResult(
                id = "accessibility",
                title = "Accessibility",
                subtitle = "TalkBack, display & interaction",
                intentAction = Settings.ACTION_ACCESSIBILITY_SETTINGS,
                keywords = listOf("accessibility", "talkback", "magnification", "captions", "contrast")
            ),
            SettingsSearchResult(
                id = "security",
                title = "Security & privacy",
                subtitle = "Screen lock, fingerprint & updates",
                intentAction = Settings.ACTION_SECURITY_SETTINGS,
                keywords = listOf("security", "lock", "fingerprint", "biometric", "face", "pin", "password")
            ),
            SettingsSearchResult(
                id = "location",
                title = "Location",
                subtitle = "GPS & app location access",
                intentAction = Settings.ACTION_LOCATION_SOURCE_SETTINGS,
                keywords = listOf("location", "gps", "maps", "tracking")
            ),
            SettingsSearchResult(
                id = "dark_theme",
                title = "Dark theme",
                subtitle = "Switch between light & dark appearance",
                intentAction = Settings.ACTION_DISPLAY_SETTINGS,
                keywords = listOf("dark", "dark theme", "dark mode", "night", "light mode")
            ),
            SettingsSearchResult(
                id = "language",
                title = "Languages",
                subtitle = "System & app languages",
                intentAction = Settings.ACTION_LOCALE_SETTINGS,
                keywords = listOf("language", "locale", "region", "keyboard", "input")
            ),
            SettingsSearchResult(
                id = "developer",
                title = "Developer options",
                subtitle = "USB debugging, animations & logs",
                intentAction = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
                keywords = listOf("developer", "dev", "usb", "adb", "debugging", "animation scale")
            ),
            SettingsSearchResult(
                id = "about_phone",
                title = "About phone",
                subtitle = "Android version, model & build",
                intentAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
                keywords = listOf("about", "about phone", "version", "android", "build", "imei", "model")
            ),
            SettingsSearchResult(
                id = "default_apps",
                title = "Default apps",
                subtitle = "Home app, browser, phone & SMS",
                intentAction = Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
                keywords = listOf("default", "default apps", "launcher", "home app", "browser")
            ),
            SettingsSearchResult(
                id = "network",
                title = "Network & internet",
                subtitle = "SIMs, airplane mode & data",
                intentAction = Settings.ACTION_WIRELESS_SETTINGS,
                keywords = listOf("network", "airplane", "sim", "mobile", "data", "vpn")
            ),
            SettingsSearchResult(
                id = "privacy",
                title = "Privacy",
                subtitle = "Permission manager & controls",
                intentAction = Settings.ACTION_PRIVACY_SETTINGS,
                keywords = listOf("privacy", "permissions", "mic", "camera", "clipboard")
            ),
            SettingsSearchResult(
                id = "date_time",
                title = "Date & time",
                subtitle = "Time zone & 24-hour format",
                intentAction = Settings.ACTION_DATE_SETTINGS,
                keywords = listOf("date", "time", "clock", "timezone", "24 hour")
            ),
            SettingsSearchResult(
                id = "hotspot",
                title = "Hotspot & tethering",
                subtitle = "Share mobile connection",
                intentAction = Settings.ACTION_WIRELESS_SETTINGS,
                keywords = listOf("hotspot", "tethering", "share internet", "wifi hotspot")
            ),
            SettingsSearchResult(
                id = "mobile_data",
                title = "Mobile network",
                subtitle = "SIM, 5G & data roaming",
                intentAction = Settings.ACTION_DATA_ROAMING_SETTINGS,
                keywords = listOf("mobile", "cellular", "5g", "lte", "roaming", "sim")
            ),
            SettingsSearchResult(
                id = "dnd",
                title = "Do Not Disturb",
                subtitle = "Silence calls & notifications",
                intentAction = Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
                keywords = listOf("dnd", "do not disturb", "silent", "focus", "quiet"),
                fallbackAction = Settings.ACTION_SOUND_SETTINGS
            ),
            SettingsSearchResult(
                id = "cast",
                title = "Cast",
                subtitle = "Mirror screen to TV or display",
                intentAction = Settings.ACTION_CAST_SETTINGS,
                keywords = listOf("cast", "chromecast", "mirror", "screen share", "tv")
            ),
            SettingsSearchResult(
                id = "nfc",
                title = "NFC",
                subtitle = "Tap to pay & contactless",
                intentAction = Settings.ACTION_NFC_SETTINGS,
                keywords = listOf("nfc", "tap to pay", "contactless", "wallet")
            ),
            SettingsSearchResult(
                id = "system",
                title = "Settings",
                subtitle = "Open Android system settings",
                intentAction = Settings.ACTION_SETTINGS,
                keywords = listOf("settings", "system", "preferences")
            )
        )
    }
}
