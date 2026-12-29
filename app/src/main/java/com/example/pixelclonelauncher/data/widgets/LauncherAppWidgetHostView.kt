package com.example.pixelclonelauncher.data.widgets

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Custom [AppWidgetHostView] providing stock-launcher long-press detection without
 * breaking normal widget clicks or vertical scrolling inside list/collection widgets.
 */
class LauncherAppWidgetHostView(
    context: Context
) : AppWidgetHostView(context) {

    var onWidgetLongPress: ((rawX: Float, rawY: Float) -> Unit)? = null

    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeoutMs: Long = ViewConfiguration.getLongPressTimeout().toLong()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var downX = 0f
    private var downY = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var hasPerformedLongPress = false
    private var isLongPressPending = false

    private var lastReportedWidthDp = -1f
    private var lastReportedHeightDp = -1f

    private val longPressRunnable = Runnable {
        if (isLongPressPending) {
            isLongPressPending = false
            hasPerformedLongPress = true
            parent?.requestDisallowInterceptTouchEvent(true)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onWidgetLongPress?.invoke(downRawX, downRawY)
        }
    }

    init {
        // Keep host view non-clickable so child widget views receive clicks normally.
        isClickable = false
        isLongClickable = false
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downRawX = ev.rawX
                downRawY = ev.rawY
                hasPerformedLongPress = false
                scheduleLongPress()
            }

            MotionEvent.ACTION_MOVE -> {
                if (!hasPerformedLongPress && isLongPressPending) {
                    val distance = hypot(ev.x - downX, ev.y - downY)
                    if (distance > touchSlop) {
                        clearPendingLongPress()
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                clearPendingLongPress()
                if (hasPerformedLongPress) {
                    hasPerformedLongPress = false
                    return true
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                clearPendingLongPress()
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (hasPerformedLongPress) {
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                hasPerformedLongPress = false
                clearPendingLongPress()
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun cancelLongPress() {
        super.cancelLongPress()
        clearPendingLongPress()
        hasPerformedLongPress = false
    }

    override fun onDetachedFromWindow() {
        clearPendingLongPress()
        hasPerformedLongPress = false
        super.onDetachedFromWindow()
    }

    private fun scheduleLongPress() {
        clearPendingLongPress()
        isLongPressPending = true
        mainHandler.postDelayed(longPressRunnable, longPressTimeoutMs)
    }

    private fun clearPendingLongPress() {
        isLongPressPending = false
        mainHandler.removeCallbacks(longPressRunnable)
    }

    /**
     * Resets any transient visual transform/visibility state so a recycled host view
     * never stays hidden or dimmed after moving between pages.
     */
    fun resetVisualState() {
        visibility = VISIBLE
        alpha = 1f
        scaleX = 1f
        scaleY = 1f
        translationX = 0f
        translationY = 0f
    }

    /**
     * Clears any cached Material You color-resource overrides on API 31+ so fresh dynamic
     * palette colors apply cleanly.
     */
    fun clearColorOverrides() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { resetColorResources() }
        }
    }

    /**
     * Forces the next [notifyWidgetSize] call to re-dispatch dimensions even if unchanged.
     */
    fun invalidateReportedSize() {
        lastReportedWidthDp = -1f
        lastReportedHeightDp = -1f
    }

    /**
     * Reports updated widget dimensions in dp to the system AppWidgetManager, throttled so
     * identical sizes aren't re-dispatched every frame.
     */
    fun notifyWidgetSize(widthDp: Float, heightDp: Float, force: Boolean = false) {
        if (widthDp <= 0f || heightDp <= 0f) return
        if (!force &&
            lastReportedWidthDp > 0f &&
            lastReportedHeightDp > 0f &&
            abs(lastReportedWidthDp - widthDp) < 1f &&
            abs(lastReportedHeightDp - heightDp) < 1f
        ) {
            return
        }
        lastReportedWidthDp = widthDp
        lastReportedHeightDp = heightDp

        val lp = layoutParams
        if (lp != null &&
            (lp.width != ViewGroup.LayoutParams.MATCH_PARENT ||
                lp.height != ViewGroup.LayoutParams.MATCH_PARENT)
        ) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT
            layoutParams = lp
        }

        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp.roundToInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp.roundToInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp.roundToInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp.roundToInt())
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                updateAppWidgetSize(options, listOf(SizeF(widthDp, heightDp)))
            } else {
                @Suppress("DEPRECATION")
                updateAppWidgetSize(
                    options,
                    widthDp.roundToInt(),
                    heightDp.roundToInt(),
                    widthDp.roundToInt(),
                    heightDp.roundToInt()
                )
            }
        }
    }
}
