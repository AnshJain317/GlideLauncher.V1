package com.example.pixelclonelauncher.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.glance.LauncherNotificationListenerService
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle
import com.example.pixelclonelauncher.ui.theme.LocalThemedIconConfig
import com.example.pixelclonelauncher.ui.theme.rememberThemedIcon
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.CustomFontEntry
import com.example.pixelclonelauncher.data.local.DoubleTapGesture
import com.example.pixelclonelauncher.data.local.DrawerFolder
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut
import com.example.pixelclonelauncher.data.local.SwipeDownGesture
import com.example.pixelclonelauncher.util.DisplayRefreshProfile
import com.example.pixelclonelauncher.util.ScreenOffMethod
import com.example.pixelclonelauncher.util.VisualEffectsMode
import kotlin.math.roundToInt

/**
 * Searchable Lawnchair-style Material 3 Expressive Settings Hub.
 * Includes direct 0%–100% opacity controls, Blur Intensity (0–150 px), Live Glass Preview,
 * optional Dock background controls, At a Glance Engine, Search Providers & Home Gestures.
 */
@Composable
    fun SettingsScreen(
        settings: LauncherSettings,
        isSystemBlurSupported: Boolean,
        initialCategory: SettingsCategory? = null,
        onBack: () -> Unit,
        onSetEnableBlur: (Boolean) -> Unit,
        onSetDrawerBlurRadiusPx: (Int) -> Unit,
        onSetDrawerOpacity: (Float) -> Unit,
        onSetShowDrawerSearchBar: (Boolean) -> Unit,
        onSetAutoOpenKeyboardInDrawer: (Boolean) -> Unit = {},
        onSetShowSuggestedApps: (Boolean) -> Unit,
        onSetDrawerGridColumns: (Int) -> Unit,
        onSetShowDrawerSectionHeaders: (Boolean) -> Unit = {},
        onSetHideDrawerLabels: (Boolean) -> Unit,
        onSetHiddenAppComponentKeys: (Set<String>) -> Unit = {},
        onSetShowHiddenAppsInSearch: (Boolean) -> Unit = {},
        onSaveDrawerFolder: (DrawerFolder) -> Unit = {},
        onDeleteDrawerFolder: (String) -> Unit = {},
        onSetSearchContactsInDrawer: (Boolean) -> Unit = {},
        onSetStayInDrawerAfterAppLaunch: (Boolean) -> Unit = {},
        onSetLauncherFont: (String) -> Unit = {},
        onImportCustomFont: (Uri, (Result<CustomFontEntry>) -> Unit) -> Unit = { _, _ -> },
        onDeleteCustomFont: (CustomFontEntry) -> Unit = {},
        onSetAnimationSpeed: (AnimationSpeed) -> Unit = {},
        onSetVisualEffectsMode: (VisualEffectsMode) -> Unit = {},
        displayRefreshProfile: DisplayRefreshProfile = DisplayRefreshProfile(),
        performanceTierLabel: String = "Auto",
        onSetScreenOffMethod: (ScreenOffMethod) -> Unit = {},
        onSetShowDock: (Boolean) -> Unit,
        onSetDockIconCount: (Int) -> Unit,
        onSetShowDockBackground: (Boolean) -> Unit,
        onSetDockBackgroundOpacity: (Float) -> Unit,
        onSetSearchPillShortcut: (SearchPillShortcut) -> Unit,
        onSetSearchBarProvider: (SearchBarProvider) -> Unit,
        onSetSwipeableDockPagesEnabled: (Boolean) -> Unit = {},
        onSetDockPageCount: (Int) -> Unit = {},
        onSetNotificationBadgeStyle: (NotificationBadgeStyle) -> Unit = {},
        onSetShowBadgesInAppDrawer: (Boolean) -> Unit = {},
        onSetShowNotificationPreviewInPopup: (Boolean) -> Unit = {},
        onSetThemedIconsEnabled: (Boolean) -> Unit = {},
        onSetThemedIconsInAppDrawer: (Boolean) -> Unit = {},
        onSetThemedIconFallbackEnabled: (Boolean) -> Unit = {},
        previewApps: List<AppInfo> = emptyList(),
        allApps: List<AppInfo> = emptyList(),
        getCachedIcon: (AppInfo) -> AppIconSet? = { null },
        loadIcon: suspend (AppInfo) -> AppIconSet? = { null },
        onSetSwipeDownGesture: (SwipeDownGesture) -> Unit,
        onSetDoubleTapGesture: (DoubleTapGesture) -> Unit,
        onSetShowAtAGlance: (Boolean) -> Unit,
        onSetHideHomeLabels: (Boolean) -> Unit,
        onSetHomeGridColumns: (Int) -> Unit,
        onSetIconSizeScale: (Float) -> Unit,
        onSetLabelFontScale: (Float) -> Unit,
        onSetLockDesktopLayout: (Boolean) -> Unit,
        onSetFolderShape: (String) -> Unit,
        onSetFolderInnerGrid: (String) -> Unit,
        onSetFolderBlurEnabled: (Boolean) -> Unit,
        onSetWidgetCornerRadiusDp: (Int) -> Unit = {},
        onSetWidgetPaddingDp: (Int) -> Unit = {},
        onOpenWidgetPicker: () -> Unit = {},
        onSetHapticFeedbackEnabled: (Boolean) -> Unit,
        onSetStatusBarIconTint: (String) -> Unit,
        glanceActions: AtAGlanceSettingsActions,
        backupActions: BackupRestoreActions = BackupRestoreActions(),
        isDefaultHome: Boolean = false,
        onDefaultHomeClick: () -> Unit = {},
        modifier: Modifier = Modifier
    ) {
    var selectedCategory by remember(initialCategory) { mutableStateOf<SettingsCategory?>(initialCategory) }
    var showMotionScreen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showShortcutDialog by remember { mutableStateOf(false) }
    var showSearchProviderDialog by remember { mutableStateOf(false) }
    var showSwipeDownDialog by remember { mutableStateOf(false) }
    var showDoubleTapDialog by remember { mutableStateOf(false) }
    var showFolderShapeDialog by remember { mutableStateOf(false) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var showDrawerFoldersDialog by remember { mutableStateOf(false) }
    var showFontPickerDialog by remember { mutableStateOf(false) }

    val bottomInsetDp = with(LocalDensity.current) {
        WindowInsets.navigationBars.union(WindowInsets.ime).getBottom(this).toDp()
    }

    val handleBack: () -> Unit = {
        when {
            showMotionScreen -> showMotionScreen = false
            selectedCategory != null -> selectedCategory = null
            searchQuery.isNotEmpty() -> searchQuery = ""
            else -> onBack()
        }
    }

    BackHandler(enabled = true, onBack = handleBack)

    val context = LocalContext.current
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSetSearchContactsInDrawer(true)
        }
    }
    val handleToggleSearchContacts: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            onSetSearchContactsInDrawer(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onSetSearchContactsInDrawer(true)
            } else {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    }

    val actions = remember(
        onSetEnableBlur,
        onSetDrawerBlurRadiusPx,
        onSetDrawerOpacity,
        onSetShowDrawerSearchBar,
        onSetAutoOpenKeyboardInDrawer,
        onSetShowSuggestedApps,
        onSetDrawerGridColumns,
        onSetShowDrawerSectionHeaders,
        onSetHideDrawerLabels,
        onSetShowHiddenAppsInSearch,
        onSetSearchContactsInDrawer,
        onSetStayInDrawerAfterAppLaunch,
        onSetShowDock,
        onSetDockIconCount,
        onSetShowDockBackground,
        onSetDockBackgroundOpacity,
        onSetSwipeableDockPagesEnabled,
        onSetDockPageCount,
        onSetNotificationBadgeStyle,
        onSetShowBadgesInAppDrawer,
        onSetShowNotificationPreviewInPopup,
        onSetThemedIconsEnabled,
        onSetThemedIconsInAppDrawer,
        onSetThemedIconFallbackEnabled,
        onSetShowAtAGlance,
        onSetHideHomeLabels,
        onSetHomeGridColumns,
        onSetIconSizeScale,
        onSetLabelFontScale,
        onSetLockDesktopLayout,
        onSetFolderShape,
        onSetFolderInnerGrid,
        onSetFolderBlurEnabled,
        onSetWidgetCornerRadiusDp,
        onSetWidgetPaddingDp,
        onOpenWidgetPicker,
        onSetHapticFeedbackEnabled,
        onSetStatusBarIconTint,
        isDefaultHome,
        onDefaultHomeClick
    ) {
        SettingsActions(
            onSetEnableBlur = onSetEnableBlur,
            onSetDrawerBlurRadiusPx = onSetDrawerBlurRadiusPx,
            onSetDrawerOpacity = onSetDrawerOpacity,
            onSetShowDrawerSearchBar = onSetShowDrawerSearchBar,
            onSetAutoOpenKeyboardInDrawer = onSetAutoOpenKeyboardInDrawer,
            onSetShowSuggestedApps = onSetShowSuggestedApps,
            onSetDrawerGridColumns = onSetDrawerGridColumns,
            onSetShowDrawerSectionHeaders = onSetShowDrawerSectionHeaders,
            onSetHideDrawerLabels = onSetHideDrawerLabels,
            onSetShowHiddenAppsInSearch = onSetShowHiddenAppsInSearch,
            onOpenHiddenAppsManager = { showHiddenAppsDialog = true },
            onOpenDrawerFoldersManager = { showDrawerFoldersDialog = true },
            onSetSearchContactsInDrawer = handleToggleSearchContacts,
            onSetStayInDrawerAfterAppLaunch = onSetStayInDrawerAfterAppLaunch,
            onOpenFontPicker = { showFontPickerDialog = true },
            onOpenAnimationSpeedPicker = { showMotionScreen = true },
            onSetShowDock = onSetShowDock,
            onSetDockIconCount = onSetDockIconCount,
            onSetShowDockBackground = onSetShowDockBackground,
            onSetDockBackgroundOpacity = onSetDockBackgroundOpacity,
            onSetSwipeableDockPagesEnabled = onSetSwipeableDockPagesEnabled,
            onSetDockPageCount = onSetDockPageCount,
            onSetNotificationBadgeStyle = onSetNotificationBadgeStyle,
            onSetShowBadgesInAppDrawer = onSetShowBadgesInAppDrawer,
            onSetShowNotificationPreviewInPopup = onSetShowNotificationPreviewInPopup,
            onSetThemedIconsEnabled = onSetThemedIconsEnabled,
            onSetThemedIconsInAppDrawer = onSetThemedIconsInAppDrawer,
            onSetThemedIconFallbackEnabled = onSetThemedIconFallbackEnabled,
            onOpenShortcutPicker = { showShortcutDialog = true },
            onOpenSearchProviderPicker = { showSearchProviderDialog = true },
            onOpenSwipeDownPicker = { showSwipeDownDialog = true },
            onOpenDoubleTapPicker = { showDoubleTapDialog = true },
            onOpenFolderShapePicker = { showFolderShapeDialog = true },
            onOpenAtAGlanceCategory = { selectedCategory = SettingsCategory.AT_A_GLANCE },
            onOpenBackupRestoreCategory = { selectedCategory = SettingsCategory.BACKUP_RESTORE },
            onOpenWidgetPicker = onOpenWidgetPicker,
            onSetShowAtAGlance = onSetShowAtAGlance,
            onSetHideHomeLabels = onSetHideHomeLabels,
            onSetHomeGridColumns = onSetHomeGridColumns,
            onSetIconSizeScale = onSetIconSizeScale,
            onSetLabelFontScale = onSetLabelFontScale,
            onSetLockDesktopLayout = onSetLockDesktopLayout,
            onSetFolderShape = onSetFolderShape,
            onSetFolderInnerGrid = onSetFolderInnerGrid,
            onSetFolderBlurEnabled = onSetFolderBlurEnabled,
            onSetWidgetCornerRadiusDp = onSetWidgetCornerRadiusDp,
            onSetWidgetPaddingDp = onSetWidgetPaddingDp,
            onSetHapticFeedbackEnabled = onSetHapticFeedbackEnabled,
            onSetStatusBarIconTint = onSetStatusBarIconTint,
            isDefaultHome = isDefaultHome,
            onDefaultHomeClick = onDefaultHomeClick
        )
    }

    val backupState = rememberBackupRestoreUiState()

    val allSearchEntries = remember { buildSearchEntries() }
    val matchingEntries = remember(searchQuery, allSearchEntries) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            emptyList()
        } else {
            allSearchEntries.filter { entry ->
                entry.title.lowercase().contains(q) ||
                    entry.subtitle.lowercase().contains(q) ||
                    entry.category.title.lowercase().contains(q) ||
                    entry.keywords.contains(q)
            }
        }
    }

    BackupRestoreHost(
        actions = backupActions,
        state = backupState
    ) { onRequestExport, onRequestImport ->
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = handleBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.settings_back_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = when {
                        showMotionScreen -> "Animation speed"
                        selectedCategory != null -> selectedCategory!!.title
                        else -> stringResource(R.string.settings_title)
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (selectedCategory == null && !showMotionScreen) {
                SettingsSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onClearClick = { searchQuery = "" },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            val navState = if (showMotionScreen) "MOTION" else selectedCategory?.name
            AnimatedContent(
                targetState = navState,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(tween(220)) { it / 5 } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(180)) { -it / 6 } + fadeOut(tween(120)))
                    } else {
                        (slideInHorizontally(tween(220)) { -it / 6 } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(180)) { it / 5 } + fadeOut(tween(120)))
                    }
                },
                label = "settingsCategoryTransition",
                modifier = Modifier
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.background)
            ) { stateKey ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    if (stateKey == "MOTION") {
                        AnimationSpeedSettingsSubScreen(
                            selectedSpeed = settings.animationSpeed,
                            onSelectSpeed = onSetAnimationSpeed,
                            selectedVisualEffects = settings.visualEffectsMode,
                            onSelectVisualEffects = onSetVisualEffectsMode,
                            displayRefreshProfile = displayRefreshProfile,
                            performanceTierLabel = performanceTierLabel
                        )
                    } else if (stateKey == null) {
                        if (searchQuery.isNotBlank()) {
                            SettingsSearchResults(
                                query = searchQuery,
                                entries = matchingEntries,
                                settings = settings,
                                isSystemBlurSupported = isSystemBlurSupported,
                                actions = actions,
                                bottomPadding = bottomInsetDp
                            )
                        } else {
                            SettingsHubList(
                                onCategoryClick = { selectedCategory = it },
                                bottomPadding = bottomInsetDp
                            )
                        }
                    } else {
                        val category = SettingsCategory.valueOf(stateKey)
                        SettingsCategoryDetail(
                            category = category,
                            settings = settings,
                            isSystemBlurSupported = isSystemBlurSupported,
                            actions = actions,
                            glanceActions = glanceActions,
                            backupState = backupState,
                            onRequestExportBackup = onRequestExport,
                            onRequestImportBackup = onRequestImport,
                            previewApps = previewApps,
                            getCachedIcon = getCachedIcon,
                            loadIcon = loadIcon,
                            onSetScreenOffMethod = onSetScreenOffMethod,
                            bottomPadding = bottomInsetDp
                        )
                    }
                }
            }
        }
    }
    }

    if (showShortcutDialog) {
        SearchPillShortcutDialog(
            selected = settings.searchPillShortcut,
            onSelect = onSetSearchPillShortcut,
            onDismiss = { showShortcutDialog = false }
        )
    }

    if (showSearchProviderDialog) {
        SearchBarProviderDialog(
            selected = settings.searchBarProvider,
            onSelect = onSetSearchBarProvider,
            onDismiss = { showSearchProviderDialog = false }
        )
    }

    if (showSwipeDownDialog) {
        SwipeDownGestureDialog(
            selected = settings.swipeDownGesture,
            onSelect = onSetSwipeDownGesture,
            onDismiss = { showSwipeDownDialog = false }
        )
    }

    if (showDoubleTapDialog) {
        DoubleTapGestureDialog(
            selected = settings.doubleTapGesture,
            onSelect = onSetDoubleTapGesture,
            onDismiss = { showDoubleTapDialog = false }
        )
    }

    if (showFolderShapeDialog) {
        FolderShapeDialog(
            selectedShape = settings.folderShape,
            onSelectShape = onSetFolderShape,
            onDismiss = { showFolderShapeDialog = false }
        )
    }

    if (showHiddenAppsDialog) {
        HiddenAppsDialog(
            allApps = allApps,
            initialHiddenKeys = settings.hiddenAppComponentKeys,
            getCachedIcon = getCachedIcon,
            loadIcon = loadIcon,
            onSave = onSetHiddenAppComponentKeys,
            onDismiss = { showHiddenAppsDialog = false }
        )
    }

    if (showDrawerFoldersDialog) {
        DrawerFoldersManagerDialog(
            folders = settings.drawerFolders,
            allApps = allApps,
            getCachedIcon = getCachedIcon,
            loadIcon = loadIcon,
            onSaveFolder = onSaveDrawerFolder,
            onDeleteFolder = onDeleteDrawerFolder,
            onDismiss = { showDrawerFoldersDialog = false }
        )
    }

    if (showFontPickerDialog) {
        FontPickerDialog(
            selectedFontKey = settings.launcherFont,
            customFonts = settings.customFonts,
            onSelectFont = onSetLauncherFont,
            onImportFontUri = { uri ->
                onImportCustomFont(uri) { result ->
                    result.onSuccess { entry ->
                        Toast.makeText(
                            context,
                            "Imported font \"${entry.displayName}\"",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Invalid or corrupted font file",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onDeleteCustomFont = onDeleteCustomFont,
            onDismiss = { showFontPickerDialog = false }
        )
    }
}

@Composable
private fun AnimationSpeedSettingsSubScreen(
    selectedSpeed: AnimationSpeed,
    onSelectSpeed: (AnimationSpeed) -> Unit,
    selectedVisualEffects: VisualEffectsMode,
    onSelectVisualEffects: (VisualEffectsMode) -> Unit,
    displayRefreshProfile: DisplayRefreshProfile,
    performanceTierLabel: String
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 6.dp,
            bottom = 16.dp
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        item(key = "motion_preview") {
            AnimationSpeedPreviewWireframe(
                selectedSpeed = selectedSpeed,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        item(key = "motion_refresh_status") {
            val statusText = when {
                selectedSpeed == AnimationSpeed.OFF ->
                    "Display detected: ${displayRefreshProfile.displayHzLabel} • Motion disabled"
                displayRefreshProfile.isPowerSaveMode ->
                    "Display detected: ${displayRefreshProfile.displayHzLabel} • Battery Saver active"
                else ->
                    "Display detected: ${displayRefreshProfile.displayHzLabel} • Adaptive motion active"
            }
            SettingsCardGroup(modifier = Modifier.padding(bottom = 4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        item(key = "motion_header") {
            SettingsSectionHeader("Motion Preset")
        }
        item(key = "motion_options") {
            SettingsCardGroup {
                AnimationSpeed.entries.forEachIndexed { index, option ->
                    if (index > 0) {
                        SettingRowDivider()
                    }
                    val isSelected = option == selectedSpeed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onSelectSpeed(option) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        RadioButton(
                            selected = isSelected,
                            onClick = null
                        )
                    }
                }
            }
        }
        item(key = "visual_effects_header") {
            SettingsSectionHeader("Visual Effects / Performance")
        }
        item(key = "visual_effects_options") {
            SettingsCardGroup {
                VisualEffectsMode.entries.forEachIndexed { index, mode ->
                    if (index > 0) {
                        SettingRowDivider()
                    }
                    val isSelected = mode == selectedVisualEffects
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onSelectVisualEffects(mode) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = mode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        RadioButton(
                            selected = isSelected,
                            onClick = null
                        )
                    }
                }
            }
        }
        item(key = "motion_info_footer") {
            FeatureInfoFooter(
                text = "Current profile: $performanceTierLabel. Hardware-accelerated spring physics adapt dynamically to 60Hz, 90Hz, and 120Hz+ displays. Lite mode replaces full-screen blur with a crisp single-pass scrim to keep scrolling silky smooth on mid-range GPUs."
            )
        }
    }
}

@Composable
private fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_search_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = onClearClick,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.clear_search_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsHubList(
    onCategoryClick: (SettingsCategory) -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        items(SettingsCategory.entries, key = { it.name }) { category ->
            SettingsCategoryCard(
                category = category,
                onClick = { onCategoryClick(category) }
            )
        }
    }
}

@Composable
private fun SettingsSearchResults(
    query: String,
    entries: List<SearchableSettingEntry>,
    settings: LauncherSettings,
    isSystemBlurSupported: Boolean,
    actions: SettingsActions,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    if (entries.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 48.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Text(
                text = stringResource(R.string.settings_no_results, query.trim()),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val grouped = entries.groupBy { it.category }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 6.dp,
            bottom = 16.dp
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        grouped.forEach { (category, groupEntries) ->
            item(key = "header_${category.name}") {
                SettingsSectionHeader(title = category.title)
            }
            item(key = "group_${category.name}") {
                SettingsCardGroup {
                    groupEntries.forEachIndexed { index, entry ->
                        if (index > 0) {
                            SettingRowDivider()
                        }
                        RenderSettingEntry(entry.id, settings, isSystemBlurSupported, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryDetail(
    category: SettingsCategory,
    settings: LauncherSettings,
    isSystemBlurSupported: Boolean,
    actions: SettingsActions,
    glanceActions: AtAGlanceSettingsActions,
    backupState: BackupRestoreUiState,
    onRequestExportBackup: () -> Unit,
    onRequestImportBackup: () -> Unit,
    previewApps: List<AppInfo>,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onSetScreenOffMethod: (ScreenOffMethod) -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current
    val hasNotificationAccess = remember(category, settings.notificationBadgeStyle) {
        LauncherNotificationListenerService.isNotificationAccessEnabled(context)
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = 16.dp
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        when (category) {
            SettingsCategory.GENERAL_THEMING -> {
                item(key = "general_font_preview") {
                    FontsAndGridPreviewWireframe(
                        fontKey = settings.launcherFont,
                        customFonts = settings.customFonts,
                        gridColumns = settings.homeGridColumns,
                        hideLabels = settings.hideHomeAppLabels,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                    )
                }
                item { SettingsSectionHeader("Default Launcher") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.DEFAULT_HOME_APP, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Appearance / Look & Feel") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.LAUNCHER_FONT, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.ANIMATION_SPEED, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Themed Icons") }
                item {
                    ThemedIconPreviewCard(
                        previewApps = previewApps,
                        themedEnabled = settings.themedIconsEnabled,
                        fallbackEnabled = settings.themedIconFallbackEnabled,
                        getCachedIcon = getCachedIcon,
                        loadIcon = loadIcon,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.THEMED_ICONS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.THEMED_ICONS_DRAWER, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.THEMED_ICONS_FALLBACK, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("System & Feedback") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.HAPTIC_FEEDBACK, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.STATUS_BAR_TINT, settings, isSystemBlurSupported, actions)
                    }
                }
                item(key = "general_info_footer") {
                    FeatureInfoFooter(
                        text = "Font and motion changes apply instantly across Home, At a Glance, App Drawer, and Settings without restarting the launcher. You can also import your own .ttf or .otf font files—they are stored locally inside the app."
                    )
                }
            }

            SettingsCategory.HOME_SCREEN -> {
                item(key = "home_grid_preview") {
                    FontsAndGridPreviewWireframe(
                        fontKey = settings.launcherFont,
                        customFonts = settings.customFonts,
                        gridColumns = settings.homeGridColumns,
                        hideLabels = settings.hideHomeAppLabels,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                    )
                }
                item { SettingsSectionHeader("Layout") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.HOME_GRID, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SHOW_AT_A_GLANCE, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.HIDE_HOME_LABELS, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Notification Dots") }
                item {
                    SettingsCardGroup {
                        if (!hasNotificationAccess) {
                            NotificationAccessPromptRow(
                                onOpenSettings = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                }
                            )
                            SettingRowDivider()
                        }
                        RenderSettingEntry(SettingId.NOTIFICATION_BADGE_STYLE, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SHOW_BADGES_IN_DRAWER, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SHOW_NOTIFICATION_PREVIEW, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Icons & Scaling") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.ICON_SIZE_SCALE, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.LABEL_FONT_SCALE, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Advanced") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.LOCK_DESKTOP, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("At a Glance") }
                item {
                    SettingsCardGroup {
                        SettingsChoiceRow(
                            title = "Configure At a Glance",
                            currentValue = "Weather, live orders, maps, calendar, alarms, hydration & demo mode",
                            onClick = actions.onOpenAtAGlanceCategory
                        )
                    }
                }
                item(key = "home_info_footer") {
                    FeatureInfoFooter(
                        text = "Changes to grid columns, font choice, icon scale, and label size update your Home screen immediately while preserving your placed folders and Dock items."
                    )
                }
            }

            SettingsCategory.AT_A_GLANCE -> {
                atAGlanceSettingsItems(
                    settings = settings,
                    actions = glanceActions
                )
            }

            SettingsCategory.DOCK -> {
                item { SettingsSectionHeader("Dock & Search Pill") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.SHOW_DOCK, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.DOCK_ICON_COUNT, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SWIPEABLE_DOCK_PAGES, settings, isSystemBlurSupported, actions)
                        if (settings.swipeableDockPagesEnabled) {
                            SettingRowDivider()
                            RenderSettingEntry(SettingId.DOCK_PAGE_COUNT, settings, isSystemBlurSupported, actions)
                        }
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SHOW_DOCK_BACKGROUND, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.DOCK_BACKGROUND_OPACITY, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SEARCH_BAR_PROVIDER, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SEARCH_PILL_SHORTCUT, settings, isSystemBlurSupported, actions)
                    }
                }
            }

            SettingsCategory.APP_DRAWER -> {
                item(key = "drawer_visual_preview") {
                    AppDrawerPreviewWireframe(
                        blurEnabled = settings.enableBackgroundBlur,
                        blurRadiusPx = settings.drawerBlurRadiusPx,
                        sheetOpacity = settings.drawerSheetOpacity,
                        stayInDrawer = settings.stayInDrawerAfterAppLaunch,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                    )
                }
                item { SettingsSectionHeader("Background & Glass") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.SHEET_OPACITY, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.ENABLE_BLUR, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.BLUR_INTENSITY, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Layout & Content") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.SHOW_DRAWER_SEARCH, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.AUTO_OPEN_KEYBOARD, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.STAY_IN_DRAWER_AFTER_LAUNCH, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SHOW_SUGGESTED_APPS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.DRAWER_COLUMNS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.DRAWER_SECTION_HEADERS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.HIDE_DRAWER_LABELS, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Organization & Search") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.DRAWER_FOLDERS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.HIDDEN_APPS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SHOW_HIDDEN_APPS_IN_SEARCH, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.SEARCH_CONTACTS_IN_DRAWER, settings, isSystemBlurSupported, actions)
                    }
                }
                item(key = "drawer_info_footer") {
                    FeatureInfoFooter(
                        text = "Frosted background blur uses Android's hardware compositor to soften your wallpaper cleanly behind the App Drawer. When Stay in App Drawer is on, closing a launched app brings you back to your search or list—pressing Home always returns to your Home screen."
                    )
                }
            }

            SettingsCategory.FOLDERS -> {
                item { SettingsSectionHeader("Folder Appearance") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.FOLDER_SHAPE, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.FOLDER_INNER_GRID, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.FOLDER_BLUR, settings, isSystemBlurSupported, actions)
                    }
                }
            }

            SettingsCategory.WIDGETS -> {
                item { SettingsSectionHeader("Widget Appearance") }
                item {
                    SettingsCardGroup {
                        RenderSettingEntry(SettingId.WIDGET_CORNER_RADIUS, settings, isSystemBlurSupported, actions)
                        SettingRowDivider()
                        RenderSettingEntry(SettingId.WIDGET_PADDING, settings, isSystemBlurSupported, actions)
                    }
                }
                item { SettingsSectionHeader("Add Widgets") }
                item {
                    SettingsCardGroup {
                        SettingsChoiceRow(
                            title = "Browse & add widgets",
                            currentValue = "Open searchable Android widget picker",
                            onClick = actions.onOpenWidgetPicker
                        )
                    }
                }
            }

            SettingsCategory.GESTURES -> {
                gesturesSettingsItems(
                    settings = settings,
                    onOpenSwipeDownPicker = actions.onOpenSwipeDownPicker,
                    onOpenDoubleTapPicker = actions.onOpenDoubleTapPicker,
                    onSetScreenOffMethod = onSetScreenOffMethod
                )
            }

            SettingsCategory.BACKUP_RESTORE -> {
                backupRestoreSettingsItems(
                    settings = settings,
                    state = backupState,
                    onRequestExport = onRequestExportBackup,
                    onRequestImport = onRequestImportBackup
                )
            }
        }
    }
}

@Composable
private fun SettingRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 20.dp)
    )
}

