// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.export

import android.content.Context
import android.graphics.Typeface
import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.RenderMode
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import com.pilcrowmd.ui.theme.CODE_LIGATURES_OFF
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The PDF follows the font choices: text prints in the chosen reading font (front matter and footnotes
 * too), code in the chosen code font (code blocks, inline code, in a table cell and in a footnote), with
 * its ligatures on or off. Before, it printed Classic and the system monospace whatever was chosen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-xhdpi")
class PdfFontChoiceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val renderer by lazy {
        ru.noties.jlatexmath.JLatexMathAndroid.init(context)
        warmedMarkwonRenderer(context)
    }

    private val mixed = FontSets.of(FontSets.BOOK.id, CodeFonts.IBM_PLEX_MONO.id, codeLigatures = false)

    private fun face(res: Int): Typeface = ResourcesCompat.getFont(context, res)!!

    /** How a word prints: the typeface and font features of its paint, after its spans. */
    private data class Printed(val face: Typeface?, val features: String?)

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun printedAt(view: TextView, word: String): Printed {
        // Robolectric's copy constructor leaves the typeface behind, so it is copied by hand.
        val paint = TextPaint(view.paint).apply {
            typeface = view.paint.typeface
            fontFeatureSettings = view.paint.fontFeatureSettings
        }
        val at = view.text.indexOf(word)
        (view.text as? Spanned)?.getSpans(at, at + 1, CharacterStyle::class.java)?.forEach { it.updateDrawState(paint) }
        return Printed(paint.typeface, paint.fontFeatureSettings)
    }

    /**
     * Exports [CONTENT] with [fonts] through the exporter's own measure pass, then lays every block out
     * again as its draw pass does and reads how each of [WORDS] prints. A pooled view is rebound for the
     * next block, so each word is read while its block is bound.
     */
    private fun print(fonts: FontSet): Map<String, Printed> {
        val exporter = PdfExporter(context, renderer, NullMermaidRenderer)
        exporter.measureBlockBounds(CONTENT, fontSet = fonts)
        assertEquals("the export's fonts", fonts, exporter.layoutBuilder.fontSet)

        val markwon = renderer.printMarkwonFor(1f, PdfPalette.PRINT.code, fonts)
        val nodes = topLevelBlocksForMode(markwon, CONTENT, RenderMode.MARKDOWN)
        val width = (exporter.ptToPx(PdfExporter.PAGE_CONTENT_WIDTH_PT.toFloat()) / PdfExporter.PRINT_SCALE).toInt()
        val printed = HashMap<String, Printed>()
        exporter.layoutBuilder.forEachBlock(PdfContentLayoutBuilder.ParseSpec(markwon, nodes, width, 1f)) { _, _, v ->
            textViews(v).forEach { view ->
                WORDS.filter { it in view.text && it !in printed }.forEach { printed[it] = printedAt(view, it) }
            }
        }
        assertEquals("every word printed", WORDS.toSet(), printed.keys)
        return printed
    }

    @Test
    fun `a mixed choice prints text in the reading font and code in the code font without ligatures`() {
        val printed = print(mixed)
        val reading = face(mixed.readingRegular)
        val code = Printed(face(mixed.monoRegular), CODE_LIGATURES_OFF)

        listOf("Prose", "around", "text", "Notes", "See").forEach {
            assertEquals("$it: the reading font's own features", Printed(reading, null), printed.getValue(it))
        }
        listOf("inline", "answer", "cell", "noted").forEach { assertEquals(it, code, printed.getValue(it)) }
    }

    @Test
    fun `the default choice prints Classic and JetBrains Mono with ligatures`() {
        val printed = print(FontSets.DEFAULT)

        assertSame(face(FontSets.CLASSIC.readingRegular), printed.getValue("Prose").face)
        listOf("inline", "answer", "cell", "noted").forEach {
            assertEquals(it, Printed(face(CodeFonts.JETBRAINS_MONO.regular), null), printed.getValue(it))
        }
    }

    @Test
    fun `the exporter lays the document out in the chosen fonts`() {
        val exporter = PdfExporter(context, renderer, NullMermaidRenderer)
        val classic = exporter.measureBlockBounds(CONTENT, fontSet = FontSets.DEFAULT)
        val book = exporter.measureBlockBounds(CONTENT, fontSet = mixed)

        assertNotEquals("other fonts, other block heights", classic, book)
        assertEquals("the same again", classic, exporter.measureBlockBounds(CONTENT, fontSet = FontSets.DEFAULT))
    }

    @Test
    fun `each code font and ligature choice has its own export instance`() {
        val default = renderer.printMarkwonFor(1f, PdfPalette.PRINT.code, FontSets.DEFAULT)
        assertSame("the default is the shared instance", renderer.printMarkwon, default)

        val other = renderer.printMarkwonFor(1f, PdfPalette.PRINT.code, mixed)
        assertNotSame(default, other)
        assertSame("reused", other, renderer.printMarkwonFor(1f, PdfPalette.PRINT.code, mixed))
        assertNotSame(
            "ligatures alone",
            renderer.printMarkwonFor(1f, PdfPalette.PRINT.code, FontSets.DEFAULT.copy(codeLigatures = false)),
            default,
        )
        assertNull("the default prints the font's own features", FontSets.DEFAULT.codeFeatures)
    }

    private companion object {
        const val CONTENT = "---\ntitle: Notes\n---\n\nProse `inline -> x` around.\n\n" +
            "```kotlin\nval answer = { a -> a }\n```\n\n| Col |\n|---|\n| `cell()` text |\n\n" +
            "A remark[^1].\n\n[^1]: See `noted()` here.\n"
        val WORDS = listOf("Prose", "around", "inline", "answer", "cell", "text", "Notes", "See", "noted")
    }
}
