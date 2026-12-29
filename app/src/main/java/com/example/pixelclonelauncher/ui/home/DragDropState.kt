package com.example.pixelclonelauncher.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import kotlin.math.abs

enum class DragSource {
    WORKSPACE,
    DOCK,
    FOLDER,
    DRAWER
}

enum class ActiveDragLayer {
    HOME,
    DRAWER,
    FOLDER,
    BLOCKED
}

sealed interface DropTarget {
    data object Remove : DropTarget
    data class DockSlot(val slotIndex: Int, val pageIndex: Int = 0) : DropTarget
    data class WorkspaceCell(val page: Int, val cellX: Int, val cellY: Int) : DropTarget
    data class MergeIntoItem(
        val page: Int,
        val cellX: Int,
        val cellY: Int,
        val targetItemId: Int
    ) : DropTarget
}

/**
 * Live metadata supplied by a registered draggable tile in Workspace, Dock, Folder, or App Drawer.
 */
@Immutable
data class DraggableItemInfo(
    val source: DragSource,
    val item: WorkspaceItemEntity? = null,
    val drawerApp: AppInfo? = null,
    val displayApp: AppInfo? = null,
    val folderChildApps: List<AppInfo> = emptyList(),
    val label: String = "",
    val pageIndex: Int = 0
)

/**
 * Snapshot of the currently long-pressed icon (Home, Dock, Folder, or App Drawer) and its
 * exact root bounds for anchoring [AppContextPopup].
 */
@Immutable
data class LongPressContext(
    val source: DragSource,
    val item: WorkspaceItemEntity? = null,
    val app: AppInfo? = null,
    val anchorBoundsRoot: Rect = Rect.Zero
) {
    val packageName: String? get() = app?.packageName ?: item?.packageName
    val isFolder: Boolean get() = item?.type == ItemType.FOLDER
}

/**
 * Snapshot of the currently long-pressed placed widget and its anchor bounds.
 */
@Immutable
data class WidgetActionContext(
    val item: WorkspaceItemEntity,
    val anchorBoundsRoot: Rect = Rect.Zero
)

/**
 * Active drag-to-move state for a placed workspace widget.
 */
@Immutable
data class ActiveWidgetMove(
    val item: WorkspaceItemEntity,
    val pointerRoot: Offset = Offset.Zero,
    val targetPage: Int = item.pageIndex,
    val targetCol: Int = item.cellX,
    val targetRow: Int = item.cellY,
    val isValidTarget: Boolean = true,
    val isOverRemove: Boolean = false
)

/**
 * Result of hit-testing a registered source tile in root coordinates.
 */
@Immutable
data class HitTestResult(
    val info: DraggableItemInfo,
    val boundsRoot: Rect
)

/**
 * Minimal, dead-simple active drag state owned by the single root Box drag layer.
 * Zero Animatables, zero settling state, zero coordinate transforms.
 */
@Immutable
data class ActiveDrag(
    val source: DragSource,
    val item: WorkspaceItemEntity? = null,
    val drawerApp: AppInfo? = null,
    val displayApp: AppInfo? = null,
    val folderChildApps: List<AppInfo> = emptyList(),
    val label: String = "",
    val pointerRoot: Offset = Offset.Zero
) {
    val itemId: Int? get() = item?.id
    val pointerX: Float get() = pointerRoot.x
    val pointerY: Float get() = pointerRoot.y
}

private class RegisteredDragEntry(
    var boundsRoot: Rect,
    var infoProvider: () -> DraggableItemInfo
)

/**
 * Lightweight root-level drag controller & hit-test registry.
 *
 * Child tiles NEVER attach drag gesture detectors. They only report their live `boundsInRoot()`
 * into this registry and handle simple `clickable` taps. A single root `pointerInput(Unit)` loop
 * in `MainActivity.kt` drives long-press menus, drag activation, hit-testing, and drop commits.
 */
@Stable
class LauncherDragController {

    // Hoisted interactive overlays (shared across Workspace, Dock, Folder, and Drawer)
    var longPressContext by mutableStateOf<LongPressContext?>(null)
    val longPressedItem: WorkspaceItemEntity?
        get() = longPressContext?.item
    var customizeItem by mutableStateOf<WorkspaceItemEntity?>(null)
    var openFolderId by mutableStateOf<Int?>(null)