@Composable
private fun RenderSettingEntry(
    id: SettingId,
    settings: LauncherSettings,
    isSystemBlurSupported: Boolean,
    actions: SettingsActions
) {
    when (id) {
        SettingId.ENABLE_BLUR -> SettingsSwitchRow(
            title = "Enable Background Blur",
            subtitle = if (isSystemBlurSupported) {
                "Blur live wallpaper behind the frosted App Drawer"
            } else {
                "Device blur disabled; using translucent tint fallback"
            },
            checked = settings.enableBackgroundBlur,
            onCheckedChange = actions.onSetEnableBlur
        )

        SettingId.BLUR_INTENSITY -> SettingsSliderRow(
            title = "Blur Intensity",
            subtitle = "Cross-window wallpaper blur strength behind the drawer",
            value = settings.drawerBlurRadiusPx.toFloat(),
            valueRange = LauncherPreferencesDataStore.MIN_BLUR_RADIUS_PX.toFloat()..LauncherPreferencesDataStore.MAX_BLUR_RADIUS_PX.toFloat(),
            onValueChange = { actions.onSetDrawerBlurRadiusPx(it.roundToInt()) },
            enabled = settings.enableBackgroundBlur,
            valueLabel = "${settings.drawerBlurRadiusPx} px"
        )

        SettingId.SHEET_OPACITY -> SettingsSliderRow(
            title = "Background Opacity",
            subtitle = "Direct 0%–100% App Drawer tint (auto white labels below 35%)",
            value = settings.drawerSheetOpacity,
            valueRange = LauncherPreferencesDataStore.MIN_OPACITY..LauncherPreferencesDataStore.MAX_OPACITY,
            onValueChange = actions.onSetDrawerOpacity,
            onReset = { actions.onSetDrawerOpacity(LauncherPreferencesDataStore.DEFAULT_DRAWER_OPACITY) }
        )

        SettingId.SHOW_DRAWER_SEARCH -> SettingsSwitchRow(
            title = "Show search bar",
            subtitle = "Display the Pixel search pill at top of App Drawer",
            checked = settings.showDrawerSearchBar,
            onCheckedChange = actions.onSetShowDrawerSearchBar
        )

        SettingId.AUTO_OPEN_KEYBOARD -> SettingsSwitchRow(
            title = "Auto-open keyboard",
            subtitle = "Focus search bar & show keyboard once drawer opens",
            checked = settings.autoOpenKeyboardInDrawer,
            enabled = settings.showDrawerSearchBar,
            onCheckedChange = actions.onSetAutoOpenKeyboardInDrawer
        )

        SettingId.STAY_IN_DRAWER_AFTER_LAUNCH -> SettingsSwitchRow(
            title = "Stay in App Drawer after closing app",
            subtitle = "Keep the drawer open when launching an app from it; Home still returns to Home screen",
            checked = settings.stayInDrawerAfterAppLaunch,
            onCheckedChange = actions.onSetStayInDrawerAfterAppLaunch
        )

        SettingId.LAUNCHER_FONT -> SettingsChoiceRow(
            title = "Font",
            currentValue = resolveFontDisplayName(settings.launcherFont, settings.customFonts),
            onClick = actions.onOpenFontPicker
        )

        SettingId.ANIMATION_SPEED -> SettingsChoiceRow(
            title = "Animation speed",
            currentValue = settings.animationSpeed.displayName,
            onClick = actions.onOpenAnimationSpeedPicker
        )

        SettingId.SHOW_SUGGESTED_APPS -> SettingsSwitchRow(
            title = "Show suggested apps row",
            subtitle = "Display recent & frequent apps directly beneath search",
            checked = settings.showSuggestedApps,
            onCheckedChange = actions.onSetShowSuggestedApps
        )

        SettingId.DRAWER_COLUMNS -> SettingsSegmentedRow(
            title = "Drawer grid columns",
            subtitle = "Matches suggested row column count",
            options = listOf(4, 5),
            selectedOption = settings.drawerGridColumns,
            onOptionSelected = actions.onSetDrawerGridColumns
        )

        SettingId.DRAWER_SECTION_HEADERS -> SettingsSwitchRow(
            title = "Optional A–Z section headers",
            subtitle = "Group apps by initial letter (continuous grid is default)",
            checked = settings.showDrawerSectionHeaders,
            onCheckedChange = actions.onSetShowDrawerSectionHeaders
        )

        SettingId.HIDE_DRAWER_LABELS -> SettingsSwitchRow(
            title = "Hide app labels in drawer",
            subtitle = "Show clean icon-only tiles in the App Drawer",
            checked = settings.hideAppLabels,
            onCheckedChange = actions.onSetHideDrawerLabels
        )

        SettingId.HIDDEN_APPS -> SettingsChoiceRow(
            title = "Hidden apps",
            currentValue = formatHiddenAppsCount(settings.hiddenAppComponentKeys.size),
            onClick = actions.onOpenHiddenAppsManager
        )

        SettingId.SHOW_HIDDEN_APPS_IN_SEARCH -> SettingsSwitchRow(
            title = "Show hidden apps in search",
            subtitle = "Allow hidden apps to appear in fuzzy search results",
            checked = settings.showHiddenAppsInSearch,
            onCheckedChange = actions.onSetShowHiddenAppsInSearch
        )

        SettingId.DRAWER_FOLDERS -> SettingsChoiceRow(
            title = "App drawer folders",
            currentValue = formatDrawerFoldersCount(settings.drawerFolders.size),
            onClick = actions.onOpenDrawerFoldersManager
        )

        SettingId.SEARCH_CONTACTS_IN_DRAWER -> SettingsSwitchRow(
            title = "Search contacts in drawer",
            subtitle = "Show matching contacts with Call & Message actions",
            checked = settings.searchContactsInDrawer,
            onCheckedChange = actions.onSetSearchContactsInDrawer
        )

        SettingId.SHOW_DOCK -> SettingsSwitchRow(
            title = "Show dock",
            subtitle = "Display pinned bottom dock icons on Home",
            checked = settings.showDock,
            onCheckedChange = actions.onSetShowDock
        )
        SettingId.DOCK_ICON_COUNT -> SettingsSegmentedRow(
            title = "Dock icon count",
            subtitle = "Pinned icons above the bottom search pill",
            options = listOf(4, 5, 6),
            selectedOption = settings.dockIconCount,
            onOptionSelected = actions.onSetDockIconCount
        )

        SettingId.SWIPEABLE_DOCK_PAGES -> SettingsSwitchRow(
            title = "Swipeable dock pages",
            subtitle = "Swipe horizontally across multiple Dock icon rows",
            checked = settings.swipeableDockPagesEnabled,
            onCheckedChange = actions.onSetSwipeableDockPagesEnabled
        )

        SettingId.DOCK_PAGE_COUNT -> SettingsSegmentedRow(
            title = "Dock pages",
            subtitle = "Items on hidden pages stay safely preserved",
            options = listOf(2, 3),
            selectedOption = settings.dockPageCount,
            onOptionSelected = actions.onSetDockPageCount
        )

        SettingId.NOTIFICATION_BADGE_STYLE -> NotificationBadgeStyleRow(
            selected = settings.notificationBadgeStyle,
            onSelect = actions.onSetNotificationBadgeStyle
        )

        SettingId.SHOW_BADGES_IN_DRAWER -> SettingsSwitchRow(
            title = "Show in App Drawer",
            subtitle = "Display unread dots or counts on drawer icons",
            checked = settings.showBadgesInAppDrawer,
            enabled = settings.notificationBadgeStyle != NotificationBadgeStyle.OFF,
            onCheckedChange = actions.onSetShowBadgesInAppDrawer
        )

        SettingId.SHOW_NOTIFICATION_PREVIEW -> SettingsSwitchRow(
            title = "Notification preview in popup",
            subtitle = "Show latest notification when long-pressing an app",
            checked = settings.showNotificationPreviewInPopup,
            enabled = settings.notificationBadgeStyle != NotificationBadgeStyle.OFF,
            onCheckedChange = actions.onSetShowNotificationPreviewInPopup
        )

        SettingId.THEMED_ICONS -> SettingsSwitchRow(
            title = "Themed icons",
            subtitle = "Tint icons to match your Material You wallpaper palette",
            checked = settings.themedIconsEnabled,
            onCheckedChange = actions.onSetThemedIconsEnabled
        )

        SettingId.THEMED_ICONS_DRAWER -> SettingsSwitchRow(
            title = "Apply in App Drawer",
            subtitle = "Default is Home & Dock only (stock Pixel parity)",
            checked = settings.themedIconsInAppDrawer,
            enabled = settings.themedIconsEnabled,
            onCheckedChange = actions.onSetThemedIconsInAppDrawer
        )

        SettingId.THEMED_ICONS_FALLBACK -> SettingsSwitchRow(
            title = "Generate for unsupported apps",
            subtitle = "Create cohesive monochrome icons for apps without native layers",
            checked = settings.themedIconFallbackEnabled,
            enabled = settings.themedIconsEnabled,
            onCheckedChange = actions.onSetThemedIconFallbackEnabled
        )

        SettingId.SHOW_DOCK_BACKGROUND -> SettingsSwitchRow(
            title = "Show Dock Background",
            subtitle = "Add a tinted frosted backdrop behind pinned dock icons",
            checked = settings.showDockBackground,
            onCheckedChange = actions.onSetShowDockBackground
        )

        SettingId.DOCK_BACKGROUND_OPACITY -> SettingsSliderRow(
            title = "Dock Background Opacity",
            subtitle = "Control dock backdrop tint from 0% to 100%",
            value = settings.dockBackgroundOpacity,
            valueRange = LauncherPreferencesDataStore.MIN_OPACITY..LauncherPreferencesDataStore.MAX_OPACITY,
            onValueChange = actions.onSetDockBackgroundOpacity,
            enabled = settings.showDockBackground
        )

        SettingId.SEARCH_PILL_SHORTCUT -> SettingsChoiceRow(
            title = "Search pill 3rd shortcut",
            currentValue = settings.searchPillShortcut.displayName(),
            onClick = actions.onOpenShortcutPicker
        )

        SettingId.SEARCH_BAR_PROVIDER -> SettingsChoiceRow(
            title = "Search bar provider",
            currentValue = settings.searchBarProvider.displayName,
            onClick = actions.onOpenSearchProviderPicker
        )

        SettingId.SWIPE_DOWN_GESTURE -> SettingsChoiceRow(
            title = "Swipe down on Home",
            currentValue = settings.swipeDownGesture.displayName,
            onClick = actions.onOpenSwipeDownPicker
        )

        SettingId.DOUBLE_TAP_GESTURE -> SettingsChoiceRow(
            title = "Double-tap empty Home",
            currentValue = settings.doubleTapGesture.displayName,
            onClick = actions.onOpenDoubleTapPicker
        )

        SettingId.SHOW_AT_A_GLANCE -> SettingsSwitchRow(
            title = "Show At a Glance header",
            subtitle = "Display top date header on the Home screen",
            checked = settings.showAtAGlance,
            onCheckedChange = actions.onSetShowAtAGlance
        )

        SettingId.HIDE_HOME_LABELS -> SettingsSwitchRow(
            title = "Hide app labels on home",
            subtitle = "Show clean icon-only tiles on Home workspace",
            checked = settings.hideHomeAppLabels,
            onCheckedChange = actions.onSetHideHomeLabels
        )

        SettingId.HOME_GRID -> SettingsSegmentedRow(
            title = "Home grid layout",
            subtitle = "Columns x Rows for workspace",
            options = listOf(4, 5),
            selectedOption = settings.homeGridColumns,
            onOptionSelected = actions.onSetHomeGridColumns
        )
        SettingId.ICON_SIZE_SCALE -> SettingsSliderRow(
            title = "Icon size scale",
            subtitle = "Adjust desktop icon sizing",
            value = settings.iconSizeScale,
            valueRange = 0.8f..1.25f,
            onValueChange = actions.onSetIconSizeScale,
            valueLabel = "${(settings.iconSizeScale * 100f).roundToInt()}%",
            onReset = { actions.onSetIconSizeScale(1.0f) }
        )
        SettingId.LABEL_FONT_SCALE -> SettingsSliderRow(
            title = "Label font scale",
            subtitle = "Adjust desktop label text sizing",
            value = settings.labelFontScale,
            valueRange = 0.8f..1.2f,
            onValueChange = actions.onSetLabelFontScale,
            valueLabel = "${(settings.labelFontScale * 100f).roundToInt()}%",
            onReset = { actions.onSetLabelFontScale(1.0f) }
        )
        SettingId.LOCK_DESKTOP -> SettingsSwitchRow(
            title = "Lock desktop layout",
            subtitle = "Prevent accidental dragging and removal",
            checked = settings.lockDesktopLayout,
            onCheckedChange = actions.onSetLockDesktopLayout
        )
        SettingId.FOLDER_SHAPE -> SettingsChoiceRow(
            title = "Folder shape",
            currentValue = settings.folderShape,
            onClick = actions.onOpenFolderShapePicker
        )
        SettingId.FOLDER_INNER_GRID -> SettingsSegmentedRow(
            title = "Inner folder grid",
            subtitle = "Icons per row inside folders",
            options = listOf(3, 4),
            selectedOption = if (settings.folderInnerGrid == "3x3") 3 else 4,
            onOptionSelected = { actions.onSetFolderInnerGrid(if (it == 3) "3x3" else "4x4") }
        )
        SettingId.FOLDER_BLUR -> SettingsSwitchRow(
            title = "Blurred folder container",
            subtitle = "Translucent frosted Material 3 popup background",
            checked = settings.folderBlurEnabled,
            onCheckedChange = actions.onSetFolderBlurEnabled
        )
        SettingId.HAPTIC_FEEDBACK -> SettingsSwitchRow(
            title = "Haptic feedback",
            subtitle = "Vibration feedback on long-press, drag pickup, and drop",
            checked = settings.hapticFeedbackEnabled,
            onCheckedChange = actions.onSetHapticFeedbackEnabled
        )
        SettingId.STATUS_BAR_TINT -> SettingsChoiceRow(
            title = "Status bar icons",
            currentValue = settings.statusBarIconTint,
            onClick = {
                val next = when (settings.statusBarIconTint) {
                    "Auto" -> "Light"
                    "Light" -> "Dark"
                    else -> "Auto"
                }
                actions.onSetStatusBarIconTint(next)
            }
        )

        SettingId.WIDGET_CORNER_RADIUS -> SettingsSliderRow(
            title = "Widget corner rounding",
            subtitle = "Global rounded corner radius for placed widgets",
            value = settings.widgetCornerRadiusDp.toFloat(),
            valueRange = 0f..40f,
            onValueChange = { actions.onSetWidgetCornerRadiusDp(it.roundToInt()) },
            valueLabel = "${settings.widgetCornerRadiusDp} dp",
            onReset = { actions.onSetWidgetCornerRadiusDp(20) }
        )
        SettingId.WIDGET_PADDING -> SettingsSliderRow(
            title = "Widget padding",
            subtitle = "Breathing margin around placed widgets",
            value = settings.widgetPaddingDp.toFloat(),
            valueRange = 0f..12f,
            onValueChange = { actions.onSetWidgetPaddingDp(it.roundToInt()) },
            valueLabel = "${settings.widgetPaddingDp} dp",
            onReset = { actions.onSetWidgetPaddingDp(4) }
        )
        SettingId.DEFAULT_HOME_APP -> DefaultHomeAppRow(
            isDefaultHome = actions.isDefaultHome,
            onClick = actions.onDefaultHomeClick
        )
        SettingId.BACKUP_RESTORE -> SettingsChoiceRow(
            title = "Export & import JSON backup",
            currentValue = "Save or restore full layout & settings",
            onClick = actions.onOpenBackupRestoreCategory
        )
    }
}

