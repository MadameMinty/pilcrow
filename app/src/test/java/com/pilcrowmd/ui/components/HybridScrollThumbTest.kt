// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** Hybrid's scroll bar: shown while the text scrolls, dragged by its thumb, gone a moment later. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-xxhdpi")
class HybridScrollThumbTest {

    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val box = HybridEditText(activity).apply {
        look = hybridLook(activity, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
        configureHybridBox(this, activity, DarkColorScheme, fontScale = 1f)
    }
    private val scroller = HybridScroller(activity, box).apply {
        setBackgroundColor(Color.BLACK)
        setThumbColors(Color.GREEN, pressed = Color.RED)
    }
    private val held = mutableListOf<Boolean>()
    private var downTime = 0L

    private fun show(paragraphs: Int) {
        scroller.addView(
            box,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        scroller.onThumbHeld = { held += it }
        box.setFileText((1..paragraphs).joinToString("\n\n") { "Paragraph $it with some words to wrap." })
        activity.setContentView(scroller)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private val range get() = box.height - scroller.height

    private fun touch(action: Int, y: Float, x: Float = scroller.width - 5f) {
        if (action == MotionEvent.ACTION_DOWN) downTime = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        scroller.dispatchTouchEvent(event)
        event.recycle()
    }

    /** The rows of the right edge drawn in [color], as they are on the screen. */
    private fun thumb(color: Int): IntRange? {
        val picture = Bitmap.createBitmap(scroller.width, scroller.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.translate(0f, -scroller.scrollY.toFloat())
        scroller.draw(canvas)
        val rows = (0 until picture.height).filter { picture.getPixel(picture.width - 3, it) == color }
        return if (rows.isEmpty()) null else rows.first()..rows.last()
    }

    @Test
    fun theThumbShowsOnceTheTextScrollsAndFollowsIt() {
        show(200)
        assertEquals(null, thumb(Color.GREEN))
        scroller.scrollTo(0, 1)
        assertEquals(0, thumb(Color.GREEN)!!.first)
        scroller.scrollTo(0, range)
        assertEquals(scroller.height - 1, thumb(Color.GREEN)!!.last)
    }

    @Test
    fun aDragOfTheThumbScrollsFromTopToEnd() {
        show(200)
        scroller.scrollTo(0, 1)
        touch(MotionEvent.ACTION_DOWN, 20f)
        assertEquals(20, thumb(Color.RED)!!.count { it < 20 })
        touch(MotionEvent.ACTION_MOVE, scroller.height / 2f)
        assertTrue("half way: ${scroller.scrollY} of $range", scroller.scrollY in range / 3..range * 2 / 3)
        touch(MotionEvent.ACTION_MOVE, scroller.height.toFloat())
        assertEquals(range, scroller.scrollY)
        touch(MotionEvent.ACTION_UP, scroller.height.toFloat())
        assertEquals(range, scroller.scrollY)
        assertEquals(listOf(true, false), held)
        assertEquals("the caret stays", 0, box.selectionStart)
    }

    @Test
    fun theThumbGoesAMomentAfterTheScrollAndIsThenNotTaken() {
        show(200)
        scroller.scrollTo(0, 1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        assertEquals(null, thumb(Color.GREEN))
        touch(MotionEvent.ACTION_DOWN, 20f)
        touch(MotionEvent.ACTION_UP, 20f)
        assertEquals(emptyList<Boolean>(), held)
    }

    @Test
    fun aTouchBesideTheThumbIsTheTexts() {
        show(200)
        scroller.scrollTo(0, 1)
        touch(MotionEvent.ACTION_DOWN, 20f, x = scroller.width / 2f)
        touch(MotionEvent.ACTION_UP, 20f, x = scroller.width / 2f)
        assertEquals(emptyList<Boolean>(), held)
    }

    @Test
    fun aTextThatFitsHasNoThumb() {
        show(1)
        scroller.scrollTo(0, 10)
        assertEquals(null, thumb(Color.GREEN))
    }
}