    // Milestone 4A: Widget action menu, resize mode, and move mode state
    var widgetActionContext by mutableStateOf<WidgetActionContext?>(null)
    var resizingWidgetId by mutableStateOf<Int?>(null)
    var activeWidgetMove by mutableStateOf<ActiveWidgetMove?>(null)
    var widgetCellWidthDp by mutableFloatStateOf(76f)
    var widgetCellHeightDp by mutableFloatStateOf(92f)

    // Current HorizontalPager page & grid geometry
    var currentWorkspacePage by mutableIntStateOf(0)
    var activeScrollTargetPage by mutableStateOf<Int?>(null)
    var swipeableDockPagesEnabled by mutableStateOf(false)
    var currentDockPage by mutableIntStateOf(0)
    var activeDockScrollTargetPage by mutableStateOf<Int?>(null)
    var dockPageCount by mutableIntStateOf(2)
    var dockSlotCount by mutableIntStateOf(5)
    var gridColumns by mutableIntStateOf(4)
    var gridRows by mutableIntStateOf(5)

    // Active drag state — synchronous 1:1 root coordinates, cleared immediately on lift/cancel
    var activeDrag by mutableStateOf<ActiveDrag?>(null)
        private set
    var hoveredTarget by mutableStateOf<DropTarget?>(null)
        private set

    val isDragging: Boolean
        get() = activeDrag != null

    val isDrawerDragActive: Boolean
        get() = activeDrag?.source == DragSource.DRAWER

    val isFolderDragActive: Boolean
        get() = activeDrag?.source == DragSource.FOLDER

    // Lightweight hit-test registry for draggable source items (boundsInRoot)
    private val sourceItems = LinkedHashMap<String, RegisteredDragEntry>()
    private val pendingBounds = HashMap<String, Rect>()

    // Drop zone registries (boundsInRoot)
    var removeBoundsRoot: Rect? = null
    var drawerGridBoundsRoot: Rect? = null
    private var dockRowBoundsRoot: Rect? = null
    private val dockSlotBoundsByPage = mutableMapOf<Int, MutableMap<Int, Rect>>()
    private val pageGridBoundsRoot = mutableMapOf<Int, Rect>()
    private val pageOccupants = mutableMapOf<Int, Map<Pair<Int, Int>, Int>>()
    private val pageWidgetIds = mutableMapOf<Int, Set<Int>>()

    fun registerItem(key: String, bounds: Rect, infoProvider: () -> DraggableItemInfo) {
        val resolvedBounds = if (bounds != Rect.Zero) bounds else (pendingBounds.remove(key) ?: Rect.Zero)
        val existing = sourceItems[key]
        if (existing != null) {
            existing.boundsRoot = resolvedBounds
            existing.infoProvider = infoProvider
        } else {
            sourceItems[key] = RegisteredDragEntry(resolvedBounds, infoProvider)
        }
    }

    fun updateItemBounds(key: String, bounds: Rect) {
        val existing = sourceItems[key]
        if (existing != null) {
            existing.boundsRoot = bounds
        } else {
            pendingBounds[key] = bounds
        }
    }

    fun unregisterItem(key: String) {
        sourceItems.remove(key)
        pendingBounds.remove(key)
    }

    /**
     * Finds the registered draggable item and its live `boundsInRoot()` under [pointRoot]
     * strictly inside [activeLayer].
     */
    fun hitTestSourceItem(pointRoot: Offset, activeLayer: ActiveDragLayer): HitTestResult? {
        if (activeLayer == ActiveDragLayer.BLOCKED) return null

        // When Drawer is open, ignore items scrolled outside the visible grid viewport (e.g. under search bar).
        if (activeLayer == ActiveDragLayer.DRAWER) {
            val drawerBounds = drawerGridBoundsRoot
            if (drawerBounds != null && !drawerBounds.contains(pointRoot)) {
                return null
            }
        }

        // Iterate in reverse registration order so later-drawn overlays win ties.
        val entries = sourceItems.values.toList()
        for (i in entries.indices.reversed()) {
            val entry = entries[i]
            val bounds = entry.boundsRoot
            if (bounds.isEmpty || !bounds.contains(pointRoot)) continue

            val info = entry.infoProvider()
            val matchesLayer = when (activeLayer) {
                ActiveDragLayer.BLOCKED -> false
                ActiveDragLayer.FOLDER -> info.source == DragSource.FOLDER
                ActiveDragLayer.DRAWER -> info.source == DragSource.DRAWER
                ActiveDragLayer.HOME -> when (info.source) {
                    DragSource.WORKSPACE -> info.pageIndex == currentWorkspacePage
                    DragSource.DOCK -> if (swipeableDockPagesEnabled) info.pageIndex == currentDockPage else true
                    DragSource.FOLDER, DragSource.DRAWER -> false
                }
            }
            if (matchesLayer) return HitTestResult(info = info, boundsRoot = bounds)
        }
        return null
    }

