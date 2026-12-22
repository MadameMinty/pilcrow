// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.MetricAffectingSpan
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.ui.theme.AmoledColorScheme
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import com.pilcrowmd.ui.theme.PreviewLineHeightMultiplier
import com.pilcrowmd.ui.theme.inlineCodeTint
import io.noties.markwon.Markwon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Read mode's inline code chip stands on the code font's own box, from its ascent to its descent, so it
 * is as tall above the text as below it, wherever the code falls in a paragraph. Markwon's stock chip
 * filled the whole line box, and the reader's extra leading sits under every line but a paragraph's last.
 *
 * Every check draws a real TextView, in the reader's line spacing and default code font, to a bitmap and
 * reads back exact colours, as [HighlightBoxTest] does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class InlineCodeChipTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun markwon(scheme: PilcrowColorScheme = DarkColorScheme): Markwon =
        buildPilcrowMarkwon(context, scheme, codeFont = CodeFonts.DEFAULT.regular)

    private val dark = markwon()
    private val chip = DarkColorScheme.inlineCodeBg.toArgb()

    /** The rows and columns one colour covers in a rectangle of the bitmap; null when it covers none. */
    private class Painted(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private class Drawn(val tv: TextView, val bitmap: Bitmap) {
        /** Where [colour] is painted on [line], in layout rows, between columns [xFrom, xTo). */
        fun of(colour: Int, line: Int, xFrom: Int = 0, xTo: Int = bitmap.width): Painted? {
            val layout = tv.layout
            var left = Int.MAX_VALUE
            var top = Int.MAX_VALUE
            var right = Int.MIN_VALUE
            var bottom = Int.MIN_VALUE
            for (y in layout.getLineTop(line) until layout.getLineBottom(line)) {
                for (x in xFrom.coerceAtLeast(0) until xTo.coerceAtMost(bitmap.width)) {
                    if (bitmap.getPixel(x, y) != colour) continue
                    left = minOf(left, x)
                    right = maxOf(right, x)
                    top = minOf(top, y)
                    bottom = maxOf(bottom, y)
                }
            }
            return if (left == Int.MAX_VALUE) null else Painted(left, top, right, bottom)
        }

        /** The first and last rows in [rows] where some pixel in columns [xFrom, xTo) is not [colour]. */
        fun inkRows(colour: Int, rows: IntRange, xFrom: Int, xTo: Int): IntRange {
            val ink = rows.filter { y -> (xFrom until xTo).any { x -> bitmap.getPixel(x, y) != colour } }
            return ink.first()..ink.last()
        }
    }

    private object BuilderFactory : Spannable.Factory() {
        override fun newSpannable(source: CharSequence): Spannable = SpannableStringBuilder(source)
    }

    private fun layOut(tv: TextView) {
        tv.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        tv.layout(0, 0, WIDTH, tv.measuredHeight)
    }

    private fun newView(builder: Boolean): TextView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        setLineSpacing(0f, PreviewLineHeightMultiplier)
        // The reader's prose stores a builder (M-322), whose margins draw in another order.
        if (builder) setSpannableFactory(BuilderFactory)
    }

    private fun view(markdown: String, markwon: Markwon = dark, builder: Boolean = false): TextView =
        newView(builder).also {
            markwon.setParsedMarkdown(it, markwon.toMarkdown(markdown))
            layOut(it)
        }

    private fun draw(tv: TextView): Drawn {
        val bitmap = Bitmap.createBitmap(WIDTH, tv.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PAGE)
        tv.draw(canvas)
        return Drawn(tv, bitmap)
    }

    /** The columns of the first [length] characters of [word] (all by default) in [tv], a pixel in from each end. */
    private fun columns(tv: TextView, word: String, length: Int = word.length): IntRange {
        val start = tv.text.toString().indexOf(word)
        assertTrue("fixture: '$word' is in the text", start >= 0)
        val a = tv.layout.getPrimaryHorizontal(start).toInt()
        val b = tv.layout.getPrimaryHorizontal(start + length).toInt()
        return minOf(a, b) + 1 until maxOf(a, b) - 1
    }

    private fun line(tv: TextView, word: String): Int = tv.layout.getLineForOffset(tv.text.toString().indexOf(word))

    /** The font metrics [word] is drawn with: the view's paint under the spans over it. */
    private fun metricsOf(tv: TextView, word: String): Paint.FontMetrics {
        val text = tv.text as Spanned
        val start = text.toString().indexOf(word)
        val paint = TextPaint(tv.paint)
        text.getSpans(start, start + 1, MetricAffectingSpan::class.java).forEach { it.updateMeasureState(paint) }
        return paint.fontMetrics
    }

    /** [painted]'s rows are the code font's box around [baseline], to a pixel. */
    private fun assertCodeBand(what: String, painted: Painted?, baseline: Int, code: Paint.FontMetrics) {
        assertNotNull("$what: no chip painted", painted)
        assertEquals("$what: chip top", baseline + code.ascent.toDouble(), painted!!.top.toDouble(), 1.0)
        // The last painted row is inclusive; the box's edge is where that row ends.
        assertEquals("$what: chip bottom", baseline + code.descent.toDouble(), painted.bottom + 1.0, 1.0)
    }

    @Test
    fun `the chip is the code font's box on a middle line and on the last line`() {
        for (builder in listOf(false, true)) {
            val tv = view(PARAGRAPH, builder = builder)
            val middle = line(tv, "alpha")
            val last = line(tv, "omega")
            val layout = tv.layout
            assertTrue("fixture: 'alpha' on a middle line, got $middle", middle > 0 && middle < last)
            assertEquals("fixture: 'omega' on the last line", layout.lineCount - 1, last)
            val code = metricsOf(tv, "alpha")
            val drawn = draw(tv)
            val heights = mutableListOf<Int>()
            for ((word, at) in listOf("alpha" to middle, "omega" to last)) {
                val cols = columns(tv, word)
                val painted = drawn.of(chip, at, cols.first, cols.last)
                assertCodeBand("[builder=$builder] '$word' on line $at", painted, layout.getLineBaseline(at), code)
                heights += painted!!.bottom - painted.top
            }
            assertEquals("[builder=$builder] the same chip height on both lines", heights[0], heights[1])
            val chipBottom = drawn.of(chip, middle, columns(tv, "alpha").first, columns(tv, "alpha").last)!!.bottom
            val nextTop = layout.getLineTop(middle + 1)
            assertTrue(
                "[builder=$builder] the chip ends $MIN_GAP px or more above the next line ($chipBottom vs $nextTop)",
                nextTop - chipBottom >= MIN_GAP,
            )
        }
    }

    @Test
    fun `the chip is as tall above the text as below it`() {
        val tv = view(PARAGRAPH)
        val drawn = draw(tv)
        for (word in listOf("HHHalpha", "HHHomega")) {
            val at = line(tv, word)
            // Capitals: their top is the cap height and their bottom the baseline, with no descender.
            val cols = columns(tv, word, length = 3)
            val painted = drawn.of(chip, at, cols.first, cols.last)
            assertNotNull("'$word': no chip", painted)
            val ink = drawn.inkRows(chip, painted!!.top..painted.bottom, cols.first, cols.last)
            val above = ink.first - painted.top
            val below = painted.bottom - ink.last
            assertTrue("'$word' on line $at: $above px above the caps, $below px below", abs(above - below) <= 2)
        }
    }

    @Test
    fun `the chip changes no line metric`() {
        val tv = view(PARAGRAPH)
        val text = tv.text as Spanned
        val chips = text.getSpans(0, text.length, Any::class.java)
            .filter { it is TextBoxSpan || it is TextBoxPainterSpan }
        assertTrue("fixture: the text carries chips", chips.isNotEmpty())
        val bare = SpannableStringBuilder(text).apply { chips.forEach(::removeSpan) }
        val plain = newView(builder = false)
        dark.setParsedMarkdown(plain, bare)
        layOut(plain)
        val a = tv.layout
        val b = plain.layout
        assertEquals("lineCount", b.lineCount, a.lineCount)
        for (n in 0 until a.lineCount) {
            assertEquals("line $n top", b.getLineTop(n), a.getLineTop(n))
            assertEquals("line $n baseline", b.getLineBaseline(n), a.getLineBaseline(n))
            assertEquals("line $n bottom", b.getLineBottom(n), a.getLineBottom(n))
        }
        assertEquals("view height", plain.measuredHeight, tv.measuredHeight)
    }

    @Test
    fun `the chip has rounded corners`() {
        val tv = view("one `alpha` line")
        val drawn = draw(tv)
        val chipBox = drawn.of(chip, 0)
        assertNotNull("no chip", chipBox)
        val middleRow = (chipBox!!.top + chipBox.bottom) / 2
        assertEquals("the chip's left edge, mid-height", chip, drawn.bitmap.getPixel(chipBox.left, middleRow))
        assertNotEquals("the chip's top-left corner is cut", chip, drawn.bitmap.getPixel(chipBox.left, chipBox.top))
        assertNotEquals("the chip's top-right corner is cut", chip, drawn.bitmap.getPixel(chipBox.right, chipBox.top))
    }

    @Test
    fun `html code and kbd get the same chip with no search`() {
        // One paragraph each: a painter draws every box of its paragraph, so a tag beside `alpha` would
        // borrow its painter.
        val tv = view("a `alpha` b\n\nc <code>beta</code> d\n\ne <kbd>Ctrl</kbd> f")
        val drawn = draw(tv)
        val code = metricsOf(tv, "alpha")
        for (word in listOf("alpha", "beta", "Ctrl")) {
            val at = line(tv, word)
            val cols = columns(tv, word)
            assertCodeBand("'$word'", drawn.of(chip, at, cols.first, cols.last), tv.layout.getLineBaseline(at), code)
        }
    }

    @Test
    fun `a mark over inline code covers the chip`() {
        val highlight = DarkColorScheme.highlight.toArgb()
        val tv = view("a ==`alpha`== b")
        val drawn = draw(tv)
        val code = metricsOf(tv, "alpha")
        val cols = columns(tv, "alpha")
        assertCodeBand("the mark", drawn.of(highlight, 0, cols.first, cols.last), tv.layout.getLineBaseline(0), code)
        assertEquals("no chip shows under the mark", null, drawn.of(chip, 0))
    }

    /**
     * Where the layout draws the characters of [from, to) that sit on [line], cut to the line's text: each
     * character measured alone, so no selection path reaches past the line.
     */
    private fun runExtent(layout: Layout, from: Int, to: Int, line: Int): ClosedFloatingPointRange<Float> {
        val path = Path()
        val one = RectF()
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        val lineEnd = layout.getLineEnd(line)
        for (i in max(from, layout.getLineStart(line)) until min(to, lineEnd)) {
            if (i + 1 == lineEnd) {
                // The break's own space: past the line's text, so no box there.
                if (layout.text[i].isWhitespace()) continue
                // A word broken here: its last character runs to the line's edge. Its selection path
                // would take in the next line too.
                val x = layout.getPrimaryHorizontal(i)
                val edge = if (layout.getParagraphDirection(line) == Layout.DIR_LEFT_TO_RIGHT) {
                    layout.getLineRight(line)
                } else {
                    layout.getLineLeft(line)
                }
                one.set(min(x, edge), 0f, max(x, edge), 0f)
            } else {
                layout.getSelectionPath(i, i + 1, path)
                path.computeBounds(one, true)
            }
            left = min(left, one.left)
            right = max(right, one.right)
        }
        val lineLeft = min(layout.getLineLeft(line), layout.getLineRight(line))
        val lineRight = max(layout.getLineLeft(line), layout.getLineRight(line))
        return max(left, lineLeft)..min(right, lineRight)
    }

    /** A code run that wraps in [markdown] has, on each of its lines, a rounded chip over its own columns only. */
    private fun assertWrappedChips(what: String, markdown: String, rtl: Boolean = false) {
        val tv = view(markdown)
        val layout = tv.layout
        val text = tv.text as Spanned
        val code = text.getSpans(0, text.length, InlineCodeSpan::class.java).single()
        val from = text.getSpanStart(code)
        val to = text.getSpanEnd(code)
        val first = layout.getLineForOffset(from)
        val last = layout.getLineForOffset(to - 1)
        assertTrue("$what fixture: the code wraps onto three lines, got ${first..last}", last - first >= 2)
        val direction = if (rtl) Layout.DIR_RIGHT_TO_LEFT else Layout.DIR_LEFT_TO_RIGHT
        assertEquals("$what fixture: paragraph direction", direction, layout.getParagraphDirection(first))
        val drawn = draw(tv)
        for (line in first..last) {
            val extent = runExtent(layout, from, to, line)
            val painted = drawn.of(chip, line)
            assertNotNull("$what line $line: no chip", painted)
            assertEquals("$what line $line: chip left", extent.start.toDouble(), painted!!.left.toDouble(), EDGE)
            assertEquals("$what line $line: chip right", extent.endInclusive.toDouble(), painted.right + 1.0, EDGE)
            val bitmap = drawn.bitmap
            for ((x, y) in listOf(
                painted.left to painted.top,
                painted.right to painted.top,
                painted.left to painted.bottom,
                painted.right to painted.bottom,
            )) {
                assertNotEquals("$what line $line: corner ($x, $y) is cut", chip, bitmap.getPixel(x, y))
            }
        }
    }

    @Test
    fun `a wrapped code run gets a rounded chip per line over its own columns`() {
        assertWrappedChips("plain", "Lead words $LONG_CODE tail words")
    }

    @Test
    fun `a wrapped code run in a list item keeps to the item's indent`() {
        assertWrappedChips("list item", "- Lead words $LONG_CODE tail words")
    }

    // No space to break at: the line ends inside the run with no trailing space, so the painter's run
    // reaches the line's end offset, where a selection path takes in slivers of the next line.
    @Test
    fun `a code run broken mid-word keeps each piece to its own line`() {
        assertWrappedChips("plain", "Lead words $LONG_TOKEN tail words")
        assertWrappedChips("list item", "- Lead words $LONG_TOKEN tail words")
    }

    @Test
    fun `a wrapped code run in a right-to-left paragraph keeps to its own columns`() {
        assertWrappedChips("rtl", "$HEBREW $LONG_CODE $HEBREW", rtl = true)
    }

    /** The text colour the spans over [word] draw it in. */
    private fun textColourOf(tv: TextView, word: String): Int {
        val text = tv.text as Spanned
        val start = text.toString().indexOf(word)
        val paint = TextPaint(tv.paint).apply { color = tv.currentTextColor }
        text.getSpans(start, start + 1, CharacterStyle::class.java).forEach { it.updateDrawState(paint) }
        return paint.color
    }

    @Test
    fun `inline code text takes the theme's tint`() {
        val schemes = mapOf("Dark" to DarkColorScheme, "Light" to LightColorScheme, "AMOLED" to AmoledColorScheme)
        for ((name, scheme) in schemes) {
            val tint = scheme.inlineCodeTint.toArgb()
            val tv = view("one `HHHH` line\n\n```\nblock\n```", markwon(scheme))
            assertEquals("$name: the inline code's colour", tint, textColourOf(tv, "HHHH"))
            val blockColour = textColourOf(tv, "block")
            assertEquals("$name: a code block keeps the code text", scheme.editorText.toArgb(), blockColour)
            val cols = columns(tv, "HHHH")
            val drawn = draw(tv)
            val stems = (0 until tv.layout.getLineBottom(0)).sumOf { y ->
                (cols.first until cols.last).count { x -> drawn.bitmap.getPixel(x, y) == tint }
            }
            assertTrue("$name: the tint is drawn, $stems pixels", stems > MIN_PIXELS)
        }
    }

    private companion object {
        const val WIDTH = 600
        const val TEXT_SP = 18f
        const val MIN_GAP = 3
        const val MIN_PIXELS = 20
        const val EDGE = 1.5

        // Opaque and distinct from every colour under test, so an exact match is a box.
        const val PAGE = 0xFF102030.toInt()

        // "Shalom olam": right-to-left words around the code.
        const val HEBREW = "\u05e9\u05dc\u05d5\u05dd \u05e2\u05d5\u05dc\u05dd"

        // Three lines of code at this width.
        const val LONG_CODE = "`alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi`"

        // One word over three lines of code.
        const val LONG_TOKEN = "`abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz" +
            "abcdefghijklmnopqrstuvwxyzabcdefghijklmn`"

        // `alpha` on a middle line and `omega` at the end of the last; each starts with capitals.
        const val PARAGRAPH = "Some plain words that run on across the view so that the code sits on a middle " +
            "line, `HHHalpha` with neighbours above and below it, and more words after it until the paragraph " +
            "ends with `HHHomega`"
    }
}
