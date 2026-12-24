// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.ScrollView

/**
 * The scroller around Hybrid's [HybridEditText], with the reader's pinch to change the Reading text
 * size. Two fingers are always a pinch: the box under them gets a cancel and never starts a selection.
 *
 * During the pinch the box is magnified as a picture around the fingers; the text is laid out again
 * once, at the end, at the new size. A styled EditText lays out its whole text on a size change, which
 * takes seconds in a long document, so it cannot follow the fingers frame by frame as the reader's
 * short block views do. After the layout, the line that was under the fingers is put back under them.
 *
 * Its scroll bar is its own ([HybridScrollThumb]): the platform's is thin and cannot be dragged.
 */
@SuppressLint("ViewConstructor") // Built in code only, around one box.
class HybridScroller(context: Context, private val box: HybridEditText) : ScrollView(context) {

    /** The Reading text size the box shows now, as a multiple of the default. */
    var fontScale = 1f

    /** A pinch ended at [scale] (quantised, clamped, different from where it started). */
    var onFontScaleChange: (Float) -> Unit = {}

    private var pinching = false
    private var gestureScale = 1f
    private var startScale = 1f
    private var focusOffset = 0
    private var focusY = 0f

    // A pinch ended on a new size: the next layout of the box puts the focus line back.
    private var focusPending = false

    /**
     * S8-A159 in Hybrid: the width of the text in px, centred as the reader's column with the box's
     * [pageMarginPx] on each side; null for the full width.
     */
    var textWidthPx: Int? = null
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    /** The box's own side padding, in px, kept around the text column. */
    var pageMarginPx = 0

    // Set from the width the scroller is about to be measured at, as the reader's list does.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val side = textWidthPx?.let { readerSidePaddingPx(width, it, pageMarginPx) } ?: 0
        if (paddingLeft != side) setPadding(side, paddingTop, side, paddingBottom)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private val detector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                gestureScale = 1f
                startScale = fontScale
                focusY = detector.focusY
                focusOffset = offsetAt(detector.focusX, detector.focusY)
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                gestureScale *= detector.scaleFactor
                magnify(ReaderZoom.dampedScale(startScale, gestureScale) / startScale, detector.focusX, detector.focusY)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                magnify(1f, 0f, 0f)
                val scale = ReaderZoom.clampScale(ReaderZoom.dampedScale(startScale, gestureScale))
                if (scale == startScale) return
                focusPending = true
                onFontScaleChange(scale)
            }
        },
    )

    private val thumb = HybridScrollThumb(this) { ((getChildAt(0)?.height ?: 0) - height).coerceAtLeast(0) }

    /** The user took the scroll bar's thumb (true), or let it go. */
    var onThumbHeld: (Boolean) -> Unit = {}

    fun setThumbColors(color: Int, pressed: Int) {
        thumb.color = color
        thumb.pressedColor = pressed
        invalidate()
    }

    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (t != oldt) thumb.show()
    }

    override fun onDrawForeground(canvas: Canvas) {
        super.onDrawForeground(canvas)
        thumb.draw(canvas)
    }

    /** A drag of the thumb, which neither the box nor the scroller gets. */
    private fun dragsThumb(ev: MotionEvent): Boolean {
        if (ev.actionMasked != MotionEvent.ACTION_DOWN && !thumb.isHeld) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!thumb.grab(ev.x, ev.y)) return false
                // A fling still going stops at a touch that is then taken back.
                super.dispatchTouchEvent(ev)
                cancelTouch(ev)
                onThumbHeld(true)
            }
            MotionEvent.ACTION_MOVE -> scrollTo(scrollX, thumb.scrollFor(ev.y))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                thumb.release()
                onThumbHeld(false)
            }
        }
        return true
    }

    private fun cancelTouch(ev: MotionEvent) {
        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!pinching && dragsThumb(ev)) return true
        detector.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN && !pinching) {
            pinching = true
            // The box and the scroller let go of the first finger: no selection, no drag.
            cancelTouch(ev)
        }
        if (!pinching) return super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) pinching = false
        return true
    }

    /**
     * The box now shows [scale]. After a pinch that ended there, the line that was under the fingers
     * when the pinch began is brought back under them once the box is laid out at that size.
     */
    fun showScale(scale: Float) {
        if (scale == fontScale) return
        fontScale = scale
        if (!focusPending) return
        focusPending = false
        val offset = focusOffset
        val y = focusY
        box.addOnLayoutChangeListener(object : OnLayoutChangeListener {
            override fun onLayoutChange(
                v: android.view.View,
                left: Int,
                top: Int,
                right: Int,
                bottom: Int,
                oldLeft: Int,
                oldTop: Int,
                oldRight: Int,
                oldBottom: Int,
            ) {
                box.removeOnLayoutChangeListener(this)
                val layout = box.layout ?: return
                val line = layout.getLineForOffset(offset.coerceIn(0, box.length()))
                scrollTo(0, (top + box.totalPaddingTop + layout.getLineTop(line) - y).toInt().coerceAtLeast(0))
            }
        })
    }

    private fun offsetAt(x: Float, y: Float): Int {
        val layout = box.layout ?: return 0
        val line = layout.getLineForVertical((y + scrollY - box.top - box.totalPaddingTop).toInt())
        return layout.getOffsetForHorizontal(line, x - box.left - box.totalPaddingLeft)
    }

    /** The box drawn at [factor] of its size around the fingers at ([x], [y]) on the scroller. */
    private fun magnify(factor: Float, x: Float, y: Float) {
        box.pivotX = x - box.left
        box.pivotY = y + scrollY - box.top
        box.scaleX = factor
        box.scaleY = factor
    }
}
