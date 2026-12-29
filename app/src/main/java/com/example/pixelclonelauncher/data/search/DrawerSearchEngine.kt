package com.example.pixelclonelauncher.data.search

import android.app.ActivityOptions
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.AppLaunchStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Pure Kotlin, zero-allocation-friendly fuzzy search & ranking engine for the App Drawer.
 *
 * Scoring tiers (highest to lowest):
 * 1. Exact match (case-insensitive)
 * 2. Prefix match on app name
 * 3. Word-start / initials / acronym match (e.g. "ytm" -> "YT Music", "ps" -> "Play Store", "tm" -> "TMoble")
 * 4. Contiguous substring match
 * 5. Typo-tolerant Damerau-Levenshtein match (<= 1 edit for 3..5 chars, <= 2 edits for >= 6 chars)
 * 6. Ordered subsequence match (e.g. "gmil" -> "Gmail")
 * 7. Package name substring fallback
 *
 * Tie-breakers: higher match score -> recent/frequent usage boost -> alphabetical.
 */
object DrawerSearchEngine {

    const val TIER_EXACT = 1000
    const val TIER_PREFIX = 850
    const val TIER_WORD_START_ACRONYM = 700
    const val TIER_SUBSTRING = 520
    const val TIER_FUZZY_TYPO = 340
    const val TIER_SUBSEQUENCE = 180
    const val TIER_PACKAGE = 100

    fun rankApps(
        allApps: List<AppInfo>,
        rawQuery: String,
        launchStats: Map<String, AppLaunchStat> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): List<AppInfo> {
        val query = normalizeQuery(rawQuery)
        if (query.isEmpty()) return allApps

        val queryCompact = query.filter { !it.isWhitespace() }
        if (queryCompact.isEmpty()) return allApps

        data class RankedApp(
            val app: AppInfo,
            val score: Int,
            val usageBoost: Double,
            val lowerLabel: String
        )

        val matches = ArrayList<RankedApp>(min(allApps.size, 32))
        for (app in allApps) {
            val score = scoreApp(app, query, queryCompact)
            if (score > 0) {
                val stat = launchStats[app.statsKey]
                val usageBoost = computeUsageBoost(stat, nowMs)
                matches.add(
                    RankedApp(
                        app = app,
                        score = score,
                        usageBoost = usageBoost,
                        lowerLabel = app.label.lowercase(Locale.ROOT)
                    )
                )
            }
        }

        matches.sortWith { a, b ->
            val scoreCmp = b.score.compareTo(a.score)
            if (scoreCmp != 0) return@sortWith scoreCmp
            val usageCmp = b.usageBoost.compareTo(a.usageBoost)
            if (usageCmp != 0) return@sortWith usageCmp
            val labelCmp = a.lowerLabel.compareTo(b.lowerLabel)
            if (labelCmp != 0) labelCmp else a.app.packageName.compareTo(b.app.packageName)
        }

        return matches.map { it.app }
    }

    /**
     * Scores a single target label against a query string using the exact same fuzzy tiers.
     * Useful for App Shortcuts, Settings, Calendar Events, and Contacts.
     */
    fun scoreText(targetRaw: String, queryRaw: String): Int {
        val query = normalizeQuery(queryRaw)
        if (query.isEmpty()) return 0
        val queryCompact = query.filter { !it.isWhitespace() }
        if (queryCompact.isEmpty()) return 0
        return scoreLabel(targetRaw, query, queryCompact)
    }

    private fun scoreApp(app: AppInfo, query: String, queryCompact: String): Int {
        val labelScore = scoreLabel(app.label, query, queryCompact)
        if (labelScore > 0) return labelScore

        val lowerPkg = app.packageName.lowercase(Locale.ROOT)
        if (lowerPkg.contains(queryCompact)) {
            return TIER_PACKAGE
        }
        return 0
    }

