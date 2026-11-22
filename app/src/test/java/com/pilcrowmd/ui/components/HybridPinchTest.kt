// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.PilcrowTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pinch in Hybrid changes the Reading text size, as in Read: two fingers apart make it larger, together
 * smaller. The box is magnified as a picture during the pinch and laid out once at the end; two fingers
 * never start a selection.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-xxhdpi")
class HybridPinchTest {

    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val box = HybridEditText(activity).apply {
        look = hybridLook(activity, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
        configureHybridBox(this, activity, DarkColorScheme, fontScale = 1f)
    }
    private val scroller = HybridScroller(activity, box)
    private val reported = mutableListOf<Float>()

    init {
        scroller.addView(
            box,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        scroller.onFontScaleChange = { reported += it }
        box.setFileText((1..200).joinToString("\n\n") { "Paragraph $it with some words to wrap across the line." })
        activity.setContentView(scroller)
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private var downTime = 0L

    private fun event(action: Int, y: Float, gap: Float, pointers: Int = 2): MotionEvent {
        val ids = IntArray(pointers) { it }
        val props = Array(pointers) { i ->
            MotionEvent.PointerProperties().apply {
                id = ids[i]
                toolType =
                    MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val x = scroller.width / 2f
        val coords = Array(pointers) { i ->
            MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = if (i == 0) y - gap / 2 else y + gap / 2
                pressure = 1f
                size = 1f
            }
        }
        downTime = if (action == MotionEvent.ACTION_DOWN) SystemClock.uptimeMillis() else downTime
        val now = SystemClock.uptimeMillis()
        return MotionEvent.obtain(downTime, now, action, pointers, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
    }

    /** Two fingers at [y], [from] px apart, moved to [to] px apart in steps; [during] runs before they lift. */
    private fun pinch(y: Float, from: Float, to: Float, during: () -> Unit = {}) {
        val pointer1 = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val pointer1Up = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        scroller.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, y, from, pointers = 1))
        scroller.dispatchTouchEvent(event(pointer1, y, from))
        val steps = 10
        for (i in 1..steps) {
            SystemClock.sleep(16)
            scroller.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, y, from + (to - from) * i / steps))
        }
        during()
        scroller.dispatchTouchEvent(event(pointer1Up, y, to))
        scroller.dispatchTouchEvent(event(MotionEvent.ACTION_UP, y, to, pointers = 1))
        idle()
    }

    @Test
    fun `fingers apart make the text larger, together smaller`() {
        pinch(400f, 200f, 600f)
        assertEquals(1, reported.size)
        assertTrue("larger: ${reported[0]}", reported[0] > 1f)

        reported.clear()
        scroller.showScale(1f)
        // Both spans above the platform's minimum scaling span (27 mm), or the pinch ends at once.
        pinch(1200f, 1600f, 800f)
        assertTrue("smaller: $reported", reported.single() < 1f)
    }

    @Test
    fun `during the pinch the box is magnified, and after it drawn at its own size`() {
        pinch(400f, 200f, 600f) { assertTrue("magnified: ${box.scaleX}", box.scaleX > 1f) }
        assertEquals(1f, box.scaleX)
        assertEquals(1f, box.scaleY)
    }

    @Test
    fun `two fingers start no selection`() {
        pinch(400f, 200f, 600f)
        assertFalse(box.hasSelection())
    }

    @Test
    fun `the line under the fingers is under them again at the new size`() {
        scroller.scrollTo(0, 3000)
        idle()
        val y = 400f
        val layout = box.layout
        val before = layout.getOffsetForHorizontal(
            layout.getLineForVertical((y + scroller.scrollY - box.totalPaddingTop).toInt()),
            10f,
        )
        pinch(y, 200f, 600f)
        val scale = reported.single()
        box.setBodySize(PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * scale)
        scroller.showScale(scale)
        idle()
        val line = box.layout.getLineForOffset(before)
        val top = box.totalPaddingTop + box.layout.getLineTop(line) - scroller.scrollY
        val bottom = box.totalPaddingTop + box.layout.getLineBottom(line) - scroller.scrollY
        assertTrue("line $top..$bottom holds y=$y", y >= top - 1 && y <= bottom + 1)
    }
}
