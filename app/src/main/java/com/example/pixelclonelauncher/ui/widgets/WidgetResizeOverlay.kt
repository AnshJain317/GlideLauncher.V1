package com.example.pixelclonelauncher.ui.widgets

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.local.WorkspaceGridOccupancy
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.data.widgets.WidgetResizeLimits
import kotlin.math.roundToInt

private enum class ResizeEdge {
    LEFT, RIGHT, TOP, BOTTOM
}

/**
 * Stock Pixel Material You resize frame drawn around a placed widget when in Resize Mode.
 * Displays a rounded `primary` outline with tactile pill/circle drag handles on allowed edges.
 * Dragging handles snaps smoothly in whole-cell increments respecting grid bounds, min/max
 * resize limits, and zero collision with other icons, folders, or widgets.
 */
@Composable
fun WidgetResizeOverlay(
    widget: WorkspaceItemEntity,
    allItems: List<WorkspaceItemEntity>,
    limits: WidgetResizeLimits,
    cellWidth: Dp,
    cellHeight: Dp,
    columns: Int,
    rows: Int,
    cornerRadiusDp: Int,
    paddingDp: Int,
    hapticFeedbackEnabled: Boolean,
    onLiveBoundsChange: (col: Int, row: Int, spanX: Int, spanY: Int) -> Unit,
    onCommitBounds: (col: Int, row: Int, spanX: Int, spanY: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val cellWidthPx = with(density) { cellWidth.toPx() }.coerceAtLeast(1f)
    val cellHeightPx = with(density) { cellHeight.toPx() }.coerceAtLeast(1f)

    var curCol by remember(widget.id, widget.cellX) { mutableIntStateOf(widget.cellX) }
    var curRow by remember(widget.id, widget.cellY) { mutableIntStateOf(widget.cellY) }
    var curSpanX by remember(widget.id, widget.spanX) { mutableIntStateOf(widget.spanX.coerceAtLeast(1)) }
    var curSpanY by remember(widget.id, widget.spanY) { mutableIntStateOf(widget.spanY.coerceAtLeast(1)) }

    val latestItems by rememberUpdatedState(allItems)
    val latestLimits by rememberUpdatedState(limits)
    val latestOnLive by rememberUpdatedState(onLiveBoundsChange)
    val latestOnCommit by rememberUpdatedState(onCommitBounds)

    val frameBorderColor = MaterialTheme.colorScheme.primary
    val handleFillColor = MaterialTheme.colorScheme.primary
    val handleBorderColor = MaterialTheme.colorScheme.onPrimary
    val frameShape = RoundedCornerShape((cornerRadiusDp + 2).coerceIn(8, 44).dp)

    val insetDp = paddingDp.coerceAtLeast(0).dp
    val boxW = (cellWidth * curSpanX - insetDp * 2).coerceAtLeast(48.dp)
    val boxH = (cellHeight * curSpanY - insetDp * 2).coerceAtLeast(48.dp)
    val insetPx = with(density) { insetDp.toPx() }
    val boxX = cellWidth * curCol + insetDp
    val boxY = cellHeight * curRow + insetDp
    val boxXPx = (curCol * cellWidthPx + insetPx).roundToInt()
    val boxYPx = (curRow * cellHeightPx + insetPx).roundToInt()
    val boxWPx = with(density) { boxW.toPx() }
    val boxHPx = with(density) { boxH.toPx() }
    val badgeHalfWPx = with(density) { 32.dp.toPx() }
    val badgeAboveOffsetPx = with(density) { 30.dp.toPx() }
    val badgeBelowGapPx = with(density) { 6.dp.toPx() }
    val minBadgeYPx = with(density) { 2.dp.toPx() }

    val frameReveal = remember(widget.id) { Animatable(0f) }
    LaunchedEffect(widget.id) {
        frameReveal.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 540f)
        )
    }

    // Live cell-span pill badge just above (or below if row == 0) the frame
    val badgeAbove = curRow > 0
    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = (boxXPx + boxWPx / 2f - badgeHalfWPx).roundToInt(),
                    y = if (badgeAbove) {
                        (boxYPx - badgeAboveOffsetPx).coerceAtLeast(minBadgeYPx).roundToInt()
                    } else {
                        (boxYPx + boxHPx + badgeBelowGapPx).roundToInt()
                    }
                )
            }
            .graphicsLayer {
                alpha = frameReveal.value.coerceIn(0f, 1f)
                val s = 0.88f + 0.12f * frameReveal.value
                scaleX = s
                scaleY = s
            }
            .width(64.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
            .padding(vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$curSpanX × $curSpanY",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimary
        )
    }

    // Main resize frame border
    Box(
        modifier = Modifier
            .offset { IntOffset(boxXPx, boxYPx) }
            .size(width = boxW, height = boxH)
            .graphicsLayer {
                alpha = frameReveal.value.coerceIn(0f, 1f)
            }
            .border(width = 2.5.dp, color = frameBorderColor, shape = frameShape)
            .background(frameBorderColor.copy(alpha = 0.08f), shape = frameShape)
    ) {
        fun tryApplyEdgeDrag(
            edge: ResizeEdge,
            startCol: Int,
            startRow: Int,
            startSpanX: Int,
            startSpanY: Int,
            accumDxPx: Float,
            accumDyPx: Float
        ) {
            val deltaCols = (accumDxPx / cellWidthPx).roundToInt()
            val deltaRows = (accumDyPx / cellHeightPx).roundToInt()

            var nextCol = startCol
            var nextRow = startRow
            var nextSpanX = startSpanX
            var nextSpanY = startSpanY

            when (edge) {
                ResizeEdge.RIGHT -> {
                    nextSpanX = (startSpanX + deltaCols)
                        .coerceIn(latestLimits.minSpanX, latestLimits.maxSpanX)
                        .coerceAtMost(columns - startCol)
                }

                ResizeEdge.LEFT -> {
                    val rightEdge = startCol + startSpanX
                    val maxDesiredCol = (rightEdge - latestLimits.minSpanX).coerceAtLeast(0)
                    val desiredCol = (startCol + deltaCols).coerceIn(0, maxDesiredCol)
                    val desiredSpanX = (rightEdge - desiredCol)
                        .coerceIn(latestLimits.minSpanX, latestLimits.maxSpanX)
                    nextCol = (rightEdge - desiredSpanX).coerceAtLeast(0)
                    nextSpanX = desiredSpanX
                }

                ResizeEdge.BOTTOM -> {
                    nextSpanY = (startSpanY + deltaRows)
                        .coerceIn(latestLimits.minSpanY, latestLimits.maxSpanY)
                        .coerceAtMost(rows - startRow)
                }

                ResizeEdge.TOP -> {
                    val bottomEdge = startRow + startSpanY
                    val maxDesiredRow = (bottomEdge - latestLimits.minSpanY).coerceAtLeast(0)
                    val desiredRow = (startRow + deltaRows).coerceIn(0, maxDesiredRow)
                    val desiredSpanY = (bottomEdge - desiredRow)
                        .coerceIn(latestLimits.minSpanY, latestLimits.maxSpanY)
                    nextRow = (bottomEdge - desiredSpanY).coerceAtLeast(0)
                    nextSpanY = desiredSpanY
                }
            }

            if (nextCol == curCol && nextRow == curRow && nextSpanX == curSpanX && nextSpanY == curSpanY) {
                return
            }

            val fits = WorkspaceGridOccupancy.canPlaceSpan(
                items = latestItems,
                page = widget.pageIndex,
                col = nextCol,
                row = nextRow,
                spanX = nextSpanX,
                spanY = nextSpanY,
                maxCols = columns,
                maxRows = rows,
                excludeItemId = widget.id
            )
            if (fits) {
                curCol = nextCol
                curRow = nextRow
                curSpanX = nextSpanX
                curSpanY = nextSpanY
                if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                latestOnLive(nextCol, nextRow, nextSpanX, nextSpanY)
            }
        }

        // LEFT handle
        if (limits.canResizeHorizontal) {
            ResizeHandleTouchTarget(
                edge = ResizeEdge.LEFT,
                isVerticalPill = true,
                fillColor = handleFillColor,
                borderColor = handleBorderColor,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-24).dp),
                onDrag = { edge, start, dx, dy ->
                    tryApplyEdgeDrag(edge, start[0], start[1], start[2], start[3], dx, dy)
                },
                snapshotBounds = { intArrayOf(curCol, curRow, curSpanX, curSpanY) },
                onDragEnd = { latestOnCommit(curCol, curRow, curSpanX, curSpanY) }
            )

            // RIGHT handle
            ResizeHandleTouchTarget(
                edge = ResizeEdge.RIGHT,
                isVerticalPill = true,
                fillColor = handleFillColor,
                borderColor = handleBorderColor,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 24.dp),
                onDrag = { edge, start, dx, dy ->
                    tryApplyEdgeDrag(edge, start[0], start[1], start[2], start[3], dx, dy)
                },
                snapshotBounds = { intArrayOf(curCol, curRow, curSpanX, curSpanY) },
                onDragEnd = { latestOnCommit(curCol, curRow, curSpanX, curSpanY) }
            )
        }

        // TOP handle
        if (limits.canResizeVertical) {
            ResizeHandleTouchTarget(
                edge = ResizeEdge.TOP,
                isVerticalPill = false,
                fillColor = handleFillColor,
                borderColor = handleBorderColor,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-24).dp),
                onDrag = { edge, start, dx, dy ->
                    tryApplyEdgeDrag(edge, start[0], start[1], start[2], start[3], dx, dy)
                },
                snapshotBounds = { intArrayOf(curCol, curRow, curSpanX, curSpanY) },
                onDragEnd = { latestOnCommit(curCol, curRow, curSpanX, curSpanY) }
            )

            // BOTTOM handle
            ResizeHandleTouchTarget(
                edge = ResizeEdge.BOTTOM,
                isVerticalPill = false,
                fillColor = handleFillColor,
                borderColor = handleBorderColor,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 24.dp),
                onDrag = { edge, start, dx, dy ->
                    tryApplyEdgeDrag(edge, start[0], start[1], start[2], start[3], dx, dy)
                },
                snapshotBounds = { intArrayOf(curCol, curRow, curSpanX, curSpanY) },
                onDragEnd = { latestOnCommit(curCol, curRow, curSpanX, curSpanY) }
            )
        }
    }
}

