package com.example.pixelclonelauncher.data.local

/**
 * Pure 2D multi-cell occupancy and collision engine for Workspace grid pages.
 *
 * Every top-level WORKSPACE item (`folderId == null`) occupies the rectangle
 * `[cellX until cellX + safeSpanX]` × `[cellY until cellY + safeSpanY]`.
 *
 * Note on Page 0 At a Glance protection: `AtAGlanceSlot` sits above the grid rows container
 * on Page 0, so row 0 of the grid area is already strictly below the Smartspace strip.
 */
object WorkspaceGridOccupancy {

    const val MAX_WORKSPACE_PAGES = 6

    data class GridPlacement(
        val page: Int,
        val cellX: Int,
        val cellY: Int
    )

    private fun safeSpan(value: Int): Int = value.coerceAtLeast(1)

    /**
     * Returns true iff placing a [spanX] × [spanY] item at ([col], [row]) on [page]
     * stays strictly within `[0 until maxCols]` × `[0 until maxRows]` and collides with
     * zero other top-level workspace items (ignoring [excludeItemId]).
     */
    fun canPlaceSpan(
        items: List<WorkspaceItemEntity>,
        page: Int,
        col: Int,
        row: Int,
        spanX: Int,
        spanY: Int,
        maxCols: Int,
        maxRows: Int,
        excludeItemId: Int? = null
    ): Boolean {
        val w = safeSpan(spanX)
        val h = safeSpan(spanY)
        if (page < 0 || col < 0 || row < 0) return false
        if (col + w > maxCols || row + h > maxRows) return false

        val right = col + w
        val bottom = row + h

        for (item in items) {
            if (item.container != ContainerType.WORKSPACE || item.folderId != null) continue
            if (item.pageIndex != page) continue
            if (excludeItemId != null && item.id == excludeItemId) continue

            val iw = safeSpan(item.spanX)
            val ih = safeSpan(item.spanY)
            val iLeft = item.cellX
            val iTop = item.cellY
            val iRight = iLeft + iw
            val iBottom = iTop + ih

            val overlaps = col < iRight && right > iLeft && row < iBottom && bottom > iTop
            if (overlaps) return false
        }
        return true
    }

    /**
     * Finds the workspace item occupying the single cell ([col], [row]) on [page],
     * accounting for multi-cell widget spans.
     */
    fun itemOccupyingCell(
        items: List<WorkspaceItemEntity>,
        page: Int,
        col: Int,
        row: Int,
        excludeItemId: Int? = null
    ): WorkspaceItemEntity? {
        for (item in items) {
            if (item.container != ContainerType.WORKSPACE || item.folderId != null) continue
            if (item.pageIndex != page) continue
            if (excludeItemId != null && item.id == excludeItemId) continue

            val iw = safeSpan(item.spanX)
            val ih = safeSpan(item.spanY)
            if (col in item.cellX until (item.cellX + iw) &&
                row in item.cellY until (item.cellY + ih)
            ) {
                return item
            }
        }
        return null
    }

    /**
     * Builds a map of `(cellX, cellY) -> item.id` covering every cell occupied by every
     * top-level workspace item on [page] (including multi-cell widgets).
     */
    fun buildPageOccupantMap(pageItems: List<WorkspaceItemEntity>): Map<Pair<Int, Int>, Int> {
        val map = HashMap<Pair<Int, Int>, Int>()
        for (item in pageItems) {
            if (item.container != ContainerType.WORKSPACE || item.folderId != null) continue
            val iw = safeSpan(item.spanX)
            val ih = safeSpan(item.spanY)
            for (dx in 0 until iw) {
                for (dy in 0 until ih) {
                    map[(item.cellX + dx) to (item.cellY + dy)] = item.id
                }
            }
        }
        return map
    }

    /**
     * Scans [preferredPage] first, then subsequent existing pages, then earlier existing pages.
     * If no existing page can fit `[spanX × spanY]`, returns `(maxExistingPage + 1, 0, 0)`.
     */
    fun findFirstAvailableSpace(
        items: List<WorkspaceItemEntity>,
        preferredPage: Int,
        spanX: Int,
        spanY: Int,
        maxCols: Int,
        maxRows: Int
    ): GridPlacement {
        val cols = maxCols.coerceAtLeast(1)
        val rows = maxRows.coerceAtLeast(1)
        val w = safeSpan(spanX).coerceAtMost(cols)
        val h = safeSpan(spanY).coerceAtMost(rows)

        val workspaceItems = items.filter {
            it.container == ContainerType.WORKSPACE && it.folderId == null
        }
        val maxExistingPage = workspaceItems.maxOfOrNull { it.pageIndex } ?: 0
        val safePreferred = preferredPage.coerceIn(0, maxExistingPage)

        val pageOrder = buildList {
            add(safePreferred)
            for (p in (safePreferred + 1)..maxExistingPage) add(p)
            for (p in 0 until safePreferred) add(p)
        }

        for (page in pageOrder) {
            val placement = findOnPage(workspaceItems, page, w, h, cols, rows)
            if (placement != null) return placement
        }

        val newPage = maxExistingPage + 1
        return GridPlacement(page = newPage, cellX = 0, cellY = 0)
    }

    private fun findOnPage(
        workspaceItems: List<WorkspaceItemEntity>,
        page: Int,
        spanX: Int,
        spanY: Int,
        maxCols: Int,
        maxRows: Int
    ): GridPlacement? {
        for (row in 0..(maxRows - spanY)) {
            for (col in 0..(maxCols - spanX)) {
                if (canPlaceSpan(workspaceItems, page, col, row, spanX, spanY, maxCols, maxRows)) {
                    return GridPlacement(page = page, cellX = col, cellY = row)
                }
            }
        }
        return null
    }
}