    fun registerDockRowBounds(bounds: Rect) {
        dockRowBoundsRoot = bounds
    }

    fun getDockBoundsRoot(): Rect? = dockRowBoundsRoot

    fun isPointOverDock(pointRoot: Offset, verticalDockTolerancePx: Float = 56f): Boolean {
        val rowBounds = dockRowBoundsRoot ?: return false
        val expanded = Rect(
            left = rowBounds.left - 16f,
            top = rowBounds.top - verticalDockTolerancePx,
            right = rowBounds.right + 16f,
            bottom = rowBounds.bottom + verticalDockTolerancePx
        )
        return expanded.contains(pointRoot)
    }

    fun clearDockRowBounds() {
        dockRowBoundsRoot = null
    }

    fun registerDockSlotBounds(slotIndex: Int, bounds: Rect, pageIndex: Int = 0) {
        val pageMap = dockSlotBoundsByPage.getOrPut(pageIndex) { mutableMapOf() }
        pageMap[slotIndex] = bounds
    }

    fun clearDockSlotsFrom(startIndex: Int) {
        dockSlotBoundsByPage.values.forEach { pageMap ->
            pageMap.keys.removeAll { it >= startIndex }
        }
    }

    fun clearAllDockBounds() {
        dockRowBoundsRoot = null
        dockSlotBoundsByPage.clear()
    }

    fun registerPageGridBounds(page: Int, bounds: Rect) {
        pageGridBoundsRoot[page] = bounds
        if (isDragging && page == currentWorkspacePage) {
            refreshHoveredTarget()
        }
    }

    fun clearPageGridBounds(page: Int) {
        pageGridBoundsRoot.remove(page)
    }

    fun updatePageOccupants(
        page: Int,
        occupants: Map<Pair<Int, Int>, Int>,
        widgetIds: Set<Int> = emptySet()
    ) {
        pageOccupants[page] = occupants
        pageWidgetIds[page] = widgetIds
    }

    fun clearPageOccupants(page: Int) {
        pageOccupants.remove(page)
        pageWidgetIds.remove(page)
    }

    fun getPageGridBounds(page: Int): Rect? = pageGridBoundsRoot[page]

    /**
     * Computes the snapped `(col, row)` top-left anchor for moving a `[spanX × spanY]` widget
     * so the pointer tracks the widget center naturally inside the grid.
     */
    fun computeWidgetDropCell(
        pointRoot: Offset,
        page: Int,
        spanX: Int,
        spanY: Int
    ): Pair<Int, Int>? {
        val gridBounds = pageGridBoundsRoot[page] ?: return null
        if (gridBounds.width <= 0f || gridBounds.height <= 0f) return null
        if (!gridBounds.contains(pointRoot)) return null

        val cols = gridColumns.coerceAtLeast(1)
        val rows = gridRows.coerceAtLeast(1)
        val w = spanX.coerceIn(1, cols)
        val h = spanY.coerceIn(1, rows)
        val cellWidth = gridBounds.width / cols
        val cellHeight = gridBounds.height / rows

        val pointerColFloat = (pointRoot.x - gridBounds.left) / cellWidth
        val pointerRowFloat = (pointRoot.y - gridBounds.top) / cellHeight

        val targetCol = (pointerColFloat - w / 2f + 0.5f).toInt().coerceIn(0, cols - w)
        val targetRow = (pointerRowFloat - h / 2f + 0.5f).toInt().coerceIn(0, rows - h)
        return targetCol to targetRow
    }

