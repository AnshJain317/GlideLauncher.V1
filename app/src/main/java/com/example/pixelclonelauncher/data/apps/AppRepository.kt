package com.example.pixelclonelauncher.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.Collator
import kotlin.time.Duration.Companion.milliseconds

/**
 * Loads launchable apps via [LauncherApps] strictly off the main thread, maintains an in-memory
 * [AppIconCache], and reacts to both package broadcasts and [LauncherApps.Callback] events.
 */
class AppRepository(
    context: Context,
    val iconCache: AppIconCache,
    private val externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ownsScope: Boolean = true
) {
    private val appContext = context.applicationContext
    private val launcherApps =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager =
        appContext.getSystemService(Context.USER_SERVICE) as UserManager
    private val packageManager = appContext.packageManager

    val appLauncher = AppLauncher(appContext, launcherApps)

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    @Volatile
    private var activityInfoMap: Map<String, LauncherActivityInfo> = emptyMap()

    private val callbackThread = HandlerThread("LauncherAppsCallbackThread").apply { start() }
    private val callbackHandler = Handler(callbackThread.looper)

    @Volatile
    private var reloadJob: Job? = null

    private val packageReceiver = PackageChangeReceiver { packageName, _ ->
        handlePackageChange(packageName)
    }

    private val launcherAppsCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            handlePackageChange(packageName)
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) {
            handlePackageChange(packageName)
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            handlePackageChange(packageName)
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            packageNames.forEach { iconCache.evictPackage(it) }
            scheduleReload()
        }

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            packageNames.forEach { iconCache.evictPackage(it) }
            scheduleReload()
        }
    }

    init {
        ContextCompat.registerReceiver(
            appContext,
            packageReceiver,
            PackageChangeReceiver.createIntentFilter(),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        launcherApps.registerCallback(launcherAppsCallback, callbackHandler)
        scheduleReload(immediate = true)
    }

    private fun handlePackageChange(packageName: String?) {
        if (!packageName.isNullOrBlank()) {
            iconCache.evictPackage(packageName)
            com.example.pixelclonelauncher.ui.theme.ThemedIconRenderer.evictPackage(packageName)
        }
        scheduleReload()
    }

    fun scheduleReload(immediate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = externalScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(RELOAD_DEBOUNCE_MS.milliseconds)
            }
            loadAllAppsInternal()
        }
    }

    /** Fast non-blocking memory cache lookup. */
    fun getCachedIcon(app: AppInfo): AppIconSet? = iconCache.getCached(app.componentKey)

    /**
     * Returns the raw unbadged icon drawable for themed monochrome icon rendering.
     * Prefers an unwrapped [AdaptiveIconDrawable] that exposes a native API 33+ `monochrome`
     * layer (checking `LauncherActivityInfo.getIcon`, `PackageManager.getActivityIcon`, and
     * `PackageManager.getApplicationIcon` and recursively unwrapping wrappers).
     */
    fun getRawIconDrawable(app: AppInfo): Drawable? {
        val densityDpi = appContext.resources.displayMetrics.densityDpi
        val info = activityInfoMap[app.componentKey]
        val fromLauncherInfo = info?.let { runCatching { it.getIcon(densityDpi) }.getOrNull() }
        val unwrappedFromLauncher = findBestAdaptiveDrawable(fromLauncherInfo)
        if (unwrappedFromLauncher != null && hasNativeMonochrome(unwrappedFromLauncher)) {
            return unwrappedFromLauncher
        }

        val fromActivityPm = runCatching {
            packageManager.getActivityIcon(app.componentName)
        }.getOrNull()
        val unwrappedFromActivity = findBestAdaptiveDrawable(fromActivityPm)
        if (unwrappedFromActivity != null && hasNativeMonochrome(unwrappedFromActivity)) {
            return unwrappedFromActivity
        }

        val fromAppPm = runCatching {
            packageManager.getApplicationIcon(app.packageName)
        }.getOrNull()
        val unwrappedFromApp = findBestAdaptiveDrawable(fromAppPm)
        if (unwrappedFromApp != null && hasNativeMonochrome(unwrappedFromApp)) {
            return unwrappedFromApp
        }

        return unwrappedFromLauncher
            ?: unwrappedFromActivity
            ?: unwrappedFromApp
            ?: fromLauncherInfo
            ?: fromActivityPm
            ?: fromAppPm
    }

    private fun hasNativeMonochrome(drawable: AdaptiveIconDrawable): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawable.monochrome != null

    private fun findBestAdaptiveDrawable(drawable: Drawable?, depth: Int = 0): AdaptiveIconDrawable? {
        if (drawable == null || depth > 5) return null
        if (drawable is AdaptiveIconDrawable) return drawable
        if (drawable is InsetDrawable) {
            return findBestAdaptiveDrawable(drawable.drawable, depth + 1)
        }
        if (drawable is DrawableWrapper) {
            return findBestAdaptiveDrawable(drawable.drawable, depth + 1)
        }
        if (drawable is LayerDrawable) {
            var fallback: AdaptiveIconDrawable? = null
            for (i in 0 until drawable.numberOfLayers) {
                val found = findBestAdaptiveDrawable(drawable.getDrawable(i), depth + 1)
                if (found != null) {
                    if (hasNativeMonochrome(found)) return found
                    if (fallback == null) fallback = found
                }
            }
            return fallback
        }
        return null
    }

    /** Loads an app icon off the main thread and stores it in [iconCache]. */
    suspend fun loadIcon(app: AppInfo): AppIconSet? {
        iconCache.getCached(app.componentKey)?.let { return it }
        val activityInfo = activityInfoMap[app.componentKey] ?: return null
        return iconCache.getOrLoad(activityInfo, app.componentKey, externalScope)
    }

    /** Pre-warms icon cache for a small set of immediately visible apps (dock, suggested row). */
    fun prewarmIcons(appsToWarm: List<AppInfo>) {
        if (appsToWarm.isEmpty()) return
        externalScope.launch(Dispatchers.IO) {
            appsToWarm.forEach { app ->
                if (iconCache.getCached(app.componentKey) == null) {
                    val info = activityInfoMap[app.componentKey]
                    if (info != null) {
                        iconCache.loadOffMain(info, app.componentKey)
                    }
                }
            }
        }
    }

    /**
     * Resolves up to [count] default apps for the pinned bottom dock using standard Android
     * intent categories (Phone, Messages, Browser, Camera, Gallery/Photos), without OEM hardcoding.
     */
    fun resolveDefaultDockApps(allApps: List<AppInfo>, count: Int = DEFAULT_DOCK_SIZE): List<AppInfo> {
        if (allApps.isEmpty()) return emptyList()

        val candidateIntents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MARKET)
        )

        val selected = LinkedHashMap<String, AppInfo>()
        for (intent in candidateIntents) {
            if (selected.size >= count) break
            val resolvedPkg = resolveDefaultPackage(intent)
            if (resolvedPkg != null) {
                val match = allApps.firstOrNull {
                    it.packageName == resolvedPkg && !it.isWorkProfile && it.componentKey !in selected
                }
                if (match != null) {
                    selected[match.componentKey] = match
                }
            }
        }

        // Fill any remaining dock slots from installed apps matching common generic categories.
        if (selected.size < count) {
            val fallbackKeywords = listOf("phone", "message", "chrome", "browser", "camera", "photo", "clock", "settings")
            for (keyword in fallbackKeywords) {
                if (selected.size >= count) break
                val match = allApps.firstOrNull {
                    it.componentKey !in selected &&
                        !it.isWorkProfile &&
                        it.label.contains(keyword, ignoreCase = true)
                }
                if (match != null) {
                    selected[match.componentKey] = match
                }
            }
        }

        if (selected.size < count) {
            for (app in allApps) {
                if (selected.size >= count) break
                if (app.componentKey !in selected) {
                    selected[app.componentKey] = app
                }
            }
        }

        return selected.values.toList()
    }

    private fun resolveDefaultPackage(intent: Intent): String? {
        return try {
            val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            val pkg = resolveInfo?.activityInfo?.packageName
            if (pkg == null || pkg == "android" || pkg == appContext.packageName) null else pkg
        } catch (_: Throwable) {
            null
        }
    }

    private fun loadAllAppsInternal() {
        val currentUser = Process.myUserHandle()
        val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(currentUser))
        val newActivityMap = HashMap<String, LauncherActivityInfo>()
        val loaded = mutableListOf<AppInfo>()

        for (profile in profiles) {
            val activityList = runCatching {
                launcherApps.getActivityList(null, profile)
            }.getOrDefault(emptyList())

            val isWork = profile != currentUser
            for (info in activityList) {
                val component = info.componentName
                val packageName = component.packageName
                if (packageName == appContext.packageName) continue

                val key = AppInfo.buildComponentKey(profile, packageName, component.className)
                newActivityMap[key] = info

                val label = info.label?.toString()?.trim().orEmpty().ifEmpty { packageName }
                val isSystemApp = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                loaded.add(
                    AppInfo(
                        label = label,
                        packageName = packageName,
                        activityName = component.className,
                        userHandle = profile,
                        isWorkProfile = isWork,
                        isSystemApp = isSystemApp,
                        componentKey = key
                    )
                )
            }
        }

        val collator = Collator.getInstance().apply {
            strength = Collator.SECONDARY
        }
        val sorted = loaded.sortedWith { a, b ->
            val sectionA = a.sectionLetter
            val sectionB = b.sectionLetter
            when {
                sectionA == "#" && sectionB != "#" -> 1
                sectionA != "#" && sectionB == "#" -> -1
                else -> {
                    val labelCmp = collator.compare(a.label, b.label)
                    if (labelCmp != 0) labelCmp else a.packageName.compareTo(b.packageName)
                }
            }
        }

        activityInfoMap = newActivityMap
        _apps.value = sorted
        _isLoading.value = false
    }

    fun release() {
        reloadJob?.cancel()
        runCatching { appContext.unregisterReceiver(packageReceiver) }
        runCatching { launcherApps.unregisterCallback(launcherAppsCallback) }
        callbackThread.quitSafely()
        if (ownsScope) {
            externalScope.cancel()
        }
    }

    companion object {
        const val DEFAULT_DOCK_SIZE = 5
        private const val RELOAD_DEBOUNCE_MS = 150L
    }
}
