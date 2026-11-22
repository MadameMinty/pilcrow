// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.content.Context
import android.graphics.text.TextRunShaper
import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.markdown.ReaderWords
import com.pilcrowmd.ui.theme.CODE_LIGATURES_OFF
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import io.noties.markwon.Markwon
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The code ligatures setting: on (the default), JetBrains Mono shapes `->` as its arrow; off, as a hyphen
 * and a greater-than sign. Checked on the glyphs the platform shaper picks for the paint the reader draws
 * with, since JetBrains Mono's ligatures keep the width of the characters they replace.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CodeLigaturesRenderingTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val renderer = warmedMarkwonRenderer(context)
    private val inflater = LayoutInflater.from(context)

    private val ligaturesOn = FontSets.of(FontSets.CLASSIC.id, CodeFonts.JETBRAINS_MONO.id)
    private val ligaturesOff = FontSets.of(FontSets.CLASSIC.id, CodeFonts.JETBRAINS_MONO.id, codeLigatures = false)

    /** The glyph ids the shaper picks for [text] drawn with [paint]. */
    private fun glyphs(paint: TextPaint, text: String = ARROW): List<Int> {
        val shaped = TextRunShaper.shapeTextRun(text, 0, text.length, 0, text.length, 0f, 0f, false, paint)
        return (0 until shaped.glyphCount()).map { shaped.getGlyphId(it) }
    }

    private fun jetBrainsPaint(features: String?) = TextPaint().apply {
        typeface = ResourcesCompat.getFont(context, CodeFonts.JETBRAINS_MONO.regular)
        textSize = TEXT_SIZE_PX
        fontFeatureSettings = features
    }

    /** The paint the text at [index] of [view] is drawn with, after its spans. */
    private fun paintAt(view: TextView, index: Int): TextPaint {
        // Robolectric's copy constructor leaves the typeface behind, so it is copied by hand.
        val paint = TextPaint(view.paint).apply {
            typeface = view.paint.typeface
            fontFeatureSettings = view.paint.fontFeatureSettings
        }
        (view.text as? Spanned)?.getSpans(index, index + 1, CharacterStyle::class.java)
            ?.forEach { it.updateDrawState(paint) }
        return paint
    }

    private fun arrowGlyphs(view: TextView): List<Int> {
        val at = view.text.indexOf(ARROW)
        check(at >= 0) { "no arrow in \"${view.text}\"" }
        return glyphs(paintAt(view, at))
    }

    private fun markwonFor(fonts: FontSet): Markwon = renderer.markwonFor(DarkColorScheme, 1f, fonts)

    private fun block(markwon: Markwon, markdown: String): Node = markwon.parse(markdown).firstChild

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun codeBlockArrow(fonts: FontSet): List<Int> {
        val markwon = markwonFor(fonts)
        val entry = FencedCodeBlockEntry(context, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "```kotlin\nval f = { x -> x }\n```") as FencedCodeBlock)
        return arrowGlyphs(holder.codeView)
    }

    private fun inlineCodeArrow(fonts: FontSet): List<Int> {
        val markwon = markwonFor(fonts)
        val entry = ProseBlockEntry(context, ReaderWords.ENGLISH, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "Map `a -> b` here."))
        return arrowGlyphs(holder.textView)
    }

    private fun tableCellArrow(fonts: FontSet): List<Int> {
        val markwon = markwonFor(fonts)
        val entry = TableBlockEntry(context, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "| Map |\n|---|\n| `a -> b` |") as TableBlock)
        return arrowGlyphs(textViews(holder.itemView).single { ARROW in it.text })
    }

    @Test
    fun `turning ligatures off shapes JetBrains Mono's arrow as two characters`() {
        val on = glyphs(jetBrainsPaint(null))
        val off = glyphs(jetBrainsPaint(CODE_LIGATURES_OFF))

        assertNotEquals("the arrow is a ligature by default", off, on)
        assertEquals("one glyph per character", 2, off.size)
        assertEquals("the hyphen as on its own", glyphs(jetBrainsPaint(null), "-"), off.take(1))
        assertEquals("the greater-than as on its own", glyphs(jetBrainsPaint(null), ">"), off.drop(1))
    }

    @Test
    fun `a code block draws ligatures only when they are on`() {
        assertEquals(glyphs(jetBrainsPaint(null)), codeBlockArrow(ligaturesOn))
        assertEquals(glyphs(jetBrainsPaint(CODE_LIGATURES_OFF)), codeBlockArrow(ligaturesOff))
    }

    @Test
    fun `inline code draws ligatures only when they are on`() {
        assertEquals(glyphs(jetBrainsPaint(null)), inlineCodeArrow(ligaturesOn))
        assertEquals(glyphs(jetBrainsPaint(CODE_LIGATURES_OFF)), inlineCodeArrow(ligaturesOff))
    }

    @Test
    fun `inline code in a table cell draws ligatures only when they are on`() {
        assertEquals(glyphs(jetBrainsPaint(null)), tableCellArrow(ligaturesOn))
        assertEquals(glyphs(jetBrainsPaint(CODE_LIGATURES_OFF)), tableCellArrow(ligaturesOff))
    }

    @Test
    fun `the front matter card keeps reading-font ligatures after a code block without them`() {
        val classic = { features: String? ->
            TextPaint().apply {
                typeface = ResourcesCompat.getFont(context, ligaturesOff.readingRegular)
                textSize = TEXT_SIZE_PX
                fontFeatureSettings = features
            }
        }
        assertNotEquals(
            "precondition: the reading font joins fi",
            glyphs(classic(CODE_LIGATURES_OFF), FI),
            glyphs(classic(null), FI),
        )
        val markwon = markwonFor(ligaturesOff)
        val code = FencedCodeBlockEntry(context, fontSet = ligaturesOff)
        val holder = code.createHolder(inflater, FrameLayout(context))
        code.bindHolder(markwon, holder, block(markwon, "```kotlin\nval f = { x -> x }\n```") as FencedCodeBlock)

        val yaml = FencedCodeBlock().apply {
            info = "yaml"
            literal = "title: The ${FI}rst\n"
        }
        FrontmatterBlockEntry(context, fontSet = ligaturesOff).bindHolder(markwon, holder, yaml)

        val card = holder.codeView
        assertEquals(glyphs(classic(null), FI), glyphs(paintAt(card, card.text.indexOf(FI)), FI))
    }

    @Test
    fun `ligatures on and off have their own reader instances`() {
        assertSame("on is the default instance", renderer.markwon, markwonFor(ligaturesOn))
        val off = markwonFor(ligaturesOff)
        assertNotSame(renderer.markwon, off)
        assertSame("built once", off, markwonFor(ligaturesOff))
        assertNotSame(
            "a scaled instance too",
            renderer.markwonFor(DarkColorScheme, 1.2f, ligaturesOn),
            renderer.markwonFor(DarkColorScheme, 1.2f, ligaturesOff),
        )
    }

    private companion object {
        const val ARROW = "->"
        const val FI = "fi"
        const val TEXT_SIZE_PX = 40f
    }
}