@Composable
private fun ResizeHandleTouchTarget(
    edge: ResizeEdge,
    isVerticalPill: Boolean,
    fillColor: Color,
    borderColor: Color,
    snapshotBounds: () -> IntArray,
    onDrag: (edge: ResizeEdge, startBounds: IntArray, accumDxPx: Float, accumDyPx: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestSnapshot by rememberUpdatedState(snapshotBounds)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    var accumX by remember(edge) { mutableFloatStateOf(0f) }
    var accumY by remember(edge) { mutableFloatStateOf(0f) }

    val touchWidth = if (isVerticalPill) 48.dp else 56.dp
    val touchHeight = if (isVerticalPill) 56.dp else 48.dp

    Box(
        modifier = modifier
            .size(width = touchWidth, height = touchHeight)
            .pointerInput(edge) {
                var startBounds = intArrayOf(0, 0, 1, 1)
                detectDragGestures(
                    onDragStart = {
                        accumX = 0f
                        accumY = 0f
                        startBounds = latestSnapshot()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        latestOnDrag(edge, startBounds, accumX, accumY)
                    },
                    onDragEnd = {
                        accumX = 0f
                        accumY = 0f
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        accumX = 0f
                        accumY = 0f
                        latestOnDragEnd()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val pillWidth = if (isVerticalPill) 10.dp else 28.dp
        val pillHeight = if (isVerticalPill) 28.dp else 10.dp
        Box(
            modifier = Modifier
                .size(width = pillWidth, height = pillHeight)
                .clip(CircleShape)
                .background(fillColor)
                .border(width = 2.dp, color = borderColor, shape = CircleShape)
        )
    }
}

/**
 * Clean Material 3 anchored action popup displayed when long-pressing a placed widget.
 */
@Composable
fun WidgetActionPopup(
    anchorBoundsRoot: androidx.compose.ui.geometry.Rect,
    canResize: Boolean,
    canReconfigure: Boolean,
    onResizeClick: () -> Unit,
    onConfigureClick: () -> Unit,
    onMoveClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onDismiss: () -> Unit,
    blurEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reveal = remember { Animatable(0f) }
    var isDismissing = remember { false }
    LaunchedEffect(Unit) {
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 820f)
        )
    }
    fun dismissSmoothly(after: (() -> Unit)? = null) {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            reveal.animateTo(0f, animationSpec = tween(durationMillis = 80))
            if (after != null) after() else onDismiss()
        }
    }

    val surfaceColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (blurEnabled) 0.96f else 0.99f
        ),
        animationSpec = tween(200),
        label = "widgetPopupSurface"
    )
    val borderColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        animationSpec = tween(200),
        label = "widgetPopupBorder"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissSmoothly() }
            )
    ) {
        val rootW = with(density) { maxWidth.toPx() }
        val rootH = with(density) { maxHeight.toPx() }
        val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        val popupW = with(density) { 196.dp.toPx() }
        val screenPad = with(density) { 16.dp.toPx() }
        val actionCount = 2 + (if (canResize) 1 else 0) + (if (canReconfigure) 1 else 0)
        val estPopupH = with(density) { (48.dp * actionCount + 12.dp).toPx() }

        val spaceAbove = anchorBoundsRoot.top - statusTop - 16f
        val placeAbove = spaceAbove >= estPopupH
        val targetTop = if (placeAbove) {
            anchorBoundsRoot.top - estPopupH - with(density) { 8.dp.toPx() }
        } else {
            anchorBoundsRoot.bottom + with(density) { 8.dp.toPx() }
        }.coerceIn(
            statusTop + with(density) { 12.dp.toPx() },
            (rootH - navBottom - estPopupH - with(density) { 12.dp.toPx() }).coerceAtLeast(statusTop + 12f)
        )
        val targetLeft = (anchorBoundsRoot.center.x - popupW / 2f).coerceIn(
            screenPad,
            (rootW - popupW - screenPad).coerceAtLeast(screenPad)
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = surfaceColor,
            shadowElevation = 8.dp,
            modifier = Modifier
                .width(196.dp)
                .offset { IntOffset(targetLeft.roundToInt(), targetTop.roundToInt()) }
                .graphicsLayer {
                    val p = reveal.value
                    scaleX = 0.84f + 0.16f * p
                    scaleY = 0.84f + 0.16f * p
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, if (placeAbove) 1f else 0f)
                }
                .border(0.75.dp, borderColor, RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                if (canResize) {
                    WidgetPopupRow(
                        iconRes = R.drawable.ic_edit,
                        label = "Resize",
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { dismissSmoothly(onResizeClick) }
                    )
                }
                if (canReconfigure) {
                    WidgetPopupRow(
                        iconRes = R.drawable.ic_settings,
                        label = "Configure",
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { dismissSmoothly(onConfigureClick) }
                    )
                }
                WidgetPopupRow(
                    iconRes = R.drawable.ic_widgets,
                    label = "Move",
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = { dismissSmoothly(onMoveClick) }
                )
                HorizontalDivider(
                    color = borderColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
                WidgetPopupRow(
                    iconRes = R.drawable.ic_delete,
                    label = "Remove",
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = { dismissSmoothly(onRemoveClick) }
                )
            }
        }
    }
}

@Composable
private fun WidgetPopupRow(
    @DrawableRes iconRes: Int,
    label: String,
    contentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = contentColor
        )
    }
}