private data class SettingsActions(
    val onSetEnableBlur: (Boolean) -> Unit,
    val onSetDrawerBlurRadiusPx: (Int) -> Unit,
    val onSetDrawerOpacity: (Float) -> Unit,
    val onSetShowDrawerSearchBar: (Boolean) -> Unit,
    val onSetAutoOpenKeyboardInDrawer: (Boolean) -> Unit,
    val onSetShowSuggestedApps: (Boolean) -> Unit,
    val onSetDrawerGridColumns: (Int) -> Unit,
    val onSetShowDrawerSectionHeaders: (Boolean) -> Unit,
    val onSetHideDrawerLabels: (Boolean) -> Unit,
    val onSetShowHiddenAppsInSearch: (Boolean) -> Unit,
    val onOpenHiddenAppsManager: () -> Unit,
    val onOpenDrawerFoldersManager: () -> Unit,
    val onSetSearchContactsInDrawer: (Boolean) -> Unit,
    val onSetStayInDrawerAfterAppLaunch: (Boolean) -> Unit,
    val onOpenFontPicker: () -> Unit,
    val onOpenAnimationSpeedPicker: () -> Unit,
    val onSetShowDock: (Boolean) -> Unit,
    val onSetDockIconCount: (Int) -> Unit,
    val onSetShowDockBackground: (Boolean) -> Unit,
    val onSetDockBackgroundOpacity: (Float) -> Unit,
    val onSetSwipeableDockPagesEnabled: (Boolean) -> Unit,
    val onSetDockPageCount: (Int) -> Unit,
    val onSetNotificationBadgeStyle: (NotificationBadgeStyle) -> Unit,
    val onSetShowBadgesInAppDrawer: (Boolean) -> Unit,
    val onSetShowNotificationPreviewInPopup: (Boolean) -> Unit,
    val onSetThemedIconsEnabled: (Boolean) -> Unit,
    val onSetThemedIconsInAppDrawer: (Boolean) -> Unit,
    val onSetThemedIconFallbackEnabled: (Boolean) -> Unit,
    val onOpenShortcutPicker: () -> Unit,
    val onOpenSearchProviderPicker: () -> Unit,
    val onOpenSwipeDownPicker: () -> Unit,
    val onOpenDoubleTapPicker: () -> Unit,
    val onOpenFolderShapePicker: () -> Unit,
    val onOpenAtAGlanceCategory: () -> Unit,
    val onOpenBackupRestoreCategory: () -> Unit,
    val onOpenWidgetPicker: () -> Unit,
    val onSetShowAtAGlance: (Boolean) -> Unit,
    val onSetHideHomeLabels: (Boolean) -> Unit,
    val onSetHomeGridColumns: (Int) -> Unit,
    val onSetIconSizeScale: (Float) -> Unit,
    val onSetLabelFontScale: (Float) -> Unit,
    val onSetLockDesktopLayout: (Boolean) -> Unit,
    val onSetFolderShape: (String) -> Unit,
    val onSetFolderInnerGrid: (String) -> Unit,
    val onSetFolderBlurEnabled: (Boolean) -> Unit,
    val onSetWidgetCornerRadiusDp: (Int) -> Unit,
    val onSetWidgetPaddingDp: (Int) -> Unit,
    val onSetHapticFeedbackEnabled: (Boolean) -> Unit,
    val onSetStatusBarIconTint: (String) -> Unit,
    val isDefaultHome: Boolean,
    val onDefaultHomeClick: () -> Unit
)