    fun beginActiveDrag(info: DraggableItemInfo, pointerRoot: Offset) {
        longPressContext = null
        activeDrag = ActiveDrag(
            source = info.source,
            item = info.item,
            drawerApp = info.drawerApp,
            displayApp = info.displayApp,
            folderChildApps = info.folderChildApps,
            label = info.label,
            pointerRoot = pointerRoot
        )
        hoveredTarget = hitTestDropTarget(pointerRoot)
    }

    fun updateDragPointer(pointerRoot: Offset) {
        val current = activeDrag ?: return
        activeDrag = current.copy(pointerRoot = pointerRoot)
        hoveredTarget = hitTestDropTarget(pointerRoot)
    }

    fun refreshHoveredTarget() {
        val current = activeDrag ?: return
        hoveredTarget = hitTestDropTarget(current.pointerRoot)
    }

    fun clearDrag() {
        activeDrag = null
        hoveredTarget = null
    }

    fun dismissOverlays() {
        longPressContext = null
        customizeItem = null
        openFolderId = null
        widgetActionContext = null
        resizingWidgetId = null
        activeWidgetMove = null
    }

    /**
     * Strict hit-test priority:
     * 1) Top Remove pill FIRST (when dragging existing workspace/dock/folder items)
     * 2) DockBar slots (0 until dockSlotCount, including empty slots) SECOND
     * 3) Active WorkspaceGrid page cell (currentWorkspacePage, cellX, cellY) from boundsInRoot() THIRD
     */
    fun hitTestDropTarget(pointRoot: Offset, verticalDockTolerancePx: Float = 56f): DropTarget? {
        val current = activeDrag ?: return null
        val draggedItem = current.item
        val isDraggingFolder = draggedItem?.type == ItemType.FOLDER

        // 1. Top Remove pill FIRST
        if (current.source != DragSource.DRAWER) {
            removeBoundsRoot?.let { bounds ->
                if (bounds.inflate(28f).contains(pointRoot)) {
                    return DropTarget.Remove
                }
            }
        }

        // 2. DockBar slots (0 until dockSlotCount, including empty slots) SECOND
        val targetDockPage = if (swipeableDockPagesEnabled) {
            (activeDockScrollTargetPage ?: currentDockPage).coerceIn(0, (dockPageCount - 1).coerceAtLeast(0))
        } else {
            0
        }
        val slotMap = dockSlotBoundsByPage[targetDockPage] ?: dockSlotBoundsByPage[0]
        if (slotMap != null) {
            for (slotIndex in 0 until dockSlotCount) {
                val bounds = slotMap[slotIndex] ?: continue
                val expanded = Rect(
                    left = bounds.left,
                    top = bounds.top - verticalDockTolerancePx,
                    right = bounds.right,
                    bottom = bounds.bottom + verticalDockTolerancePx
                )
                if (expanded.contains(pointRoot)) {
                    return DropTarget.DockSlot(slotIndex = slotIndex, pageIndex = targetDockPage)
                }
            }
        }
        dockRowBoundsRoot?.let { rowBounds ->
            val expandedRow = Rect(
                left = rowBounds.left - 16f,
                top = rowBounds.top - verticalDockTolerancePx,
                right = rowBounds.right + 16f,
                bottom = rowBounds.bottom + verticalDockTolerancePx
            )
            if (expandedRow.contains(pointRoot) && dockSlotCount > 0) {
                var closestSlot: Int? = null
                var bestDist = Float.MAX_VALUE
                if (slotMap != null) {
                    for (slotIndex in 0 until dockSlotCount) {
                        val b = slotMap[slotIndex] ?: continue
                        val dist = abs(pointRoot.x - b.center.x)
                        if (dist < bestDist) {
                            bestDist = dist
                            closestSlot = slotIndex
                        }
                    }
                }
                if (closestSlot == null && rowBounds.width > 0f) {
                    val fraction = ((pointRoot.x - rowBounds.left) / rowBounds.width).coerceIn(0f, 0.999f)
                    closestSlot = (fraction * dockSlotCount).toInt().coerceIn(0, dockSlotCount - 1)
                }
                if (closestSlot != null) {
                    return DropTarget.DockSlot(slotIndex = closestSlot, pageIndex = targetDockPage)
                }
            }
        }

        // 3. Active WorkspaceGrid page cell calculated directly from settled/target page boundsInRoot() THIRD
        val activePage = activeScrollTargetPage ?: currentWorkspacePage
        val gridBounds = pageGridBoundsRoot[activePage] ?: return null
        if (gridBounds.width <= 0f || gridBounds.height <= 0f) return null
        if (!gridBounds.contains(pointRoot)) return null

        val cols = gridColumns.coerceAtLeast(1)
        val rows = gridRows.coerceAtLeast(1)
        val cellWidth = gridBounds.width / cols
        val cellHeight = gridBounds.height / rows

        val cellX = ((pointRoot.x - gridBounds.left) / cellWidth).toInt().coerceIn(0, cols - 1)
        val cellY = ((pointRoot.y - gridBounds.top) / cellHeight).toInt().coerceIn(0, rows - 1)

        val occupantId = pageOccupants[activePage]?.get(cellX to cellY)
        val isEmptyOrSelf = occupantId == null || occupantId == draggedItem?.id
        if (isEmptyOrSelf) {
            return DropTarget.WorkspaceCell(page = activePage, cellX = cellX, cellY = cellY)
        }

        // NEVER drop or merge an icon/folder onto any cell occupied by a widget.
        if (pageWidgetIds[activePage]?.contains(occupantId) == true) {
            return null
        }

        if (isDraggingFolder) {
            return DropTarget.WorkspaceCell(page = activePage, cellX = cellX, cellY = cellY)
        }

        // Prevent dropping a folder child onto its own parent folder cell
        if (draggedItem?.folderId != null && draggedItem.folderId == occupantId.toString()) {
            return null
        }

        // Require pointer inside the inner 60% of an occupied cell for folder creation/merge
        val cellLeft = gridBounds.left + cellX * cellWidth
        val cellTop = gridBounds.top + cellY * cellHeight
        val cellRect = Rect(
            left = cellLeft,
            top = cellTop,
            right = cellLeft + cellWidth,
            bottom = cellTop + cellHeight
        )
        return if (inner60PercentRect(cellRect).contains(pointRoot)) {
            DropTarget.MergeIntoItem(
                page = activePage,
                cellX = cellX,
                cellY = cellY,
                targetItemId = occupantId
            )
        } else {
            null
        }
    }