    private fun scoreLabel(targetRaw: String, query: String, queryCompact: String): Int {
        val target = normalizeQuery(targetRaw)
        if (target.isEmpty()) return 0
        val targetCompact = target.filter { !it.isWhitespace() }

        // 1. Exact match (case-insensitive)
        if (target == query || targetCompact == queryCompact) {
            return TIER_EXACT
        }

        // 2. Prefix match on app name
        if (target.startsWith(query) || targetCompact.startsWith(queryCompact)) {
            val closeness = ((queryCompact.length.toFloat() / targetCompact.length.coerceAtLeast(1)) * 40f).toInt()
            return TIER_PREFIX + closeness.coerceIn(0, 40)
        }

        // 3. Word-start / initials / acronym match
        val words = splitWords(targetRaw)
        if (words.isNotEmpty()) {
            val acronymScore = scoreAcronymOrWordStart(words, query, queryCompact)
            if (acronymScore > 0) return acronymScore
        }

        // 4. Contiguous substring match
        val subIdx = target.indexOf(query)
        if (subIdx >= 0) {
            val posBonus = (40 - min(subIdx * 2, 40)).coerceAtLeast(0)
            return TIER_SUBSTRING + posBonus
        }
        val compactIdx = targetCompact.indexOf(queryCompact)
        if (compactIdx >= 0) {
            val posBonus = (30 - min(compactIdx * 2, 30)).coerceAtLeast(0)
            return TIER_SUBSTRING + posBonus
        }

        // 5. Typo-tolerant Damerau-Levenshtein match
        val maxDistance = when {
            queryCompact.length in 3..5 -> 1
            queryCompact.length >= 6 -> 2
            else -> 0
        }
        if (maxDistance > 0) {
            val fuzzyScore = scoreDamerauLevenshtein(targetCompact, words, queryCompact, maxDistance)
            if (fuzzyScore > 0) return fuzzyScore
        }

        // 6. Ordered subsequence match
        val subseqScore = scoreSubsequence(target, words, queryCompact)
        if (subseqScore > 0) return subseqScore

        return 0
    }

    private fun scoreAcronymOrWordStart(words: List<String>, query: String, queryCompact: String): Int {
        // Pure initials acronym (e.g. "ps" -> ["play", "store"], "tm" -> ["t", "moble"])
        if (queryCompact.length in 2..words.size) {
            val initials = buildString(words.size) {
                words.forEach { if (it.isNotEmpty()) append(it[0]) }
            }
            if (initials == queryCompact) {
                return TIER_WORD_START_ACRONYM + 70
            }
            if (initials.startsWith(queryCompact)) {
                return TIER_WORD_START_ACRONYM + 55
            }
        }

        // Flexible word-start acronym allowing multiple leading chars from a word
        // (e.g. "ytm" -> ["yt", "music"], "gma" -> ["google", "maps"])
        if (queryCompact.length >= 2 && words.size >= 2) {
            if (matchesWordPrefixChain(words, queryCompact, 0, 0, usedWords = 0)) {
                return TIER_WORD_START_ACRONYM + 45
            }
        }

        // Prefix of any individual non-first word (e.g. "music" -> "YT Music", "store" -> "Play Store")
        for (i in words.indices) {
            val word = words[i]
            if (word.startsWith(queryCompact) || (query.contains(' ') && word.startsWith(query))) {
                val bonus = if (i == 0) 40 else (30 - min(i * 4, 24)).coerceAtLeast(0)
                return TIER_WORD_START_ACRONYM + bonus
            }
        }

        return 0
    }

    private fun matchesWordPrefixChain(
        words: List<String>,
        query: String,
        wordIdx: Int,
        queryIdx: Int,
        usedWords: Int
    ): Boolean {
        if (queryIdx == query.length) return usedWords >= 2
        if (wordIdx >= words.size) return false

        val word = words[wordIdx]
        var maxTake = 0
        while (maxTake < word.length &&
            queryIdx + maxTake < query.length &&
            word[maxTake] == query[queryIdx + maxTake]
        ) {
            maxTake++
        }

        // Try taking 1..maxTake characters from the start of the current word
        for (take in maxTake downTo 1) {
            if (matchesWordPrefixChain(words, query, wordIdx + 1, queryIdx + take, usedWords + 1)) {
                return true
            }
        }
        // Also allow skipping this word if we haven't started matching yet or between words
        return matchesWordPrefixChain(words, query, wordIdx + 1, queryIdx, usedWords)
    }

