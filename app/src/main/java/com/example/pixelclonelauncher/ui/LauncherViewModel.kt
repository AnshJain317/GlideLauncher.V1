package com.example.pixelclonelauncher.ui

import android.graphics.Rect
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.pixelclonelauncher.AppContainer
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.apps.AppRepository
import com.example.pixelclonelauncher.data.backup.BackupRestoreResult
import com.example.pixelclonelauncher.data.backup.BackupValidationResult
import com.example.pixelclonelauncher.data.backup.LauncherBackupManager
import com.example.pixelclonelauncher.data.backup.ParsedBackup
import com.example.pixelclonelauncher.data.glance.AlarmMonitor
import com.example.pixelclonelauncher.data.glance.BatteryMonitor
import com.example.pixelclonelauncher.data.glance.CalendarMonitor
import com.example.pixelclonelauncher.data.glance.GlanceLiveBridge
import com.example.pixelclonelauncher.data.glance.HydrationManager
import com.example.pixelclonelauncher.data.glance.TorchMonitor
import com.example.pixelclonelauncher.data.glance.WeatherGlanceState
import com.example.pixelclonelauncher.data.glance.WeatherRepository
import com.example.pixelclonelauncher.data.local.AnimationSpeed
import com.example.pixelclonelauncher.data.local.AppLaunchStat
import com.example.pixelclonelauncher.data.local.AtAGlanceTextTone
import com.example.pixelclonelauncher.data.local.ContainerType
import com.example.pixelclonelauncher.data.local.CustomFontEntry
import com.example.pixelclonelauncher.data.local.DoubleTapGesture
import com.example.pixelclonelauncher.data.local.DrawerFolder
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.LauncherFontOption
import com.example.pixelclonelauncher.data.local.LauncherPreferencesDataStore
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.NotificationBadgeStyle
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut
import com.example.pixelclonelauncher.data.local.SwipeDownGesture
import com.example.pixelclonelauncher.data.local.WorkspaceGridOccupancy
import com.example.pixelclonelauncher.data.local.WorkspaceItemDao
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.search.DrawerSearchEngine
import com.example.pixelclonelauncher.data.search.ShortcutSearchCache
import com.example.pixelclonelauncher.data.search.UniversalSearchProvider
import com.example.pixelclonelauncher.data.search.UniversalSearchResults
import com.example.pixelclonelauncher.data.widgets.WidgetHostManager
import com.example.pixelclonelauncher.ui.theme.CustomFontStorage
import com.example.pixelclonelauncher.util.ScreenOffMethod
import com.example.pixelclonelauncher.util.VisualEffectsMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class HomeRevealEvent(
    val itemId: Int,
    val pageIndex: Int,
    val token: Long = System.nanoTime()
)

@Immutable
data class LauncherUiState(
    val isLoading: Boolean = true,
    val settingsLoaded: Boolean = false,
    val allApps: List<AppInfo> = emptyList(),
    val filteredApps: List<AppInfo> = emptyList(),
    val dockApps: List<AppInfo> = emptyList(),
    val suggestedApps: List<AppInfo> = emptyList(),
    val searchQuery: String = "",
    val settings: LauncherSettings = LauncherSettings(),
    val workspaceItems: List<WorkspaceItemEntity> = emptyList()
)

/**
 * Unidirectional MVVM ViewModel driving the Home shell, Frosted App Drawer, and Settings Hub.
 */