private enum class SettingId {
    ENABLE_BLUR,
    BLUR_INTENSITY,
    SHEET_OPACITY,
    SHOW_DRAWER_SEARCH,
    AUTO_OPEN_KEYBOARD,
    STAY_IN_DRAWER_AFTER_LAUNCH,
    LAUNCHER_FONT,
    ANIMATION_SPEED,
    SHOW_SUGGESTED_APPS,
    DRAWER_COLUMNS,
    DRAWER_SECTION_HEADERS,
    HIDE_DRAWER_LABELS,
    HIDDEN_APPS,
    SHOW_HIDDEN_APPS_IN_SEARCH,
    DRAWER_FOLDERS,
    SEARCH_CONTACTS_IN_DRAWER,
    SHOW_DOCK,
    DOCK_ICON_COUNT,
    SWIPEABLE_DOCK_PAGES,
    DOCK_PAGE_COUNT,
    NOTIFICATION_BADGE_STYLE,
    SHOW_BADGES_IN_DRAWER,
    SHOW_NOTIFICATION_PREVIEW,
    THEMED_ICONS,
    THEMED_ICONS_DRAWER,
    THEMED_ICONS_FALLBACK,
    SHOW_DOCK_BACKGROUND,
    DOCK_BACKGROUND_OPACITY,
    SEARCH_PILL_SHORTCUT,
    SEARCH_BAR_PROVIDER,
    SWIPE_DOWN_GESTURE,
    DOUBLE_TAP_GESTURE,
    SHOW_AT_A_GLANCE,
    HIDE_HOME_LABELS,
    HOME_GRID,
    ICON_SIZE_SCALE,
    LABEL_FONT_SCALE,
    LOCK_DESKTOP,
    FOLDER_SHAPE,
    FOLDER_INNER_GRID,
    FOLDER_BLUR,
    WIDGET_CORNER_RADIUS,
    WIDGET_PADDING,
    HAPTIC_FEEDBACK,
    STATUS_BAR_TINT,
    DEFAULT_HOME_APP,
    BACKUP_RESTORE
}

