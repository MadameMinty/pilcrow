// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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

        // Opaque and distinct from every colour under test, so an exact match is a box.
        const val PAGE = 0xFF102030.toInt()

        // `alpha` on a middle line and `omega` at the end of the last; each starts with capitals.
        const val PARAGRAPH = "Some plain words that run on across the view so that the code sits on a middle " +
            "line, `HHHalpha` with neighbours above and below it, and more words after it until the paragraph " +
            "ends with `HHHomega`"
    }
}
