// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderNode
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Where the platform draws the Hybrid box's lines on a hardware canvas: in cached blocks of lines,
 * each at the place it had when last drawn. After an edit every block must sit at its first line's top.
 * Reaches into the platform's drawing (hidden members, so the SDK is pinned).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class HybridBlockDrawTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun editor(text: String): HybridEditText = HybridEditText(context).apply {
        layoutParams = ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT)
        look = hybridLook(context, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
        setFileText(text)
        relayout()
        drawHardware()
    }

    private fun HybridEditText.relayout() {
        measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        layout(0, 0, WIDTH, measuredHeight)
    }

    private val HybridEditText.platformEditor: Any
        get() = TextView::class.java.getDeclaredField("mEditor").apply { isAccessible = true }.get(this)!!

    /** Draws the text as a window with hardware rendering does: block by block, into render nodes. */
    private fun HybridEditText.drawHardware() {
        val editor = platformEditor
        val draw = editor.javaClass.getDeclaredMethod(
            "drawHardwareAccelerated",
            Canvas::class.java,
            Layout::class.java,
            List::class.java,
            List::class.java,
            Path::class.java,
            Paint::class.java,
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
        ).apply { isAccessible = true }
        val node = RenderNode("box")
        node.setPosition(0, 0, width, height)
        val canvas = node.beginRecording()
        try {
            draw.invoke(editor, canvas, layout, emptyList<Path>(), emptyList<Paint>(), null, null, 0, false)
        } finally {
            node.endRecording()
        }
    }

    /** Each drawn block as `lines first..last at top`, and where its first line is. */
    private fun HybridEditText.blocks(): List<Pair<String, String>> {
        val layout = layout!!
        val editor = platformEditor
        val nodes = editor.javaClass.getDeclaredField("mTextRenderNodes").apply { isAccessible = true }
            .get(editor) as Array<*>
        val ends = layout.javaClass.getMethod("getBlockEndLines").invoke(layout) as IntArray
        val indices = layout.javaClass.getMethod("getBlockIndices").invoke(layout) as IntArray
        val count = layout.javaClass.getMethod("getNumberOfBlocks").invoke(layout) as Int
        return (0 until count).mapNotNull { i ->
            val first = if (i == 0) 0 else ends[i - 1] + 1
            val holder = nodes.getOrNull(indices[i]) ?: return@mapNotNull null
            val node = holder.javaClass.getDeclaredField("renderNode").apply { isAccessible = true }
                .get(holder) as RenderNode
            val name = "lines $first..${ends[i]}"
            "$name at ${node.top}" to "$name at ${layout.getLineTop(first)}"
        }
    }

    /** Draws the box after [after] and checks that every block is drawn at its lines' place. */
    private fun assertDrawnInPlace(box: HybridEditText, after: String) {
        // A change of many spans is posted, as a whole new styled text.
        ShadowLooper.idleMainLooper()
        box.relayout()
        box.drawHardware()
        val blocks = box.blocks()
        assertTrue("some blocks drawn", blocks.isNotEmpty())
        assertEquals(
            "blocks after $after of\n${box.fileText()}",
            blocks.map { it.second },
            blocks.map { it.first },
        )
    }

    /**
     * Touches every line, last to first, so each becomes a block of its own, as moving the caret
     * through a text does: an edit splits the block it lands in at the edited lines.
     */
    private fun HybridEditText.splitIntoBlocks() {
        val s = text!!
        var end = s.length
        while (end > 0) {
            s.insert(end, " ")
            s.delete(end, end + 1)
            relayout()
            drawHardware()
            end = s.lastIndexOf('\n', end - 1).coerceAtLeast(0)
        }
    }

    @Test
    fun `a line that becomes a heading moves the lines below it`() {
        val box = editor("abc\ndef\nghi")
        box.splitIntoBlocks()
        box.text!!.insert(0, "# ")
        assertDrawnInPlace(box, "making the first line a heading")
        box.text!!.delete(0, 2)
        assertDrawnInPlace(box, "making it a paragraph again")
        box.undo()
        assertDrawnInPlace(box, "undoing that")
    }

    @Test
    fun `a setext underline moves the lines below the heading it makes`() {
        val box = editor("abc\n=x\ndef\nghi")
        box.splitIntoBlocks()
        box.text!!.delete(5, 6)
        assertDrawnInPlace(box, "turning the line under abc into an underline")
        box.text!!.insert(5, "x")
        assertDrawnInPlace(box, "turning it back")
    }

    @Test
    fun `a list item next to a blank line moves the lines below it`() {
        // A blank line next to a list item is taller than one between paragraphs.
        val box = editor("abc\n\ndef\nghi")
        box.splitIntoBlocks()
        box.text!!.insert(0, "- ")
        assertDrawnInPlace(box, "making the first line a list item")
        box.text!!.delete(0, 2)
        assertDrawnInPlace(box, "making it a paragraph again")
    }

    @Test
    fun `an opened fence moves the lines below it`() {
        val box = editor("abc\ndef\nghi\njkl")
        box.splitIntoBlocks()
        box.text!!.insert(4, "```\n")
        assertDrawnInPlace(box, "opening a fence")
        box.text!!.delete(4, 8)
        assertDrawnInPlace(box, "removing it")
    }

    @Test
    fun `any run of edits leaves every block drawn in place`() {
        val random = java.util.Random(SEED)
        val box = editor("# T\n\npara **b**\n\nSetext\n===\n\n> q\n\n- item\n\nlast `c`\n")
        box.splitIntoBlocks()
        val alphabet = "`~#*-=>.[]x \n\nab"
        repeat(FUZZ_EDITS) { i ->
            val s = box.text!!
            val at = random.nextInt(s.length + 1)
            val what = if (s.length > 0 && random.nextInt(3) == 0) {
                val end = (at + 1 + random.nextInt(3)).coerceAtMost(s.length)
                s.delete(at.coerceAtMost(end), end)
                "edit $i: delete $at..$end"
            } else {
                val piece = (0..random.nextInt(3)).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
                s.insert(at, piece)
                "edit $i: insert at $at"
            }
            assertDrawnInPlace(box, what)
        }
    }

    private companion object {
        const val WIDTH = 1080
        const val SEED = 7L
        const val FUZZ_EDITS = 150
    }
}