private data class SearchableSettingEntry(
    val id: SettingId,
    val category: SettingsCategory,
    val title: String,
    val subtitle: String,
    val keywords: String
)

private fun buildSearchEntries(): List<SearchableSettingEntry> = listOf(
    SearchableSettingEntry(
        SettingId.SHEET_OPACITY,
        SettingsCategory.APP_DRAWER,
        "Background Opacity",
        "Direct 0%–100% App Drawer tint",
        "opacity alpha transparent background sheet tint reset"
    ),
    SearchableSettingEntry(
        SettingId.ENABLE_BLUR,
        SettingsCategory.APP_DRAWER,
        "Enable Background Blur",
        "Blur live wallpaper behind the frosted App Drawer",
        "blur frost wallpaper glass theme transparency"
    ),
    SearchableSettingEntry(
        SettingId.BLUR_INTENSITY,
        SettingsCategory.APP_DRAWER,
        "Blur Intensity",
        "Cross-window wallpaper blur strength (0–150 px)",
        "blur intensity radius px strength frosted"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_DRAWER_SEARCH,
        SettingsCategory.APP_DRAWER,
        "Show search bar",
        "Display the Pixel search pill at top of App Drawer",
        "search bar pill drawer google"
    ),
    SearchableSettingEntry(
        SettingId.LAUNCHER_FONT,
        SettingsCategory.GENERAL_THEMING,
        "Font",
        "Choose a built-in typeface or import .ttf / .otf",
        "font typeface typography custom ttf otf jakarta inter outfit roboto appearance look feel"
    ),
    SearchableSettingEntry(
        SettingId.ANIMATION_SPEED,
        SettingsCategory.GENERAL_THEMING,
        "Animation speed",
        "0.5x Snappy, 1.0x Smooth, or Off",
        "animation speed motion snappy spring transition 0.5x 1.0x off"
    ),
    SearchableSettingEntry(
        SettingId.STAY_IN_DRAWER_AFTER_LAUNCH,
        SettingsCategory.APP_DRAWER,
        "Stay in App Drawer after closing app",
        "Keep drawer open after launching apps",
        "stay drawer return open app launch close back"
    ),
    SearchableSettingEntry(
        SettingId.AUTO_OPEN_KEYBOARD,
        SettingsCategory.APP_DRAWER,
        "Auto-open keyboard",
        "Focus search bar & show keyboard once drawer opens",
        "auto open keyboard focus search swipe up ime"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_SUGGESTED_APPS,
        SettingsCategory.APP_DRAWER,
        "Show suggested apps row",
        "Display recent & frequent apps directly beneath search",
        "suggested recent row top apps"
    ),
    SearchableSettingEntry(
        SettingId.DRAWER_COLUMNS,
        SettingsCategory.APP_DRAWER,
        "Drawer grid columns",
        "4 or 5 columns matching suggested row",
        "columns grid size density 4 5"
    ),
    SearchableSettingEntry(
        SettingId.DRAWER_SECTION_HEADERS,
        SettingsCategory.APP_DRAWER,
        "Optional A–Z section headers",
        "Group apps by initial letter (continuous grid is default)",
        "section headers alphabet a-z letter group"
    ),
    SearchableSettingEntry(
        SettingId.HIDE_DRAWER_LABELS,
        SettingsCategory.APP_DRAWER,
        "Hide app labels in drawer",
        "Icon-only tiles in App Drawer",
        "hide label text name icon only"
    ),
    SearchableSettingEntry(
        SettingId.HIDDEN_APPS,
        SettingsCategory.APP_DRAWER,
        "Hidden apps",
        "Hide selected apps from drawer and suggestions",
        "hidden hide apps checklist privacy conceal unhide"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_HIDDEN_APPS_IN_SEARCH,
        SettingsCategory.APP_DRAWER,
        "Show hidden apps in search",
        "Allow hidden apps to appear in fuzzy search results",
        "hidden apps search show privacy"
    ),
    SearchableSettingEntry(
        SettingId.DRAWER_FOLDERS,
        SettingsCategory.APP_DRAWER,
        "App drawer folders",
        "Group apps into folders inside the App Drawer",
        "drawer folders group create organize apps"
    ),
    SearchableSettingEntry(
        SettingId.SEARCH_CONTACTS_IN_DRAWER,
        SettingsCategory.APP_DRAWER,
        "Search contacts in drawer",
        "Show matching contacts with Call & Message actions",
        "contacts people call message search drawer phone"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_DOCK,
        SettingsCategory.DOCK,
        "Show dock",
        "Display pinned bottom dock icons on Home",
        "dock show hide toggle bottom"
    ),
    SearchableSettingEntry(
        SettingId.DOCK_ICON_COUNT,
        SettingsCategory.DOCK,
        "Dock icon count",
        "Pinned icons above bottom search pill",
        "dock count slots 4 5 6 icons"
    ),
    SearchableSettingEntry(
        SettingId.SWIPEABLE_DOCK_PAGES,
        SettingsCategory.DOCK,
        "Swipeable dock pages",
        "Multiple swipeable Dock rows",
        "dock swipeable pages multi page rows"
    ),
    SearchableSettingEntry(
        SettingId.DOCK_PAGE_COUNT,
        SettingsCategory.DOCK,
        "Dock pages",
        "Choose 2 or 3 Dock pages",
        "dock page count 2 3"
    ),
    SearchableSettingEntry(
        SettingId.NOTIFICATION_BADGE_STYLE,
        SettingsCategory.HOME_SCREEN,
        "Notification badge style",
        "Off, Dot, or Count badges on icons",
        "notification dot badge count unread"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_BADGES_IN_DRAWER,
        SettingsCategory.HOME_SCREEN,
        "Show badges in App Drawer",
        "Unread dots or counts on drawer apps",
        "notification badge app drawer"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_NOTIFICATION_PREVIEW,
        SettingsCategory.HOME_SCREEN,
        "Notification preview in popup",
        "Live notification card when long-pressing an app",
        "notification preview long press popup"
    ),
    SearchableSettingEntry(
        SettingId.THEMED_ICONS,
        SettingsCategory.GENERAL_THEMING,
        "Themed icons",
        "Material You monochrome icons on Home & Dock",
        "themed icons monochrome material you palette"
    ),
    SearchableSettingEntry(
        SettingId.THEMED_ICONS_DRAWER,
        SettingsCategory.GENERAL_THEMING,
        "Apply themed icons in App Drawer",
        "Optionally theme icons inside App Drawer",
        "themed icons app drawer"
    ),
    SearchableSettingEntry(
        SettingId.THEMED_ICONS_FALLBACK,
        SettingsCategory.GENERAL_THEMING,
        "Generate themed icons for unsupported apps",
        "Cohesive monochrome fallback for third-party apps",
        "themed icons fallback monochrome unsupported"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_DOCK_BACKGROUND,
        SettingsCategory.DOCK,
        "Show Dock Background",
        "Add a tinted frosted backdrop behind pinned dock icons",
        "dock background pill tint frost backdrop"
    ),
    SearchableSettingEntry(
        SettingId.DOCK_BACKGROUND_OPACITY,
        SettingsCategory.DOCK,
        "Dock Background Opacity",
        "Control dock backdrop tint from 0% to 100%",
        "dock opacity alpha transparent background"
    ),
    SearchableSettingEntry(
        SettingId.SEARCH_PILL_SHORTCUT,
        SettingsCategory.DOCK,
        "Search pill 3rd shortcut",
        "Gemini, Translate, Song Search, Weather, Dictionary",
        "shortcut gemini translate song weather dictionary pill search"
    ),
    SearchableSettingEntry(
        SettingId.SEARCH_BAR_PROVIDER,
        SettingsCategory.DOCK,
        "Search bar provider",
        "Google, DuckDuckGo, Brave, or Local App Search",
        "search provider engine google duckduckgo brave local app"
    ),
    SearchableSettingEntry(
        SettingId.SWIPE_DOWN_GESTURE,
        SettingsCategory.GESTURES,
        "Swipe down on Home",
        "Expand notifications, open app search, or none",
        "gesture swipe down notifications shade search"
    ),
    SearchableSettingEntry(
        SettingId.DOUBLE_TAP_GESTURE,
        SettingsCategory.GESTURES,
        "Double-tap empty Home",
        "Lock screen, open app search, or none",
        "gesture double tap lock screen sleep"
    ),
    SearchableSettingEntry(
        SettingId.SHOW_AT_A_GLANCE,
        SettingsCategory.HOME_SCREEN,
        "Show At a Glance header",
        "Display top date header on the Home screen",
        "at a glance date clock header home"
    ),
    SearchableSettingEntry(
        SettingId.HIDE_HOME_LABELS,
        SettingsCategory.HOME_SCREEN,
        "Hide app labels on home",
        "Applies to Home workspace icons",
        "hide home labels text icons"
    ),
    SearchableSettingEntry(
        SettingId.HOME_GRID,
        SettingsCategory.HOME_SCREEN,
        "Home grid layout",
        "Columns for workspace grid",
        "home grid columns 4 5"
    ),
    SearchableSettingEntry(
        SettingId.ICON_SIZE_SCALE,
        SettingsCategory.HOME_SCREEN,
        "Icon size scale",
        "Adjust desktop icon sizing",
        "icon size scale"
    ),
    SearchableSettingEntry(
        SettingId.LABEL_FONT_SCALE,
        SettingsCategory.HOME_SCREEN,
        "Label font scale",
        "Adjust desktop label text sizing",
        "label font text scale"
    ),
    SearchableSettingEntry(
        SettingId.LOCK_DESKTOP,
        SettingsCategory.HOME_SCREEN,
        "Lock desktop layout",
        "Prevent accidental dragging and removal",
        "lock desktop layout drag"
    ),
    SearchableSettingEntry(
        SettingId.HAPTIC_FEEDBACK,
        SettingsCategory.GENERAL_THEMING,
        "Haptic feedback",
        "Vibration feedback on long-press, drag pickup, and drop",
        "haptic vibration feedback touch"
    ),
    SearchableSettingEntry(
        SettingId.DEFAULT_HOME_APP,
        SettingsCategory.GENERAL_THEMING,
        "Default home app",
        "Set Glide Launcher as your default Home launcher",
        "default home launcher role switch glide app"
    ),
    SearchableSettingEntry(
        SettingId.STATUS_BAR_TINT,
        SettingsCategory.GENERAL_THEMING,
        "Status bar icons",
        "Auto / Light / Dark icon tint",
        "status bar icons tint auto light dark"
    ),
    SearchableSettingEntry(
        SettingId.FOLDER_SHAPE,
        SettingsCategory.FOLDERS,
        "Folder shape",
        "Circle, squircle, teardrop & more",
        "folder shape"
    ),
    SearchableSettingEntry(
        SettingId.FOLDER_INNER_GRID,
        SettingsCategory.FOLDERS,
        "Inner folder grid size",
        "3x3, 4x4, or adaptive",
        "folder grid"
    ),
    SearchableSettingEntry(
        SettingId.FOLDER_BLUR,
        SettingsCategory.FOLDERS,
        "Blurred folder container",
        "Frosted Material 3 popup",
        "folder blur"
    ),
    SearchableSettingEntry(
        SettingId.WIDGET_CORNER_RADIUS,
        SettingsCategory.WIDGETS,
        "Widget corner rounding",
        "Global rounded corner radius (0–40 dp)",
        "widget corner radius rounding shape"
    ),
    SearchableSettingEntry(
        SettingId.WIDGET_PADDING,
        SettingsCategory.WIDGETS,
        "Widget padding",
        "Breathing margin around widgets (0–12 dp)",
        "widget padding margin spacing"
    ),
    SearchableSettingEntry(
        SettingId.BACKUP_RESTORE,
        SettingsCategory.BACKUP_RESTORE,
        "Export & import JSON backup",
        "Save and restore layout",
        "backup restore export import json"
    )
)