    private fun inner60PercentRect(bounds: Rect): Rect {
        val insetX = bounds.width * 0.20f
        val insetY = bounds.height * 0.20f
        return Rect(
            left = bounds.left + insetX,
            top = bounds.top + insetY,
            right = bounds.right - insetX,
            bottom = bounds.bottom - insetY
        )
    }

    fun isDockSlotHovered(slotIndex: Int, pageIndex: Int = 0): Boolean {
        val target = hoveredTarget
        return isDragging &&
            target is DropTarget.DockSlot &&
            target.slotIndex == slotIndex &&
            (!swipeableDockPagesEnabled || target.pageIndex == pageIndex)
    }

    fun isRemoveHovered(): Boolean = isDragging && hoveredTarget is DropTarget.Remove
}

/**
 * Registers a composable tile's live `boundsInRoot()` and up-to-date metadata into
 * [dragController]'s hit-test registry, automatically unregistering on dispose.
 */
@Composable
fun Modifier.registerDragItem(
    dragController: LauncherDragController,
    key: String,
    infoProvider: () -> DraggableItemInfo
): Modifier {
    val latestInfoProvider by rememberUpdatedState(infoProvider)
    val latestBounds = remember(key) { mutableStateOf(Rect.Zero) }

    DisposableEffect(dragController, key) {
        dragController.registerItem(
            key = key,
            bounds = latestBounds.value,
            infoProvider = { latestInfoProvider() }
        )
        onDispose {
            dragController.unregisterItem(key)
        }
    }

    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            val bounds = coords.boundsInRoot()
            latestBounds.value = bounds
            dragController.updateItemBounds(key, bounds)
        }
    }
}

@Composable
fun rememberLauncherDragController(): LauncherDragController =
    remember { LauncherDragController() }