    private fun scoreDamerauLevenshtein(
        targetCompact: String,
        words: List<String>,
        queryCompact: String,
        maxDistance: Int
    ): Int {
        var bestDist = maxDistance + 1
        var bestBonus = 0

        fun evaluateCandidate(candidate: String, bonus: Int) {
            if (candidate.isEmpty()) return
            if (abs(candidate.length - queryCompact.length) > maxDistance) return
            val dist = damerauLevenshtein(queryCompact, candidate, maxDistance)
            if (dist <= maxDistance) {
                if (dist < bestDist || (dist == bestDist && bonus > bestBonus)) {
                    bestDist = dist
                    bestBonus = bonus
                }
            }
        }

        // Full label match (highest fuzzy bonus)
        evaluateCandidate(targetCompact, bonus = 40)

        // Prefix window of full label for partial typos (e.g. "calnd" -> "calendar")
        if (targetCompact.length > queryCompact.length) {
            for (delta in -maxDistance..maxDistance) {
                val len = queryCompact.length + delta
                if (len in 2 until targetCompact.length) {
                    evaluateCandidate(targetCompact.substring(0, len), bonus = 28)
                }
            }
        }

        // Individual words and their prefixes
        for (i in words.indices) {
            val word = words[i]
            val wordBonus = if (i == 0) 24 else 14
            evaluateCandidate(word, bonus = wordBonus)
            if (word.length > queryCompact.length) {
                for (delta in -maxDistance..maxDistance) {
                    val len = queryCompact.length + delta
                    if (len in 2 until word.length) {
                        evaluateCandidate(word.substring(0, len), bonus = wordBonus - 6)
                    }
                }
            }
        }

        if (bestDist > maxDistance) return 0
        val distBase = if (bestDist == 1) 420 else TIER_FUZZY_TYPO
        return distBase + bestBonus
    }