@Composable
private fun NotificationBadgeStyleRow(
    selected: NotificationBadgeStyle,
    onSelect: (NotificationBadgeStyle) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text(
            text = "Badge style",
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Unread dots or pill counts on Home, Dock, Folders & Drawer",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            NotificationBadgeStyle.entries.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        )
                        .padding(vertical = 8.dp)
                        .let { mod ->
                            mod.then(
                                Modifier.clickableNoRipple { onSelect(option) }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.displayName,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DefaultHomeAppRow(
    isDefaultHome: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_home),
            contentDescription = null,
            tint = if (isDefaultHome) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Default home app",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isDefaultHome) {
                    "Current default launcher"
                } else {
                    "Not set as default — tap to choose"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isDefaultHome) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (isDefaultHome) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = "Default launcher active",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun NotificationAccessPromptRow(
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_notifications),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Notification access off",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Enable to show live dots, counts & previews",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onOpenSettings) {
            Text("Enable")
        }
    }
}

@Composable
private fun ThemedIconPreviewCard(
    previewApps: List<AppInfo>,
    themedEnabled: Boolean,
    fallbackEnabled: Boolean,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    modifier: Modifier = Modifier
) {
    val config = LocalThemedIconConfig.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (themedEnabled) {
                    if (fallbackEnabled) "Live preview • Material You + fallback"
                    else "Live preview • Native monochrome only"
                } else {
                    "Live preview • Full color icons"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (previewApps.isEmpty()) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        )
                    }
                } else {
                    previewApps.take(5).forEach { app ->
                        var iconSet by remember(app.componentKey) { mutableStateOf(getCachedIcon(app)) }
                        LaunchedEffect(app.componentKey) {
                            if (iconSet == null) {
                                iconSet = loadIcon(app)
                            }
                        }
                        val themedBitmap = rememberThemedIcon(
                            app = app,
                            enabled = themedEnabled && config.enabled,
                            sizePx = 128
                        )
                        val displayBitmap = if (themedEnabled) (themedBitmap ?: iconSet?.icon) else iconSet?.icon

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.width(56.dp)
                        ) {
                            if (displayBitmap != null) {
                                Image(
                                    bitmap = displayBitmap,
                                    contentDescription = app.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .aspectRatio(1f)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                )
                            }
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick
    )
