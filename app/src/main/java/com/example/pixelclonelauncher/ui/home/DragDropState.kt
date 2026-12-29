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
import kotlin.math.hypot

enum class DragSource {
    WORKSPACE,
    DOCK,
    FOLDER,
    DRAWER
}

enum class ActiveDragLayer {
    HOME,
    DRAWER,
    DRAWER_FOLDER,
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
    val pageIndex: Int = 0,
    val isDrawerFolderItem: Boolean = false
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
 * Active drag state owned by the single root Box drag layer.
 * Metadata stays immutable during drag; live coordinates live in [LauncherDragController].
 */
@Immutable
data class ActiveDrag(
    val source: DragSource,
    val item: WorkspaceItemEntity? = null,
    val drawerApp: AppInfo? = null,
    val displayApp: AppInfo? = null,
    val folderChildApps: List<AppInfo> = emptyList(),
    val label: String = "",
    val pointerRoot: Offset = Offset.Zero,
    val sourceBoundsRoot: Rect = Rect.Zero
) {
    val itemId: Int? get() = item?.id
    val pointerX: Float get() = pointerRoot.x
    val pointerY: Float get() = pointerRoot.y
    val appComponentKey: String? get() = (drawerApp ?: displayApp)?.componentKey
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
    var pendingDropPage by mutableStateOf<Int?>(null)
    var swipeableDockPagesEnabled by mutableStateOf(false)
    var currentDockPage by mutableIntStateOf(0)
    var activeDockScrollTargetPage by mutableStateOf<Int?>(null)
    var dockPageCount by mutableIntStateOf(2)
    var dockSlotCount by mutableIntStateOf(5)
    var gridColumns by mutableIntStateOf(4)
    var gridRows by mutableIntStateOf(5)

    // Active drag state — metadata stays stable for the entire drag so consumers do NOT
    // recompose on every touch sample. Live pointer coordinates live in `dragPointerRoot`
    // and are read strictly inside graphicsLayer/layout/derivedStateOf.
    var activeDrag by mutableStateOf<ActiveDrag?>(null)
        private set
    var dragPointerRoot by mutableStateOf(Offset.Zero)
        private set
    var dragGrabOffset by mutableStateOf(Offset.Zero)
        private set
    var dragLiftOffsetYPx by mutableFloatStateOf(0f)
        private set
    var hoveredTarget by mutableStateOf<DropTarget?>(null)
        private set

    // Post-release settle phase: keeps the floating ghost visible and destination tile hidden
    // until the ghost springs cleanly into place (or shrinks/fades into × Remove).
    var isSettling by mutableStateOf(false)
        private set
    var settlingItemId by mutableStateOf<Int?>(null)
        private set
    var settlingTarget by mutableStateOf<DropTarget?>(null)
        private set
    var settlingDrawerAppKey by mutableStateOf<String?>(null)
        private set
    var isSettlingRemove by mutableStateOf(false)
        private set

    /**
     * Exact visual center of the floating drag ghost in root window coordinates.
     * Single source of truth shared between ghost rendering and drop-target hit-testing.
     */
    val ghostCenterRoot: Offset
        get() = Offset(
            x = dragPointerRoot.x + dragGrabOffset.x,
            y = dragPointerRoot.y + dragGrabOffset.y + dragLiftOffsetYPx
        )

    /** True only while the user's finger is actively dragging (false during settle fade-out). */
    val isDragging: Boolean
        get() = activeDrag != null && !isSettling

    /** True during active drag OR the brief post-release settle animation. */
    val isDragOrSettling: Boolean
        get() = activeDrag != null || isSettling

    val isDrawerDragActive: Boolean
        get() = isDragging && activeDrag?.source == DragSource.DRAWER

    val isFolderDragActive: Boolean
        get() = isDragging && activeDrag?.source == DragSource.FOLDER

    // Lightweight hit-test registry for draggable source items (boundsInRoot)
    private val sourceItems = LinkedHashMap<String, RegisteredDragEntry>()
    private val pendingBounds = HashMap<String, Rect>()

    // Drop zone registries (boundsInRoot)
    var removeBoundsRoot: Rect? = null
    var drawerGridBoundsRoot: Rect? = null
    private var dockRowBoundsRoot: Rect? = null
    private val dockSlotBoundsByPage = mutableMapOf<Int, MutableMap<Int, Rect>>()
    private var workspaceViewportBoundsRoot: Rect? = null
    private val pageGridBoundsRoot = mutableMapOf<Int, Rect>()
    private val settledPageGridBounds = mutableMapOf<Int, Rect>()
    private var settledGridHorizontalBounds: Pair<Float, Float>? = null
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
        // Drawer-folder popup tiles float above the drawer grid, so do not clip them to drawerGridBoundsRoot.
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
                ActiveDragLayer.DRAWER_FOLDER -> info.source == DragSource.DRAWER && info.isDrawerFolderItem
                ActiveDragLayer.DRAWER -> info.source == DragSource.DRAWER && !info.isDrawerFolderItem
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

    fun registerWorkspaceViewportBounds(bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) {
            workspaceViewportBoundsRoot = bounds
        }
    }