class LauncherViewModel(
    private val appRepository: AppRepository,
    private val preferencesDataStore: LauncherPreferencesDataStore,
    private val workspaceItemDao: WorkspaceItemDao,
    val weatherRepository: WeatherRepository,
    val torchMonitor: TorchMonitor,
    val calendarMonitor: CalendarMonitor,
    val alarmMonitor: AlarmMonitor,
    val batteryMonitor: BatteryMonitor,
    val hydrationManager: HydrationManager,
    val widgetHostManager: WidgetHostManager,
    val backupManager: LauncherBackupManager,
    val shortcutSearchCache: ShortcutSearchCache,
    private val universalSearchProvider: UniversalSearchProvider
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val workspaceMutex = Mutex()
    private val _homeRevealEvent = MutableStateFlow<HomeRevealEvent?>(null)
    val homeRevealEvent: StateFlow<HomeRevealEvent?> = _homeRevealEvent

    fun consumeHomeRevealEvent() {
        _homeRevealEvent.value = null
    }

    private val dockCountFlow = preferencesDataStore.settings
        .map { it.dockIconCount }
        .distinctUntilChanged()

    private val drawerColumnsFlow = preferencesDataStore.settings
        .map { it.drawerGridColumns }
        .distinctUntilChanged()

    private val hiddenAppsFlow = preferencesDataStore.settings
        .map { it.hiddenAppComponentKeys }
        .distinctUntilChanged()

    private val showHiddenAppsInSearchFlow = preferencesDataStore.settings
        .map { it.showHiddenAppsInSearch }
        .distinctUntilChanged()

    private val dockAppsFlow = combine(appRepository.apps, dockCountFlow) { allApps, dockCount ->
        appRepository.resolveDefaultDockApps(allApps, dockCount)
    }
        .onEach { dockApps -> appRepository.prewarmIcons(dockApps) }
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            replay = 1
        )

    private val suggestedAppsFlow = combine(
        appRepository.apps,
        dockAppsFlow,
        preferencesDataStore.launchStats,
        drawerColumnsFlow,
        hiddenAppsFlow
    ) { allApps, dockApps, launchStats, limit, hiddenKeys ->
        val visibleApps = if (hiddenKeys.isEmpty()) allApps else allApps.filter { it.componentKey !in hiddenKeys }
        val visibleDock = if (hiddenKeys.isEmpty()) dockApps else dockApps.filter { it.componentKey !in hiddenKeys }
        computeSuggestedApps(visibleApps, launchStats, visibleDock, limit)
    }.onEach { suggestedApps ->
        appRepository.prewarmIcons(suggestedApps)
    }

    private val filteredAppsFlow = combine(
        appRepository.apps,
        searchQuery,
        preferencesDataStore.launchStats,
        hiddenAppsFlow,
        showHiddenAppsInSearchFlow
    ) { allApps, query, launchStats, hiddenKeys, showHiddenInSearch ->
        val isSearching = query.isNotBlank()
        val sourceApps = when {
            hiddenKeys.isEmpty() -> allApps
            isSearching && showHiddenInSearch -> allApps
            else -> allApps.filter { it.componentKey !in hiddenKeys }
        }
        DrawerSearchEngine.rankApps(
            allApps = sourceApps,
            rawQuery = query,
            launchStats = launchStats
        )
    }.flowOn(Dispatchers.Default)

    private val searchContactsEnabledFlow = preferencesDataStore.settings
        .map { it.searchContactsInDrawer }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val universalSearchResults: StateFlow<UniversalSearchResults> = combine(
        searchQuery,
        appRepository.apps,
        searchContactsEnabledFlow
    ) { query, allApps, contactsEnabled ->
        Triple(query, allApps, contactsEnabled)
    }
        .mapLatest { (query, allApps, contactsEnabled) ->
            universalSearchProvider.search(
                rawQuery = query,
                allApps = allApps,
                searchContactsEnabled = contactsEnabled
            )
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UniversalSearchResults()
        )

    private val baseDrawerAndAppsFlow = combine(
        appRepository.apps,
        appRepository.isLoading,
        dockAppsFlow,
        suggestedAppsFlow,
        filteredAppsFlow
    ) { allApps, isLoading, dockApps, suggestedApps, filteredApps ->
        arrayOf<Any?>(allApps, isLoading, dockApps, suggestedApps, filteredApps)
    }

    val uiState: StateFlow<LauncherUiState> = combine(
        baseDrawerAndAppsFlow,
        preferencesDataStore.settings,
        searchQuery,
        workspaceItemDao.getAllItems()
    ) { base, settings, query, rawWorkspaceItems ->
        @Suppress("UNCHECKED_CAST")
        val allApps = base[0] as List<AppInfo>
        val isLoading = base[1] as Boolean
        @Suppress("UNCHECKED_CAST")
        val dockApps = base[2] as List<AppInfo>
        @Suppress("UNCHECKED_CAST")
        val suggestedApps = base[3] as List<AppInfo>
        @Suppress("UNCHECKED_CAST")
        val filteredApps = base[4] as List<AppInfo>

        LauncherUiState(
            isLoading = isLoading,
            settingsLoaded = true,
            allApps = allApps,
            filteredApps = filteredApps,
            dockApps = dockApps,
            suggestedApps = suggestedApps,
            searchQuery = query,
            settings = settings,
            workspaceItems = deduplicateFolderItemsInMemory(rawWorkspaceItems)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = LauncherUiState()
    )

    init {
        viewModelScope.launch {
            workspaceMutex.withLock {
                if (workspaceItemDao.getItemCount() == 0) {
                    val loadedApps = appRepository.apps.filter { it.isNotEmpty() }.first()
                    if (workspaceItemDao.getItemCount() == 0) {
                        seedWorkspaceItems(loadedApps)
                    }
                } else {
                    cleanupFoldersInRoom()
                    widgetHostManager.pruneOrphanedWidgets(workspaceItemDao)
                }
            }
        }
        // Immediately drop uninstalled packages from Home grid, Dock, and Folders
        // (and unwrap any folder left with fewer than 2 items) without restarting the launcher.
        viewModelScope.launch {
            appRepository.packageRemovedEvents.collect { removedPkg ->
                workspaceMutex.withLock {
                    val existing = workspaceItemDao.getAllItemsOnce()
                    val affectedFolderIds = existing
                        .filter { it.packageName == removedPkg && it.folderId != null }
                        .mapNotNull { it.folderId }
                        .distinct()
                    workspaceItemDao.deleteAppItemsByPackageName(removedPkg)
                    if (affectedFolderIds.isNotEmpty()) {
                        val afterDelete = workspaceItemDao.getAllItemsOnce()
                        for (fid in affectedFolderIds) {
                            unwrapFolderIfNeeded(afterDelete, fid)
                        }
                    }
                }
            }
        }
    }

    private suspend fun seedWorkspaceItems(allApps: List<AppInfo>) {
        if (allApps.isEmpty()) return

        val items = mutableListOf<WorkspaceItemEntity>()

        // Seed default dock apps from Room once on first launch.
        val dockApps = appRepository.resolveDefaultDockApps(allApps, 4)
        dockApps.forEachIndexed { index, app ->
            items.add(
                WorkspaceItemEntity(
                    type = ItemType.APP,
                    pageIndex = 0,
                    cellX = index,
                    cellY = 0,
                    container = ContainerType.DOCK,
                    packageName = app.packageName,
                    activityName = app.activityName
                )
            )
        }

        // Seed 4 starter apps on Home page 0, row 3.
        val dockKeys = dockApps.map { it.componentKey }.toSet()
        val remainingApps = allApps.filter { it.componentKey !in dockKeys }.take(4)
        remainingApps.forEachIndexed { index, app ->
            items.add(
                WorkspaceItemEntity(
                    type = ItemType.APP,
                    pageIndex = 0,
                    cellX = index,
                    cellY = 3,
                    container = ContainerType.WORKSPACE,
                    packageName = app.packageName,
                    activityName = app.activityName
                )
            )
        }

        workspaceItemDao.insertItems(items)
    }

    private fun appIdentityKey(item: WorkspaceItemEntity): String =
        "${item.packageName.orEmpty()}::${item.activityName.orEmpty()}::${item.shortcutId.orEmpty()}"

    private fun deduplicateFolderItemsInMemory(items: List<WorkspaceItemEntity>): List<WorkspaceItemEntity> {
        val seenByFolder = HashMap<String, MutableSet<String>>()
        return items.filter { item ->
            val fid = item.folderId
            if (fid == null) {
                true
            } else {
                val seen = seenByFolder.getOrPut(fid) { HashSet() }
                seen.add(appIdentityKey(item))
            }
        }
    }

    private suspend fun cleanupFoldersInRoom() {
        val allItems = workspaceItemDao.getAllItemsOnce()
        val byFolder = allItems.filter { it.folderId != null }.groupBy { it.folderId!! }
        val toDelete = mutableListOf<WorkspaceItemEntity>()

        for ((folderId, children) in byFolder) {
            val seen = HashSet<String>()
            val unique = mutableListOf<WorkspaceItemEntity>()
            for (child in children.sortedBy { it.id }) {
                if (seen.add(appIdentityKey(child))) {
                    unique.add(child)
                } else {
                    toDelete.add(child)
                }
            }

            val folderEntity = allItems.find { it.type == ItemType.FOLDER && it.id.toString() == folderId }
            if (folderEntity == null) {
                toDelete.addAll(unique)
            } else if (unique.size < 2) {
                unwrapFolderIfNeeded(allItems - toDelete.toSet(), folderId)
            }
        }

        toDelete.forEach { workspaceItemDao.deleteItem(it) }
    }

    private suspend fun unwrapFolderIfNeeded(allItemsSnapshot: List<WorkspaceItemEntity>, folderId: String) {
        val folderEntity = allItemsSnapshot.find {
            it.type == ItemType.FOLDER && it.id.toString() == folderId
        } ?: return

        val remaining = allItemsSnapshot
            .filter { it.folderId == folderId }
            .distinctBy { appIdentityKey(it) }

        when {
            remaining.isEmpty() -> {
                workspaceItemDao.deleteItem(folderEntity)
            }
            remaining.size == 1 -> {
                val survivor = remaining.first()
                workspaceItemDao.updateItem(
                    survivor.copy(
                        folderId = null,
                        pageIndex = folderEntity.pageIndex,
                        cellX = folderEntity.cellX,
                        cellY = folderEntity.cellY,
                        container = folderEntity.container
                    )
                )
                workspaceItemDao.deleteItem(folderEntity)
            }
            else -> {
                // Re-index child slots cleanly.
                val reindexed = remaining.mapIndexed { idx, child ->
                    if (child.cellX != idx || child.cellY != 0) {
                        child.copy(cellX = idx, cellY = 0)
                    } else {
                        null
                    }
                }.filterNotNull()
                if (reindexed.isNotEmpty()) {
                    workspaceItemDao.updateItems(reindexed)
                }
            }
        }
    }

    fun getCachedIcon(app: AppInfo): AppIconSet? = appRepository.getCachedIcon(app)

    fun prewarmAllIcons(priorityApps: List<AppInfo>, concurrency: Int = 2) {
        appRepository.prewarmAllIcons(priorityApps = priorityApps, concurrency = concurrency)
    }

    fun getRawIconDrawable(app: AppInfo): android.graphics.drawable.Drawable? =
        appRepository.getRawIconDrawable(app)

    fun moveWorkspaceItem(
        item: WorkspaceItemEntity,
        page: Int,
        cellX: Int,
        cellY: Int,
        container: ContainerType = ContainerType.WORKSPACE,
        allowMerge: Boolean = false
    ) {
        viewModelScope.launch {
            workspaceMutex.withLock {
                val allItems = workspaceItemDao.getAllItemsOnce()
                val current = allItems.find { it.id == item.id } ?: return@withLock
                val targetPage = page.coerceAtLeast(0)
                val targetCellY = if (container == ContainerType.DOCK) 0 else cellY

                // Same exact spot -> no-op.
                if (current.folderId == null &&
                    current.container == container &&
                    current.pageIndex == targetPage &&
                    current.cellX == cellX &&
                    current.cellY == targetCellY
                ) {
                    return@withLock
                }

                val existingItem = if (container == ContainerType.WORKSPACE) {
                    WorkspaceGridOccupancy.itemOccupyingCell(
                        items = allItems,
                        page = targetPage,
                        col = cellX,
                        row = targetCellY,
                        excludeItemId = current.id
                    )
                } else {
                    allItems.find {
                        it.folderId == null &&
                            it.id != current.id &&
                            it.container == container &&
                            it.pageIndex == targetPage &&
                            it.cellX == cellX &&
                            it.cellY == targetCellY
                    }
                }

                // NEVER allow an icon/folder to drop onto or swap with a widget.
                if (existingItem?.type == ItemType.WIDGET) {
                    return@withLock
                }

                val oldFolderId = current.folderId

                // Dragging a child out onto its own parent folder -> keep it inside.
                if (existingItem != null &&
                    oldFolderId != null &&
                    existingItem.type == ItemType.FOLDER &&
                    existingItem.id.toString() == oldFolderId
                ) {
                    return@withLock
                }

                when {
                    // Empty target cell / empty dock slot -> simple move.
                    existingItem == null -> {
                        workspaceItemDao.updateItem(
                            current.copy(
                                pageIndex = targetPage,
                                cellX = cellX,
                                cellY = targetCellY,
                                container = container,
                                folderId = null
                            )
                        )
                        if (oldFolderId != null) {
                            unwrapFolderIfNeeded(workspaceItemDao.getAllItemsOnce(), oldFolderId)
                        }
                    }

                    // DOCK <-> DOCK reorder: swap cleanly.
                    current.folderId == null &&
                        current.container == ContainerType.DOCK &&
                        container == ContainerType.DOCK -> {
                        workspaceItemDao.updateItems(
                            listOf(
                                current.copy(pageIndex = targetPage, cellX = cellX, cellY = 0, container = ContainerType.DOCK),
                                existingItem.copy(pageIndex = current.pageIndex, cellX = current.cellX, cellY = 0, container = ContainerType.DOCK)
                            )
                        )
                    }

                    // WORKSPACE -> occupied DOCK slot: swap cleanly.
                    current.folderId == null &&
                        current.container == ContainerType.WORKSPACE &&
                        container == ContainerType.DOCK -> {
                        workspaceItemDao.updateItems(
                            listOf(
                                current.copy(pageIndex = targetPage, cellX = cellX, cellY = 0, container = ContainerType.DOCK),
                                existingItem.copy(
                                    pageIndex = current.pageIndex,
                                    cellX = current.cellX,
                                    cellY = current.cellY,
                                    container = ContainerType.WORKSPACE
                                )
                            )
                        )
                    }

                    // Dragging an APP out of a FOLDER onto an occupied DOCK slot: swap cleanly if occupant is an APP.
                    oldFolderId != null &&
                        container == ContainerType.DOCK -> {
                        if (existingItem.type == ItemType.APP) {
                            val folderSiblings = allItems.filter { it.folderId == oldFolderId && it.id != current.id }
                            val duplicateInFolder = folderSiblings.any {
                                appIdentityKey(it) == appIdentityKey(existingItem)
                            }
                            if (!duplicateInFolder) {
                                workspaceItemDao.updateItems(
                                    listOf(
                                        current.copy(
                                            folderId = null,
                                            pageIndex = targetPage,
                                            cellX = cellX,
                                            cellY = 0,
                                            container = ContainerType.DOCK
                                        ),
                                        existingItem.copy(
                                            folderId = oldFolderId,
                                            pageIndex = current.pageIndex,
                                            cellX = current.cellX,
                                            cellY = current.cellY,
                                            container = ContainerType.WORKSPACE
                                        )
                                    )
                                )
                            } else {
                                // Still pull the child out only if there is an empty dock slot? Better: keep clean and no-op.
                                return@withLock
                            }
                        } else if (existingItem.type == ItemType.FOLDER && current.type == ItemType.APP) {
                            val targetFolderId = existingItem.id.toString()
                            val targetChildren = allItems.filter { it.folderId == targetFolderId }
                            if (targetChildren.none { appIdentityKey(it) == appIdentityKey(current) }) {
                                workspaceItemDao.updateItem(
                                    current.copy(
                                        folderId = targetFolderId,
                                        pageIndex = existingItem.pageIndex,
                                        cellX = targetChildren.size,
                                        cellY = 0,
                                        container = ContainerType.DOCK
                                    )
                                )
                                unwrapFolderIfNeeded(workspaceItemDao.getAllItemsOnce(), oldFolderId)
                            }
                        }
                    }

                    // Dropping an APP onto an existing FOLDER -> add (deduplicated) only when allowMerge is true.
                    allowMerge && current.type == ItemType.APP && existingItem.type == ItemType.FOLDER -> {
                        val targetFolderId = existingItem.id.toString()
                        val targetChildren = allItems.filter { it.folderId == targetFolderId }
                        val isDuplicate = targetChildren.any { appIdentityKey(it) == appIdentityKey(current) }
                        if (!isDuplicate) {
                            workspaceItemDao.updateItem(
                                current.copy(
                                    folderId = targetFolderId,
                                    pageIndex = existingItem.pageIndex,
                                    cellX = targetChildren.size,
                                    cellY = 0,
                                    container = existingItem.container
                                )
                            )
                            if (oldFolderId != null) {
                                unwrapFolderIfNeeded(workspaceItemDao.getAllItemsOnce(), oldFolderId)
                            }
                        }
                    }

                    // Dropping an APP onto another APP on WORKSPACE -> create a new Folder only when allowMerge is true.
                    allowMerge && current.type == ItemType.APP && existingItem.type == ItemType.APP -> {
                        if (appIdentityKey(existingItem) == appIdentityKey(current)) {
                            return@withLock
                        }
                        val folder = WorkspaceItemEntity(
                            type = ItemType.FOLDER,
                            pageIndex = targetPage,
                            cellX = cellX,
                            cellY = targetCellY,
                            container = container,
                            folderName = "Folder",
                            isCoverMode = false
                        )
                        val newFolderId = workspaceItemDao.insertItem(folder).toString()
                        workspaceItemDao.updateItems(
                            listOf(
                                existingItem.copy(folderId = newFolderId, cellX = 0, cellY = 0),
                                current.copy(
                                    folderId = newFolderId,
                                    cellX = 1,
                                    cellY = 0,
                                    pageIndex = targetPage,
                                    container = container
                                )
                            )
                        )
                        if (oldFolderId != null) {
                            unwrapFolderIfNeeded(workspaceItemDao.getAllItemsOnce(), oldFolderId)
                        }
                    }

                    // Dropping a FOLDER onto any occupied cell -> swap cleanly.
                    current.type == ItemType.FOLDER && current.folderId == null -> {
                        workspaceItemDao.updateItems(
                            listOf(
                                current.copy(
                                    pageIndex = targetPage,
                                    cellX = cellX,
                                    cellY = targetCellY,
                                    container = container
                                ),
                                existingItem.copy(
                                    pageIndex = current.pageIndex,
                                    cellX = current.cellX,
                                    cellY = current.cellY,
                                    container = current.container
                                )
                            )
                        )
                    }
                }
            }
        }
    }

    fun removeWorkspaceItem(item: WorkspaceItemEntity) {
        viewModelScope.launch {
            workspaceMutex.withLock {
                val allItems = workspaceItemDao.getAllItemsOnce()
                val current = allItems.find { it.id == item.id } ?: return@withLock
                val oldFolderId = current.folderId

                workspaceItemDao.deleteItem(current)

                if (current.type == ItemType.WIDGET && current.appWidgetId >= 0) {
                    widgetHostManager.deleteWidgetId(current.appWidgetId)
                } else if (oldFolderId != null) {
                    unwrapFolderIfNeeded(workspaceItemDao.getAllItemsOnce(), oldFolderId)
                } else if (current.type == ItemType.FOLDER) {
                    workspaceItemDao.deleteByFolderId(current.id.toString())
                }
            }
        }
    }

    fun renameFolder(folderId: Int, newName: String) {
        val sanitized = newName.trim().ifEmpty { "Folder" }
        viewModelScope.launch {
            workspaceMutex.withLock {
                val current = workspaceItemDao.getAllItemsOnce().find { it.id == folderId } ?: return@withLock
                if (current.folderName != sanitized) {
                    workspaceItemDao.updateItem(current.copy(folderName = sanitized))
                }
            }
        }
    }

    fun updateWorkspaceItem(item: WorkspaceItemEntity) {
        viewModelScope.launch {
            workspaceMutex.withLock {
                val current = workspaceItemDao.getAllItemsOnce().find { it.id == item.id } ?: return@withLock
                workspaceItemDao.updateItem(
                    current.copy(
                        customLabel = item.customLabel,
                        folderName = item.folderName,
                        isCoverMode = item.isCoverMode,
                        swipeUpPackageName = item.swipeUpPackageName
                    )
                )
            }
        }
    }

    fun addAppToWorkspace(
        app: AppInfo,
        page: Int,
        cellX: Int,
        cellY: Int,
        container: ContainerType = ContainerType.WORKSPACE,
        allowMerge: Boolean = false
    ) {
        viewModelScope.launch {
            workspaceMutex.withLock {
                val allItems = workspaceItemDao.getAllItemsOnce()
                val targetPage = page.coerceAtLeast(0)
                val targetCellY = if (container == ContainerType.DOCK) 0 else cellY
                val appKey = "${app.packageName}::${app.activityName}::"

                val existingItem = if (container == ContainerType.WORKSPACE) {
                    WorkspaceGridOccupancy.itemOccupyingCell(
                        items = allItems,
                        page = targetPage,
                        col = cellX,
                        row = targetCellY
                    )
                } else {
                    allItems.find {
                        it.folderId == null &&
                            it.container == container &&
                            it.pageIndex == targetPage &&
                            it.cellX == cellX &&
                            it.cellY == targetCellY
                    }
                }

                // NEVER overwrite or merge into a widget cell.
                if (existingItem?.type == ItemType.WIDGET) {
                    return@withLock
                }

                when {
                    existingItem == null -> {
                        workspaceItemDao.insertItem(
                            WorkspaceItemEntity(
                                type = ItemType.APP,
                                pageIndex = targetPage,
                                cellX = cellX,
                                cellY = targetCellY,
                                container = container,
                                packageName = app.packageName,
                                activityName = app.activityName
                            )
                        )
                    }

                    allowMerge && existingItem.type == ItemType.FOLDER -> {
                        val targetFolderId = existingItem.id.toString()
                        val targetChildren = allItems.filter { it.folderId == targetFolderId }
                        val isDuplicate = targetChildren.any { appIdentityKey(it) == appKey }
                        if (!isDuplicate) {
                            workspaceItemDao.insertItem(
                                WorkspaceItemEntity(
                                    type = ItemType.APP,
                                    pageIndex = existingItem.pageIndex,
                                    cellX = targetChildren.size,
                                    cellY = 0,
                                    container = existingItem.container,
                                    packageName = app.packageName,
                                    activityName = app.activityName,
                                    folderId = targetFolderId
                                )
                            )
                        }
                    }

                    allowMerge && existingItem.type == ItemType.APP -> {
                        if (appIdentityKey(existingItem) == appKey) return@withLock
                        val folder = WorkspaceItemEntity(
                            type = ItemType.FOLDER,
                            pageIndex = targetPage,
                            cellX = cellX,
                            cellY = targetCellY,
                            container = container,
                            folderName = "Folder",
                            isCoverMode = false
                        )
                        val newFolderId = workspaceItemDao.insertItem(folder).toString()
                        workspaceItemDao.updateItem(existingItem.copy(folderId = newFolderId, cellX = 0, cellY = 0))
                        workspaceItemDao.insertItem(
                            WorkspaceItemEntity(
                                type = ItemType.APP,
                                pageIndex = targetPage,
                                cellX = 1,
                                cellY = 0,
                                container = container,
                                packageName = app.packageName,
                                activityName = app.activityName,
                                folderId = newFolderId
                            )
                        )
                    }
                }
            }
        }
    }

    fun addAppToHomeFirstAvailable(
        app: AppInfo,
        columns: Int = 4,
        rows: Int = 5,
        onAdded: ((itemId: Int, pageIndex: Int) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val inserted = workspaceMutex.withLock {
                val items = workspaceItemDao.getAllItemsOnce()
                val placement = WorkspaceGridOccupancy.findFirstAvailableSpace(
                    items = items,
                    preferredPage = 0,
                    spanX = 1,
                    spanY = 1,
                    maxCols = columns,
                    maxRows = rows
                )
                val id = workspaceItemDao.insertItem(
                    WorkspaceItemEntity(
                        type = ItemType.APP,
                        pageIndex = placement.page,
                        cellX = placement.cellX,
                        cellY = placement.cellY,
                        container = ContainerType.WORKSPACE,
                        packageName = app.packageName,
                        activityName = app.activityName
                    )
                ).toInt()
                id to placement.page
            }
            val (id, page) = inserted
            _homeRevealEvent.value = HomeRevealEvent(itemId = id, pageIndex = page)
            onAdded?.invoke(id, page)
        }
    }

    fun addShortcutToHomeFirstAvailable(
        packageName: String,
        activityName: String?,
        shortcutId: String,
        label: String,
        columns: Int = 4,
        rows: Int = 5,
        onAdded: ((itemId: Int, pageIndex: Int) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val inserted = workspaceMutex.withLock {
                val items = workspaceItemDao.getAllItemsOnce()
                val placement = WorkspaceGridOccupancy.findFirstAvailableSpace(
                    items = items,
                    preferredPage = 0,
                    spanX = 1,
                    spanY = 1,
                    maxCols = columns,
                    maxRows = rows
                )
                val id = workspaceItemDao.insertItem(
                    WorkspaceItemEntity(
                        type = ItemType.APP,
                        pageIndex = placement.page,
                        cellX = placement.cellX,
                        cellY = placement.cellY,
                        container = ContainerType.WORKSPACE,
                        packageName = packageName,
                        activityName = activityName,
                        customLabel = label,
                        shortcutId = shortcutId
                    )
                ).toInt()
                id to placement.page
            }
            val (id, page) = inserted
            _homeRevealEvent.value = HomeRevealEvent(itemId = id, pageIndex = page)
            onAdded?.invoke(id, page)
        }
    }

    suspend fun loadIcon(app: AppInfo): AppIconSet? = appRepository.loadIcon(app)

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun clearSearchQuery() {
        searchQuery.value = ""
    }

    fun launchApp(app: AppInfo, sourceBounds: Rect?, anchorView: android.view.View? = null): Boolean {
        val launched = appRepository.appLauncher.launch(
            app = app,
            sourceBounds = sourceBounds,
            anchorView = anchorView
        )
        if (launched) {
            viewModelScope.launch {
                preferencesDataStore.recordAppLaunch(app.statsKey)
            }
        }
        return launched
    }

    // Live DataStore settings setters
    fun setEnableBackgroundBlur(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setEnableBackgroundBlur(enabled) }
    }

    fun setDrawerBlurRadiusPx(radiusPx: Int) {
        viewModelScope.launch { preferencesDataStore.setDrawerBlurRadiusPx(radiusPx) }
    }

    fun setDrawerSheetOpacity(opacity: Float) {
        viewModelScope.launch { preferencesDataStore.setDrawerSheetOpacity(opacity) }
    }

    fun setShowDrawerSearchBar(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowDrawerSearchBar(show) }
    }

    fun setAutoOpenKeyboardInDrawer(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setAutoOpenKeyboardInDrawer(enabled) }
    }

    fun setShowSuggestedApps(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowSuggestedApps(show) }
    }

    fun setDrawerGridColumns(columns: Int) {
        viewModelScope.launch { preferencesDataStore.setDrawerGridColumns(columns) }
    }

    fun setShowDrawerSectionHeaders(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowDrawerSectionHeaders(show) }
    }

    fun setHideAppLabels(hide: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHideAppLabels(hide) }
    }

    fun setHiddenAppComponentKeys(keys: Set<String>) {
        viewModelScope.launch { preferencesDataStore.setHiddenAppComponentKeys(keys) }
    }

    fun setShowHiddenAppsInSearch(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowHiddenAppsInSearch(show) }
    }

    fun upsertDrawerFolder(folder: DrawerFolder) {
        viewModelScope.launch {
            val sanitized = folder.copy(
                name = folder.name.trim().ifEmpty { "Folder" },
                appComponentKeys = folder.appComponentKeys.distinct()
            )
            val current = uiState.value.settings.drawerFolders
            val updated = if (current.any { it.id == sanitized.id }) {
                current.map { if (it.id == sanitized.id) sanitized else it }
            } else {
                current + sanitized
            }
            preferencesDataStore.setDrawerFolders(updated)
        }
    }

    fun renameDrawerFolder(folderId: String, newName: String) {
        viewModelScope.launch {
            val sanitized = newName.trim().ifEmpty { "Folder" }
            val current = uiState.value.settings.drawerFolders
            if (current.none { it.id == folderId }) return@launch
            val updated = current.map { folder ->
                if (folder.id == folderId && folder.name != sanitized) {
                    folder.copy(name = sanitized)
                } else {
                    folder
                }
            }
            preferencesDataStore.setDrawerFolders(updated)
        }
    }

    fun deleteDrawerFolder(folderId: String) {
        viewModelScope.launch {
            val updated = uiState.value.settings.drawerFolders.filterNot { it.id == folderId }
            preferencesDataStore.setDrawerFolders(updated)
        }
    }

    fun setSearchContactsInDrawer(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setSearchContactsInDrawer(enabled) }
    }

    fun setStayInDrawerAfterAppLaunch(stay: Boolean) {
        viewModelScope.launch { preferencesDataStore.setStayInDrawerAfterAppLaunch(stay) }
    }

    fun setLauncherFont(fontKey: String) {
        viewModelScope.launch { preferencesDataStore.setLauncherFont(fontKey) }
    }

    fun importCustomFont(
        context: android.content.Context,
        uri: android.net.Uri,
        onResult: (Result<CustomFontEntry>) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CustomFontStorage.importFromUri(context, uri)
            }
            result.onSuccess { entry ->
                val current = preferencesDataStore.settings.first().customFonts
                val updated = current.filterNot { it.id == entry.id } + entry
                preferencesDataStore.setCustomFonts(updated)
                preferencesDataStore.setLauncherFont(entry.id)
            }
            onResult(result)
        }
    }

    fun deleteCustomFont(context: android.content.Context, entry: CustomFontEntry) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                CustomFontStorage.deleteFont(context, entry)
            }
            val currentSettings = preferencesDataStore.settings.first()
            val updated = currentSettings.customFonts.filterNot { it.id == entry.id }
            preferencesDataStore.setCustomFonts(updated)
            if (currentSettings.launcherFont == entry.id) {
                preferencesDataStore.setLauncherFont(LauncherFontOption.SYSTEM_DEFAULT.storageValue)
            }
        }
    }

    fun setAnimationSpeed(speed: AnimationSpeed) {
        viewModelScope.launch { preferencesDataStore.setAnimationSpeed(speed) }
    }

    fun setVisualEffectsMode(mode: VisualEffectsMode) {
        viewModelScope.launch { preferencesDataStore.setVisualEffectsMode(mode) }
    }

    fun setScreenOffMethod(method: ScreenOffMethod) {
        viewModelScope.launch { preferencesDataStore.setScreenOffMethod(method) }
    }

    fun refreshDrawerShortcuts(force: Boolean = false) {
        viewModelScope.launch { shortcutSearchCache.refreshIfStale(force = force) }
    }

    fun setDockIconCount(count: Int) {
        viewModelScope.launch { preferencesDataStore.setDockIconCount(count) }
    }

    fun setShowDock(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowDock(show) }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHapticFeedbackEnabled(enabled) }
    }

    fun setStatusBarIconTint(tint: String) {
        viewModelScope.launch { preferencesDataStore.setStatusBarIconTint(tint) }
    }

    fun setHasPromptedDefaultHome(prompted: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHasPromptedDefaultHome(prompted) }
    }

    fun setHasCompletedPermissionSetup(completed: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHasCompletedPermissionSetup(completed) }
    }

    fun setShowDockBackground(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowDockBackground(show) }
    }

    fun setDockBackgroundOpacity(opacity: Float) {
        viewModelScope.launch { preferencesDataStore.setDockBackgroundOpacity(opacity) }
    }

    fun setSearchPillShortcut(shortcut: SearchPillShortcut) {
        viewModelScope.launch { preferencesDataStore.setSearchPillShortcut(shortcut) }
    }

    fun setShowAtAGlance(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowAtAGlance(show) }
    }

    fun setHideHomeAppLabels(hide: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHideHomeAppLabels(hide) }
    }

    fun setHomeGridColumns(columns: Int) {
        val safeColumns = columns.coerceIn(4, 5)
        viewModelScope.launch {
            workspaceMutex.withLock {
                val currentSettings = preferencesDataStore.settings.first()
                val previousColumns = currentSettings.homeGridColumns
                val maxRows = currentSettings.homeGridRows.coerceAtLeast(1)

                if (safeColumns < previousColumns) {
                    val allItems = workspaceItemDao.getAllItemsOnce()
                    val workspaceItems = allItems
                        .filter { it.container == ContainerType.WORKSPACE && it.folderId == null }
                        .sortedWith(
                            compareBy<WorkspaceItemEntity> { it.pageIndex }
                                .thenBy { it.cellY }
                                .thenBy { it.cellX }
                                .thenBy { it.id }
                        )

                    val placed = mutableListOf<WorkspaceItemEntity>()
                    val toRelocate = mutableListOf<WorkspaceItemEntity>()
                    val modifiedIds = HashSet<Int>()

                    for (item in workspaceItems) {
                        val rawSpanX = item.spanX.coerceAtLeast(1)
                        val clampedSpanX = if (item.type == ItemType.WIDGET) {
                            rawSpanX.coerceAtMost(safeColumns)
                        } else {
                            rawSpanX
                        }
                        val adjusted = if (clampedSpanX != item.spanX) {
                            modifiedIds.add(item.id)
                            item.copy(spanX = clampedSpanX)
                        } else {
                            item
                        }
                        val safeSpanX = adjusted.spanX.coerceAtLeast(1)
                        val safeSpanY = adjusted.spanY.coerceAtLeast(1)
                        val outOfBounds = adjusted.cellX < 0 ||
                            adjusted.cellX >= safeColumns ||
                            adjusted.cellX + safeSpanX > safeColumns ||
                            adjusted.cellY < 0 ||
                            adjusted.cellY + safeSpanY > maxRows
                        val collides = !outOfBounds && !WorkspaceGridOccupancy.canPlaceSpan(
                            items = placed,
                            page = adjusted.pageIndex,
                            col = adjusted.cellX,
                            row = adjusted.cellY,
                            spanX = safeSpanX,
                            spanY = safeSpanY,
                            maxCols = safeColumns,
                            maxRows = maxRows
                        )
                        if (!outOfBounds && !collides) {
                            placed.add(adjusted)
                        } else {
                            toRelocate.add(adjusted)
                        }
                    }

                    val updates = mutableListOf<WorkspaceItemEntity>()
                    for (item in placed) {
                        if (item.id in modifiedIds) {
                            updates.add(item)
                        }
                    }
                    for (item in toRelocate) {
                        val placement = WorkspaceGridOccupancy.findFirstAvailableSpace(
                            items = placed,
                            preferredPage = item.pageIndex.coerceAtLeast(0),
                            spanX = item.spanX.coerceAtLeast(1),
                            spanY = item.spanY.coerceAtLeast(1),
                            maxCols = safeColumns,
                            maxRows = maxRows
                        )
                        val relocated = item.copy(
                            pageIndex = placement.page,
                            cellX = placement.cellX,
                            cellY = placement.cellY
                        )
                        placed.add(relocated)
                        updates.add(relocated)
                    }

                    if (updates.isNotEmpty()) {
                        workspaceItemDao.updateItems(updates)
                    }
                }

                preferencesDataStore.setHomeGridColumns(safeColumns)
            }
        }
    }

    fun setIconSizeScale(scale: Float) {
        viewModelScope.launch { preferencesDataStore.setIconSizeScale(scale) }
    }

    fun setLabelFontScale(scale: Float) {
        viewModelScope.launch { preferencesDataStore.setLabelFontScale(scale) }
    }

    fun setLockDesktopLayout(lock: Boolean) {
        viewModelScope.launch { preferencesDataStore.setLockDesktopLayout(lock) }
    }

    fun setFolderShape(shape: String) {
        viewModelScope.launch { preferencesDataStore.setFolderShape(shape) }
    }

    fun setFolderInnerGrid(grid: String) {
        viewModelScope.launch { preferencesDataStore.setFolderInnerGrid(grid) }
    }

    fun setFolderBlurEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setFolderBlurEnabled(enabled) }
    }

    // Milestone 4A: Widget placement, moving, resizing, orphan cleanup & settings
    fun addWidgetToHome(
        appWidgetId: Int,
        providerComponent: String,
        packageName: String,
        spanX: Int,
        spanY: Int,
        preferredPage: Int,
        columns: Int,
        rows: Int,
        onAdded: ((itemId: Int, pageIndex: Int) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val inserted = workspaceMutex.withLock {
                val items = workspaceItemDao.getAllItemsOnce()
                val placement = WorkspaceGridOccupancy.findFirstAvailableSpace(
                    items = items,
                    preferredPage = preferredPage,
                    spanX = spanX,
                    spanY = spanY,
                    maxCols = columns,
                    maxRows = rows
                )
                val safeSpanX = spanX.coerceIn(1, columns.coerceAtLeast(1))
                val safeSpanY = spanY.coerceIn(1, rows.coerceAtLeast(1))
                val id = workspaceItemDao.insertItem(
                    WorkspaceItemEntity(
                        type = ItemType.WIDGET,
                        pageIndex = placement.page,
                        cellX = placement.cellX,
                        cellY = placement.cellY,
                        container = ContainerType.WORKSPACE,
                        packageName = packageName,
                        appWidgetId = appWidgetId,
                        spanX = safeSpanX,
                        spanY = safeSpanY,
                        widgetProviderClass = providerComponent
                    )
                ).toInt()
                id to placement.page
            }
            val (id, page) = inserted
            _homeRevealEvent.value = HomeRevealEvent(itemId = id, pageIndex = page)
            onAdded?.invoke(id, page)
        }
    }

    fun moveWidgetItem(
        item: WorkspaceItemEntity,
        targetPage: Int,
        targetCol: Int,
        targetRow: Int,
        columns: Int,
        rows: Int
    ) {
        viewModelScope.launch {
            workspaceMutex.withLock {
                val allItems = workspaceItemDao.getAllItemsOnce()
                val current = allItems.find { it.id == item.id && it.type == ItemType.WIDGET }
                    ?: return@withLock
                val fits = WorkspaceGridOccupancy.canPlaceSpan(
                    items = allItems,
                    page = targetPage,
                    col = targetCol,
                    row = targetRow,
                    spanX = current.spanX,
                    spanY = current.spanY,
                    maxCols = columns,
                    maxRows = rows,
                    excludeItemId = current.id
                )
                if (!fits) return@withLock
                workspaceItemDao.updateItem(
                    current.copy(
                        pageIndex = targetPage,
                        cellX = targetCol,
                        cellY = targetRow,
                        container = ContainerType.WORKSPACE,
                        folderId = null
                    )
                )
            }
        }
    }

    fun resizeWidgetItem(
        itemId: Int,
        newCol: Int,
        newRow: Int,
        newSpanX: Int,
        newSpanY: Int,
        columns: Int,
        rows: Int
    ) {
        viewModelScope.launch {
            workspaceMutex.withLock {
                val allItems = workspaceItemDao.getAllItemsOnce()
                val current = allItems.find { it.id == itemId && it.type == ItemType.WIDGET }
                    ?: return@withLock
                val fits = WorkspaceGridOccupancy.canPlaceSpan(
                    items = allItems,
                    page = current.pageIndex,
                    col = newCol,
                    row = newRow,
                    spanX = newSpanX,
                    spanY = newSpanY,
                    maxCols = columns,
                    maxRows = rows,
                    excludeItemId = current.id
                )
                if (!fits) return@withLock
                workspaceItemDao.updateItem(
                    current.copy(
                        cellX = newCol,
                        cellY = newRow,
                        spanX = newSpanX.coerceAtLeast(1),
                        spanY = newSpanY.coerceAtLeast(1)
                    )
                )
            }
        }
    }

    fun pruneOrphanedWidgets() {
        viewModelScope.launch {
            workspaceMutex.withLock {
                widgetHostManager.pruneOrphanedWidgets(workspaceItemDao)
            }
        }
    }

    fun setWidgetCornerRadiusDp(radiusDp: Int) {
        viewModelScope.launch { preferencesDataStore.setWidgetCornerRadiusDp(radiusDp) }
    }

    fun setWidgetPaddingDp(paddingDp: Int) {
        viewModelScope.launch { preferencesDataStore.setWidgetPaddingDp(paddingDp) }
    }

    fun setDefaultCoverModeHint(hint: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDefaultCoverModeHint(hint) }
    }

    // Milestone 3: Search Provider & Gestures
    fun setSearchBarProvider(provider: SearchBarProvider) {
        viewModelScope.launch { preferencesDataStore.setSearchBarProvider(provider) }
    }

    fun setSwipeableDockPagesEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setSwipeableDockPagesEnabled(enabled) }
    }

    fun setDockPageCount(count: Int) {
        viewModelScope.launch { preferencesDataStore.setDockPageCount(count) }
    }

    // Milestone 4B: Notification Badges & Material You Themed Icons
    fun setNotificationBadgeStyle(style: NotificationBadgeStyle) {
        viewModelScope.launch { preferencesDataStore.setNotificationBadgeStyle(style) }
    }

    fun setShowBadgesInAppDrawer(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowBadgesInAppDrawer(show) }
    }

    fun setShowNotificationPreviewInPopup(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowNotificationPreviewInPopup(show) }
    }

    fun setThemedIconsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setThemedIconsEnabled(enabled) }
    }

    fun setThemedIconsInAppDrawer(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setThemedIconsInAppDrawer(enabled) }
    }

    fun setThemedIconFallbackEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setThemedIconFallbackEnabled(enabled) }
    }

    fun setSwipeDownGesture(gesture: SwipeDownGesture) {
        viewModelScope.launch { preferencesDataStore.setSwipeDownGesture(gesture) }
    }

    fun setDoubleTapGesture(gesture: DoubleTapGesture) {
        viewModelScope.launch { preferencesDataStore.setDoubleTapGesture(gesture) }
    }

    // Milestone 3: At a Glance & Weather
    fun setGlanceWeatherEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceWeatherEnabled(enabled) }
    }

    fun setGlanceTempUnitFahrenheit(useFahrenheit: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceTempUnitFahrenheit(useFahrenheit) }
    }

    fun setAtAGlanceTextTone(tone: AtAGlanceTextTone) {
        viewModelScope.launch { preferencesDataStore.setAtAGlanceTextTone(tone) }
    }

    fun setGreetingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGreetingEnabled(enabled) }
    }

    fun setGreetingUserName(name: String) {
        viewModelScope.launch { preferencesDataStore.setGreetingUserName(name) }
    }

    fun setGreetingAsDefaultFirst(asFirst: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGreetingAsDefaultFirst(asFirst) }
    }

    fun setShowTimeInAtAGlance(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowTimeInAtAGlance(show) }
    }

    fun refreshWeather(force: Boolean = true) {
        viewModelScope.launch {
            weatherRepository.refreshWeatherIfNeeded(uiState.value.settings, force = force)
        }
    }

    fun saveManualCityAndFetch(city: String, onResult: ((Result<WeatherGlanceState>) -> Unit)? = null) {
        viewModelScope.launch {
            val result = weatherRepository.saveManualCityAndFetch(city)
            onResult?.invoke(result)
        }
    }

    fun clearManualCityAndFetchAuto() {
        viewModelScope.launch {
            preferencesDataStore.clearWeatherManualCity()
            val updated = preferencesDataStore.settings.first()
            weatherRepository.refreshWeatherIfNeeded(updated, force = true)
        }
    }

    fun setGlanceMusicEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceMusicEnabled(enabled) }
    }

    fun setGlanceDeliveryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceDeliveryEnabled(enabled) }
    }

    fun setDeliverySwiggyEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDeliverySwiggyEnabled(enabled) }
    }

    fun setDeliveryZomatoEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDeliveryZomatoEnabled(enabled) }
    }

    fun setDeliveryBlinkitEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDeliveryBlinkitEnabled(enabled) }
    }

    fun setDeliveryZeptoEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDeliveryZeptoEnabled(enabled) }
    }

    fun setDeliveryUberEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDeliveryUberEnabled(enabled) }
    }

    fun setGlanceMapsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceMapsEnabled(enabled) }
    }

    fun setGlanceTorchEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceTorchEnabled(enabled) }
    }

    fun turnOffTorchOrDemo() {
        if (GlanceLiveBridge.isTorchOn.value) {
            torchMonitor.turnOffTorch()
        } else {
            GlanceLiveBridge.turnOffDemoTorch()
        }
    }

    fun setGlanceCalendarEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setGlanceCalendarEnabled(enabled)
            if (enabled) {
                calendarMonitor.refreshNextEvent(uiState.value.settings.calendarLookaheadHours)
            }
        }
    }

    fun setCalendarLookaheadHours(hours: Int) {
        viewModelScope.launch {
            preferencesDataStore.setCalendarLookaheadHours(hours)
            calendarMonitor.refreshNextEvent(hours)
        }
    }

    fun refreshCalendarNow() {
        viewModelScope.launch {
            calendarMonitor.refreshNextEvent(uiState.value.settings.calendarLookaheadHours)
        }
    }

    fun setGlanceAlarmEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setGlanceAlarmEnabled(enabled)
            if (enabled) {
                alarmMonitor.refresh(uiState.value.settings.alarmShowWindowHours)
            }
        }
    }

    fun setAlarmShowWindowHours(hours: Int) {
        viewModelScope.launch {
            preferencesDataStore.setAlarmShowWindowHours(hours)
            alarmMonitor.refresh(hours)
        }
    }

    fun setGlanceBatteryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setGlanceBatteryEnabled(enabled) }
    }

    fun setLowBatteryThreshold(percent: Int) {
        viewModelScope.launch { preferencesDataStore.setLowBatteryThreshold(percent) }
    }

    fun setShowChargingCard(show: Boolean) {
        viewModelScope.launch { preferencesDataStore.setShowChargingCard(show) }
    }

    // Milestone 5: JSON Backup & Restore
    fun exportBackup(uri: android.net.Uri, onComplete: (Result<Long>) -> Unit) {
        viewModelScope.launch {
            onComplete(backupManager.exportToUri(uri))
        }
    }

    fun validateBackup(uri: android.net.Uri, onResult: (BackupValidationResult) -> Unit) {
        viewModelScope.launch {
            onResult(backupManager.readAndValidate(uri))
        }
    }

    fun applyBackup(backup: ParsedBackup, onComplete: (Result<BackupRestoreResult>) -> Unit) {
        viewModelScope.launch {
            val res = workspaceMutex.withLock {
                backupManager.applyBackup(backup)
            }
            onComplete(res)
        }
    }

    // Milestone 3: Hydration Tracker
    fun setHydrationEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHydrationEnabled(enabled) }
    }

    fun setHydrationDailyGoalMl(goalMl: Int) {
        viewModelScope.launch { preferencesDataStore.setHydrationDailyGoalMl(goalMl) }
    }

    fun setHydrationGlassSizeMl(sizeMl: Int) {
        viewModelScope.launch { preferencesDataStore.setHydrationGlassSizeMl(sizeMl) }
    }

    fun setHydrationIntervalMinutes(minutes: Int) {
        viewModelScope.launch { preferencesDataStore.setHydrationIntervalMinutes(minutes) }
    }

    fun setHydrationStartHour(hour: Int) {
        viewModelScope.launch { preferencesDataStore.setHydrationStartHour(hour) }
    }

    fun setHydrationEndHour(hour: Int) {
        viewModelScope.launch { preferencesDataStore.setHydrationEndHour(hour) }
    }

    fun setHydrationAlwaysShowCard(alwaysShow: Boolean) {
        viewModelScope.launch { preferencesDataStore.setHydrationAlwaysShowCard(alwaysShow) }
    }

    fun logHydrationGlass() {
        viewModelScope.launch {
            hydrationManager.logGlass()
            GlanceLiveBridge.updateDemoState { it.copy(demoHydrationSnoozed = false) }
        }
    }

    fun snoozeHydration15Min() {
        viewModelScope.launch {
            if (GlanceLiveBridge.demoState.value.demoHydrationDue) {
                GlanceLiveBridge.snoozeDemoHydration()
            } else {
                hydrationManager.snooze15Min()
            }
        }
    }

    fun resetHydrationToday() {
        viewModelScope.launch {
            hydrationManager.resetToday()
            GlanceLiveBridge.updateDemoState { it.copy(demoHydrationSnoozed = false) }
        }
    }

    fun undoHydrationGlass() {
        viewModelScope.launch {
            hydrationManager.undoGlass()
        }
    }

    private fun computeSuggestedApps(
        allApps: List<AppInfo>,
        launchStats: Map<String, AppLaunchStat>,
        dockApps: List<AppInfo>,
        limit: Int
    ): List<AppInfo> {
        if (allApps.isEmpty()) return emptyList()

        val selected = LinkedHashMap<String, AppInfo>()

        val rankedByUsage = allApps
            .mapNotNull { app ->
                val stat = launchStats[app.statsKey] ?: return@mapNotNull null
                if (stat.count <= 0) return@mapNotNull null
                app to stat
            }
            .sortedWith(
                compareByDescending<Pair<AppInfo, AppLaunchStat>> { it.second.count }
                    .thenByDescending { it.second.lastLaunchedAtMs }
            )

        for ((app, _) in rankedByUsage) {
            if (selected.size >= limit) break
            selected[app.componentKey] = app
        }

        if (selected.size < limit) {
            for (app in dockApps) {
                if (selected.size >= limit) break
                if (app.componentKey !in selected) {
                    selected[app.componentKey] = app
                }
            }
        }
        if (selected.size < limit) {
            for (app in allApps) {
                if (selected.size >= limit) break
                if (app.componentKey !in selected) {
                    selected[app.componentKey] = app
                }
            }
        }

        return selected.values.toList()
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(LauncherViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return LauncherViewModel(
                        appRepository = appContainer.appRepository,
                        preferencesDataStore = appContainer.preferencesDataStore,
                        workspaceItemDao = appContainer.workspaceItemDao,
                        weatherRepository = appContainer.weatherRepository,
                        torchMonitor = appContainer.torchMonitor,
                        calendarMonitor = appContainer.calendarMonitor,
                        alarmMonitor = appContainer.alarmMonitor,
                        batteryMonitor = appContainer.batteryMonitor,
                        hydrationManager = appContainer.hydrationManager,
                        widgetHostManager = appContainer.widgetHostManager,
                        backupManager = appContainer.backupManager,
                        shortcutSearchCache = appContainer.shortcutSearchCache,
                        universalSearchProvider = appContainer.universalSearchProvider
                    ) as T
                }
            }
    }
}
