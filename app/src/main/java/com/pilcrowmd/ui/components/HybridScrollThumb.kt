// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import androidx.core.view.ViewCompat
import kotlin.math.roundToInt

/**
 * Hybrid's scroll bar, as Edit's: a wide thumb at the right edge that shows while the text scrolls,
 * can be dragged, and fades a moment later. [range] is how far [view] can scroll, in px. Drawn and hit
 * in the view's own coordinates, whatever it is scrolled to.
 */
internal class HybridScrollThumb(private val view: View, private val range: () -> Int) {

    var color = 0
    var pressedColor = 0

    private val density = view.resources.displayMetrics.density
    private val paint = Paint()
    private val place = Rect()
    private var shownAt = NEVER

    // Where on the thumb the finger holds it, from its top; null while nobody does.
    private var grip: Float? = null
    val isHeld: Boolean get() = grip != null

    /** The text scrolled: shows the thumb, or keeps it. */
    fun show() {
        if (range() <= 0) return
        shownAt = SystemClock.uptimeMillis()
        keepBackGestureOff()
        view.postInvalidateOnAnimation()
    }

    /** Takes the finger at ([x], [y]) if it is on the thumb, or beside it within a finger's reach. */
    fun grab(x: Float, y: Float): Boolean {
        if (alpha() == 0f || !layOut()) return false
        val reach = REACH_DP * density
        if (x < place.left - reach || y < place.top - reach || y > place.bottom + reach) return false
        grip = (y - place.top).coerceIn(0f, place.height().toFloat())
        show()
        return true
    }

    /** Where to scroll to for the finger that holds the thumb now at [y]. */
    fun scrollFor(y: Float): Int {
        val track = view.height - thumbHeight()
        if (track <= 0) return view.scrollY
        val top = (y - (grip ?: 0f)).coerceIn(0f, track.toFloat())
        return (top / track * range()).roundToInt()
    }

    fun release() {
        grip = null
        show()
    }

    /** On [view]'s own canvas, which is moved by its scroll. */
    fun draw(canvas: Canvas) {
        val alpha = alpha()
        if (alpha == 0f || !layOut()) {
            ViewCompat.setSystemGestureExclusionRects(view, emptyList())
            return
        }
        paint.color = if (isHeld) pressedColor else color
        paint.alpha = (paint.alpha * alpha).roundToInt()
        canvas.save()
        canvas.translate(view.scrollX.toFloat(), view.scrollY.toFloat())
        canvas.drawRect(place, paint)
        canvas.restore()
        if (isHeld) return
        val left = shownAt + SHOWN_MS - SystemClock.uptimeMillis()
        if (left > 0) view.postInvalidateDelayed(left) else view.postInvalidateOnAnimation()
    }

    /** 1 while it shows, down to 0 as it fades. */
    private fun alpha(): Float {
        if (isHeld) return 1f
        if (shownAt == NEVER) return 0f
        val fading = SystemClock.uptimeMillis() - shownAt - SHOWN_MS
        return (1f - fading.toFloat() / FADE_MS).coerceIn(0f, 1f)
    }

    private fun thumbHeight(): Int {
        val height = view.height
        val share = height.toLong() * height / (height + range()).coerceAtLeast(1)
        return share.toInt().coerceAtLeast((MIN_HEIGHT_DP * density).toInt()).coerceAtMost(height)
    }

    /** Sets [place] from the scroll; false when there is nothing to scroll. */
    private fun layOut(): Boolean {
        val range = range()
        if (range <= 0) return false
        val height = thumbHeight()
        val top = ((view.height - height) * (view.scrollY.coerceIn(0, range).toFloat() / range)).roundToInt()
        place.set(view.width - (WIDTH_DP * density).roundToInt(), top, view.width, top + height)
        return true
    }

    /** The thumb is where a swipe from the edge means Back; on the thumb it does not. */
    private fun keepBackGestureOff() {
        if (!layOut()) return
        val reach = (REACH_DP * density).toInt()
        val around = Rect(place.left - reach, place.top, place.right, place.bottom)
        ViewCompat.setSystemGestureExclusionRects(view, listOf(around))
    }

    private companion object {
        // The size of Edit's.
        const val WIDTH_DP = 11f
        const val MIN_HEIGHT_DP = 60f

        /** How far beside the thumb a finger still takes it. */
        const val REACH_DP = 16f

        const val SHOWN_MS = 1500L
        const val FADE_MS = 250L
        const val NEVER = -1L
    }
}