    fun registerPageGridBounds(page: Int, bounds: Rect, isSettled: Boolean = true) {
        pageGridBoundsRoot[page] = bounds
        if (isSettled && bounds.width > 0f && bounds.height > 0f) {
            settledPageGridBounds[page] = bounds
            settledGridHorizontalBounds = bounds.left to bounds.right
        }
        if (isDragging && page == (activeScrollTargetPage ?: currentWorkspacePage)) {
            refreshHoveredTarget()
        }
    }

    fun clearPageGridBounds(page: Int) {
        pageGridBoundsRoot.remove(page)
        settledPageGridBounds.remove(page)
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

    /**
     * Resolves settled grid bounds for [page] so:
     * - Horizontal bounds (left..right) never slide sideways during HorizontalPager transitions.
     * - Vertical bounds (top..bottom) remain specific to [page], preventing Page 0's At a Glance
     *   header offset from truncating or shifting Page 1+'s taller grid.
     */
    private fun resolveActiveGridBounds(page: Int): Rect? {
        val pageRect = settledPageGridBounds[page]?.takeIf { it.width > 0f && it.height > 0f }
            ?: pageGridBoundsRoot[page]?.takeIf { it.width > 0f && it.height > 0f }
        val horiz = settledGridHorizontalBounds
            ?: pageRect?.let { it.left to it.right }
            ?: workspaceViewportBoundsRoot?.let { it.left to it.right }
            ?: return null

        val vertSource = pageRect
            ?: workspaceViewportBoundsRoot?.takeIf { it.height > 0f }
            ?: settledPageGridBounds.values.firstOrNull { it.height > 0f }
            ?: return null

        return Rect(
            left = horiz.first,
            top = vertSource.top,
            right = horiz.second,
            bottom = vertSource.bottom
        )
    }

    fun getPageGridBounds(page: Int): Rect? = resolveActiveGridBounds(page)

    /**
     * Returns the exact root-window icon center for a workspace cell `(cellX, cellY)` on [page],
     * matching `AppIconTile` (`Alignment.TopCenter` + [iconTopPaddingPx]) or `FolderIcon`.
     */
    fun getWorkspaceCellIconCenter(
        page: Int,
        cellX: Int,
        cellY: Int,
        iconSizePx: Float,
        iconTopPaddingPx: Float
    ): Offset? {
        val gridBounds = resolveActiveGridBounds(page) ?: return null
        val cols = gridColumns.coerceAtLeast(1)
        val rows = gridRows.coerceAtLeast(1)
        val cellWidth = gridBounds.width / cols
        val cellHeight = gridBounds.height / rows
        val cx = gridBounds.left + (cellX + 0.5f) * cellWidth
        val cy = (gridBounds.top + cellY * cellHeight + iconTopPaddingPx + iconSizePx / 2f)
            .coerceIn(gridBounds.top, gridBounds.bottom)
        return Offset(cx, cy)
    }

    /**
     * Returns the exact root-window icon center for a dock slot `(slotIndex, pageIndex)`.
     */
    fun getDockSlotCenter(slotIndex: Int, pageIndex: Int = 0): Offset? {
        val targetDockPage = if (swipeableDockPagesEnabled) {
            pageIndex.coerceIn(0, (dockPageCount - 1).coerceAtLeast(0))
        } else {
            0
        }
        val slotMap = dockSlotBoundsByPage[targetDockPage] ?: dockSlotBoundsByPage[0]
        slotMap?.get(slotIndex)?.takeIf { !it.isEmpty }?.let { return it.center }

        val rowBounds = dockRowBoundsRoot?.takeIf { it.width > 0f && it.height > 0f } ?: return null
        val slots = dockSlotCount.coerceAtLeast(1)
        val slotW = rowBounds.width / slots
        return Offset(
            x = rowBounds.left + (slotIndex + 0.5f) * slotW,
            y = rowBounds.center.y
        )
    }

    /**
     * Resolves the exact root-window icon center that a settling ghost should glide into.
     * Returns `null` when dropping on `Remove` or canceling an unanchored Drawer drag.
     */
    fun resolveSettleTargetCenter(
        drag: ActiveDrag,
        target: DropTarget?,
        iconSizePx: Float,
        folderSizePx: Float,
        appTopPaddingPx: Float,
        folderTopPaddingPx: Float
    ): Offset? {
        val isFolder = drag.item?.type == ItemType.FOLDER
        val sizePx = if (isFolder) folderSizePx else iconSizePx
        val topPadPx = if (isFolder) folderTopPaddingPx else appTopPaddingPx

        return when (target) {
            DropTarget.Remove -> null
            is DropTarget.DockSlot -> getDockSlotCenter(target.slotIndex, target.pageIndex)
            is DropTarget.WorkspaceCell -> getWorkspaceCellIconCenter(
                page = target.page,
                cellX = target.cellX,
                cellY = target.cellY,
                iconSizePx = sizePx,
                iconTopPaddingPx = topPadPx
            )
            is DropTarget.MergeIntoItem -> getWorkspaceCellIconCenter(
                page = target.page,
                cellX = target.cellX,
                cellY = target.cellY,
                iconSizePx = sizePx,
                iconTopPaddingPx = topPadPx
            )
            null -> {
                val srcItem = drag.item
                when (drag.source) {
                    DragSource.WORKSPACE -> if (srcItem != null && srcItem.folderId == null) {
                        getWorkspaceCellIconCenter(
                            page = srcItem.pageIndex,
                            cellX = srcItem.cellX,
                            cellY = srcItem.cellY,
                            iconSizePx = sizePx,
                            iconTopPaddingPx = topPadPx
                        )
                    } else {
                        drag.sourceBoundsRoot.takeIf { !it.isEmpty }?.let { b ->
                            Offset(b.center.x, (b.top + topPadPx + sizePx / 2f).coerceAtMost(b.bottom))
                        }
                    }
                    DragSource.DOCK -> if (srcItem != null && srcItem.folderId == null) {
                        getDockSlotCenter(srcItem.cellX, srcItem.pageIndex)
                    } else {
                        drag.sourceBoundsRoot.takeIf { !it.isEmpty }?.center
                    }
                    DragSource.FOLDER, DragSource.DRAWER -> null
                }
            }
        }
    }

    /**
     * Returns true when [item] should stay hidden (`alpha = 0f`) while being actively dragged
     * or while the floating ghost is settling into its tile.
     */
    fun isItemHiddenForDragOrSettle(item: WorkspaceItemEntity): Boolean {
        val current = activeDrag ?: return false
        if (current.itemId != null) {
            return current.itemId == item.id
        }
        // Newly added item dragged from App Drawer has no Room ID yet; match by destination & app key.
        if (isSettling && !isSettlingRemove) {
            val key = settlingDrawerAppKey ?: return false
            val itemKey = if (!item.packageName.isNullOrBlank() && !item.activityName.isNullOrBlank()) {
                "${item.packageName}::${item.activityName}"
            } else {
                null
            }
            if (itemKey != key) return false
            return when (val target = settlingTarget) {
                is DropTarget.WorkspaceCell ->
                    item.pageIndex == target.page &&
                        item.cellX == target.cellX &&
                        item.cellY == target.cellY
                is DropTarget.DockSlot ->
                    item.pageIndex == target.pageIndex &&
                        item.cellX == target.slotIndex
                else -> false
            }
        }
        return false
    }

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
        val gridBounds = resolveActiveGridBounds(page) ?: return null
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

    fun beginActiveDrag(
        info: DraggableItemInfo,
        pointerRoot: Offset,
        grabOffset: Offset = Offset.Zero,
        sourceBoundsRoot: Rect = Rect.Zero
    ) {
        cancelSettleImmediately()
        longPressContext = null
        dragPointerRoot = pointerRoot
        dragGrabOffset = grabOffset
        dragLiftOffsetYPx = 0f
        activeDrag = ActiveDrag(
            source = info.source,
            item = info.item,
            drawerApp = info.drawerApp,
            displayApp = info.displayApp,
            folderChildApps = info.folderChildApps,
            label = info.label,
            pointerRoot = pointerRoot,
            sourceBoundsRoot = sourceBoundsRoot
        )
        hoveredTarget = hitTestDropTarget(ghostCenterRoot)
    }

    fun updateDragPointer(pointerRoot: Offset) {
        if (!isDragging) return
        if (dragPointerRoot == pointerRoot) return
        dragPointerRoot = pointerRoot
        val nextTarget = hitTestDropTarget(ghostCenterRoot)
        if (nextTarget != hoveredTarget) {
            hoveredTarget = nextTarget
        }
    }

    fun updateDragLiftOffsetY(liftOffsetYPx: Float) {
        if (dragLiftOffsetYPx == liftOffsetYPx) return
        dragLiftOffsetYPx = liftOffsetYPx
        if (isDragging) {
            val nextTarget = hitTestDropTarget(ghostCenterRoot)
            if (nextTarget != hoveredTarget) {
                hoveredTarget = nextTarget
            }
        }
    }

    fun refreshHoveredTarget() {
        if (!isDragging) return
        val nextTarget = hitTestDropTarget(ghostCenterRoot)
        if (nextTarget != hoveredTarget) {
            hoveredTarget = nextTarget
        }
    }

    fun markPendingDropPage(page: Int) {
        if (page >= 0) {
            pendingDropPage = page
        }
    }

    fun beginSettling(target: DropTarget?, isRemove: Boolean) {
        val current = activeDrag ?: return
        isSettling = true
        isSettlingRemove = isRemove
        settlingTarget = target
        settlingItemId = current.itemId
        settlingDrawerAppKey = if (current.source == DragSource.DRAWER && !isRemove) {
            current.drawerApp?.componentKey
        } else {
            null
        }
        hoveredTarget = null
    }

    fun finishSettling() {
        isSettling = false
        isSettlingRemove = false
        settlingItemId = null
        settlingTarget = null
        settlingDrawerAppKey = null
        activeDrag = null
        hoveredTarget = null
        dragGrabOffset = Offset.Zero
        dragLiftOffsetYPx = 0f
    }

    fun cancelSettleImmediately() {
        if (isSettling || activeDrag != null) {
            finishSettling()
        }
    }

    fun clearDrag() {
        finishSettling()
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

        // 3. Active WorkspaceGrid page cell calculated from settled horizontal bounds and
        //    page-specific vertical bounds. When the ghost's Y is inside the active Workspace
        //    vertical band (below × Remove and above Dock), clamp X into grid horizontal bounds
        //    so edge-zone drags after auto-paging to Page 1 never silently cancel back to Page 0.
        val activePage = activeScrollTargetPage ?: currentWorkspacePage
        val gridBounds = resolveActiveGridBounds(activePage) ?: return null

        val bandTop = if (current.source != DragSource.DRAWER && removeBoundsRoot != null) {
            removeBoundsRoot!!.bottom
        } else {
            minOf(workspaceViewportBoundsRoot?.top ?: gridBounds.top, gridBounds.top)
        }
        val bandBottom = dockRowBoundsRoot?.top
            ?: maxOf(workspaceViewportBoundsRoot?.bottom ?: gridBounds.bottom, gridBounds.bottom)

        if (pointRoot.y < bandTop || pointRoot.y > bandBottom) return null

        val cols = gridColumns.coerceAtLeast(1)
        val rows = gridRows.coerceAtLeast(1)
        val cellWidth = gridBounds.width / cols
        val cellHeight = gridBounds.height / rows

        val clampedX = pointRoot.x.coerceIn(gridBounds.left, gridBounds.right - 0.01f)
        val clampedY = pointRoot.y.coerceIn(gridBounds.top, gridBounds.bottom - 0.01f)

        val cellX = ((clampedX - gridBounds.left) / cellWidth).toInt().coerceIn(0, cols - 1)
        val cellY = ((clampedY - gridBounds.top) / cellHeight).toInt().coerceIn(0, rows - 1)

        val occupantId = pageOccupants[activePage]?.get(cellX to cellY)
        val isEmptyOrSelf = occupantId == null || occupantId == draggedItem?.id
        if (isEmptyOrSelf) {
            return DropTarget.WorkspaceCell(page = activePage, cellX = cellX, cellY = cellY)
        }

        // NEVER drop or merge an icon/folder onto any cell occupied by a widget;
        // fall back smoothly to the nearest empty cell on the active page instead of cancelling.
        if (pageWidgetIds[activePage]?.contains(occupantId) == true) {
            return findNearestEmptyCell(activePage, cellX, cellY, draggedItem?.id, cols, rows)
        }

        if (isDraggingFolder) {
            return DropTarget.WorkspaceCell(page = activePage, cellX = cellX, cellY = cellY)
        }

        // Prevent dropping a folder child onto its own parent folder cell; fall back to nearest empty.
        if (draggedItem?.folderId != null && draggedItem.folderId == occupantId.toString()) {
            return findNearestEmptyCell(activePage, cellX, cellY, draggedItem.id, cols, rows)
        }

        // Require ghost center inside the inner 60% of an occupied cell for folder creation/merge;
        // otherwise fall back cleanly to the nearest empty cell on the current page.
        val cellLeft = gridBounds.left + cellX * cellWidth
        val cellTop = gridBounds.top + cellY * cellHeight
        val cellRect = Rect(
            left = cellLeft,
            top = cellTop,
            right = cellLeft + cellWidth,
            bottom = cellTop + cellHeight
        )
        return if (inner60PercentRect(cellRect).contains(Offset(clampedX, clampedY))) {
            DropTarget.MergeIntoItem(
                page = activePage,
                cellX = cellX,
                cellY = cellY,
                targetItemId = occupantId
            )
        } else {
            findNearestEmptyCell(activePage, cellX, cellY, draggedItem?.id, cols, rows)
        }
    }

    private fun findNearestEmptyCell(
        page: Int,
        originCol: Int,
        originRow: Int,
        ignoreItemId: Int?,
        cols: Int,
        rows: Int
    ): DropTarget.WorkspaceCell? {
        val occupants = pageOccupants[page]
        var bestCol = -1
        var bestRow = -1
        var bestDist = Float.MAX_VALUE
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val occ = occupants?.get(c to r)
                if (occ != null && occ != ignoreItemId) continue
                val dist = hypot((c - originCol).toFloat(), (r - originRow).toFloat())
                if (dist < bestDist) {
                    bestDist = dist
                    bestCol = c
                    bestRow = r
                }
            }
        }
        return if (bestCol >= 0 && bestRow >= 0) {
            DropTarget.WorkspaceCell(page = page, cellX = bestCol, cellY = bestRow)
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