    /**
     * Optimal String Alignment / restricted Damerau-Levenshtein distance with early cutoff.
     * Covers insertion, deletion, substitution, and adjacent transposition.
     */
    fun damerauLevenshtein(a: String, b: String, maxDistance: Int): Int {
        val lenA = a.length
        val lenB = b.length
        if (abs(lenA - lenB) > maxDistance) return maxDistance + 1
        if (lenA == 0) return lenB
        if (lenB == 0) return lenA

        var prevPrev = IntArray(lenB + 1)
        var prev = IntArray(lenB + 1) { it }
        var curr = IntArray(lenB + 1)

        for (i in 1..lenA) {
            curr[0] = i
            var rowMin = curr[0]
            val ca = a[i - 1]
            for (j in 1..lenB) {
                val cb = b[j - 1]
                val cost = if (ca == cb) 0 else 1
                var value = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                    value = min(value, prevPrev[j - 2] + cost)
                }
                curr[j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[lenB]
    }

    private fun scoreSubsequence(target: String, words: List<String>, queryCompact: String): Int {
        if (queryCompact.length < 2) return 0
        val compact = target.filter { !it.isWhitespace() }
        if (queryCompact.length > compact.length) return 0

        var qi = 0
        var firstIdx = -1
        var lastIdx = -1
        var consecutiveHits = 0
        var prevMatchIdx = -2

        for (ti in compact.indices) {
            if (compact[ti] == queryCompact[qi]) {
                if (firstIdx == -1) firstIdx = ti
                lastIdx = ti
                if (ti == prevMatchIdx + 1) consecutiveHits++
                prevMatchIdx = ti
                qi++
                if (qi == queryCompact.length) break
            }
        }
        if (qi < queryCompact.length) return 0

        val span = (lastIdx - firstIdx + 1).coerceAtLeast(1)
        val density = queryCompact.length.toFloat() / span.toFloat()
        // Reject overly sparse matches on very long labels unless short query
        if (density < 0.35f && queryCompact.length >= 4) return 0

        var bonus = (consecutiveHits * 10).coerceAtMost(36)
        if (firstIdx == 0) bonus += 18
        if (words.isNotEmpty() && words[0].startsWith(queryCompact[0])) bonus += 8
        bonus += (density * 18f).toInt().coerceIn(0, 18)

        return (TIER_SUBSEQUENCE + bonus).coerceAtMost(TIER_FUZZY_TYPO - 1)
    }

    private fun computeUsageBoost(stat: AppLaunchStat?, nowMs: Long): Double {
        if (stat == null || stat.count <= 0) return 0.0
        val ageHours = ((nowMs - stat.lastLaunchedAtMs).coerceAtLeast(0L)) / 3_600_000.0
        val recencyScore = 100.0 / (1.0 + ageHours / 24.0)
        return stat.count.coerceAtMost(200) * 2.0 + recencyScore
    }

    private fun normalizeQuery(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")

    /**
     * Splits labels on whitespace/punctuation AND camelCase transitions so "YT Music",
     * "Play Store", "TMoble", and "WhatsApp" all produce clean word tokens.
     */
    internal fun splitWords(raw: String): List<String> {
        val result = ArrayList<String>(4)
        val buf = StringBuilder()
        for (i in raw.indices) {
            val c = raw[i]
            if (!c.isLetterOrDigit()) {
                if (buf.isNotEmpty()) {
                    result.add(buf.toString().lowercase(Locale.ROOT))
                    buf.setLength(0)
                }
                continue
            }
            val prev = if (i > 0) raw[i - 1] else '\u0000'
            val next = if (i + 1 < raw.length) raw[i + 1] else '\u0000'
            val isCamelBoundary = buf.isNotEmpty() && c.isUpperCase() && (
                prev.isLowerCase() ||
                    (prev.isUpperCase() && next.isLowerCase())
                )
            if (isCamelBoundary) {
                result.add(buf.toString().lowercase(Locale.ROOT))
                buf.setLength(0)
            }
            buf.append(c)
        }
        if (buf.isNotEmpty()) {
            result.add(buf.toString().lowercase(Locale.ROOT))
        }
        return result
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}

@Immutable
data class DrawerShortcutResult(
    val packageName: String,
    val shortcutId: String,
    val label: String,
    val parentAppLabel: String,
    val userHandle: UserHandle,
    val icon: ImageBitmap?,
    val score: Int
)

/**
 * Thread-safe cached index of dynamic/manifest/pinned app shortcuts queried via [LauncherApps].
 * Gracefully returns empty results whenever this app is not the active default home launcher.
 */
class ShortcutSearchCache(context: Context) {
    private val appContext = context.applicationContext
    private val launcherApps =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val userManager =
        appContext.getSystemService(Context.USER_SERVICE) as? UserManager

    private data class CachedShortcut(
        val packageName: String,
        val shortcutId: String,
        val label: String,
        val userHandle: UserHandle,
        val info: ShortcutInfo,
        val cacheKey: String
    )

    @Volatile
    private var cachedShortcuts: List<CachedShortcut> = emptyList()

    @Volatile
    private var lastRefreshMs: Long = 0L

    private val iconCache = LruCache<String, ImageBitmap>(48)

    suspend fun refreshIfStale(force: Boolean = false) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && cachedShortcuts.isNotEmpty() && (now - lastRefreshMs) < CACHE_TTL_MS) {
            return@withContext
        }
        val la = launcherApps ?: return@withContext
        val hasPerm = runCatching { la.hasShortcutHostPermission() }.getOrDefault(false)
        if (!hasPerm) {
            cachedShortcuts = emptyList()
            lastRefreshMs = now
            return@withContext
        }

        val currentUser = Process.myUserHandle()
        val profiles = runCatching { userManager?.userProfiles }.getOrNull().orEmpty()
            .ifEmpty { listOf(currentUser) }

        val collected = ArrayList<CachedShortcut>(64)
        for (profile in profiles) {
            val query = LauncherApps.ShortcutQuery().apply {
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            val list = try {
                la.getShortcuts(query, profile).orEmpty()
            } catch (_: SecurityException) {
                emptyList()
            } catch (_: IllegalStateException) {
                emptyList()
            } catch (_: Throwable) {
                emptyList()
            }

            for (info in list) {
                val label = (info.shortLabel ?: info.longLabel)?.toString()?.trim().orEmpty()
                if (label.isEmpty() || !info.isEnabled) continue
                val key = "${profile.hashCode()}/${info.`package`}/${info.id}"
                collected.add(
                    CachedShortcut(
                        packageName = info.`package`,
                        shortcutId = info.id,
                        label = label,
                        userHandle = profile,
                        info = info,
                        cacheKey = key
                    )
                )
            }
        }
        cachedShortcuts = collected
        lastRefreshMs = now
    }

    suspend fun searchShortcuts(
        rawQuery: String,
        allApps: List<AppInfo>,
        maxResults: Int = 3
    ): List<DrawerShortcutResult> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.length < 2) return@withContext emptyList()
        if (cachedShortcuts.isEmpty()) {
            refreshIfStale(force = false)
        }
        val snapshot = cachedShortcuts
        if (snapshot.isEmpty()) return@withContext emptyList()

        val labelByPkg = HashMap<String, String>(allApps.size)
        for (app in allApps) {
            if (!labelByPkg.containsKey(app.packageName)) {
                labelByPkg[app.packageName] = app.label
            }
        }

        val scored = ArrayList<Pair<CachedShortcut, Int>>()
        val seenKeys = HashSet<String>()
        for (entry in snapshot) {
            val dedupeKey = "${entry.packageName}::${entry.label.lowercase(Locale.ROOT)}"
            if (dedupeKey in seenKeys) continue
            val directScore = DrawerSearchEngine.scoreText(entry.label, query)
            if (directScore >= DrawerSearchEngine.TIER_FUZZY_TYPO) {
                seenKeys.add(dedupeKey)
                scored.add(entry to directScore)
            } else {
                // Weak fallback if query also hits parent app + shortcut prefix
                val parent = labelByPkg[entry.packageName].orEmpty()
                if (parent.isNotEmpty()) {
                    val combinedScore = DrawerSearchEngine.scoreText("$parent ${entry.label}", query)
                    if (combinedScore >= DrawerSearchEngine.TIER_SUBSTRING) {
                        seenKeys.add(dedupeKey)
                        scored.add(entry to (combinedScore - 80).coerceAtLeast(1))
                    }
                }
            }
        }

        scored.sortWith { a, b ->
            val cmp = b.second.compareTo(a.second)
            if (cmp != 0) cmp else a.first.label.lowercase(Locale.ROOT)
                .compareTo(b.first.label.lowercase(Locale.ROOT))
        }

        val top = scored.take(maxResults)
        val densityDpi = appContext.resources.displayMetrics.densityDpi
        top.map { (entry, score) ->
            val icon = iconCache.get(entry.cacheKey) ?: runCatching {
                launcherApps?.getShortcutIconDrawable(entry.info, densityDpi)
                    ?.toBitmap(width = 96, height = 96)
                    ?.asImageBitmap()
            }.getOrNull()?.also { bmp ->
                iconCache.put(entry.cacheKey, bmp)
            }
            DrawerShortcutResult(
                packageName = entry.packageName,
                shortcutId = entry.shortcutId,
                label = entry.label,
                parentAppLabel = labelByPkg[entry.packageName] ?: entry.packageName,
                userHandle = entry.userHandle,
                icon = icon,
                score = score
            )
        }
    }

    fun launchShortcut(
        context: Context,
        shortcut: DrawerShortcutResult,
        sourceBounds: Rect? = null,
        anchorView: View? = null
    ): Boolean {
        val la = launcherApps ?: return false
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
            la.startShortcut(
                shortcut.packageName,
                shortcut.shortcutId,
                sourceBounds,
                options,
                shortcut.userHandle
            )
            true
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to open shortcut", Toast.LENGTH_SHORT).show()
            false
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 3 * 60_000L
    }
}
