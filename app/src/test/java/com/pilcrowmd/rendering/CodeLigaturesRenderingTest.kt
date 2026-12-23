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
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.NO_CODE_LIGATURES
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

    private val fonts = FontSets.CLASSIC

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

    private fun markwonFor(ligatures: Boolean): Markwon = renderer.markwonFor(DarkColorScheme, 1f, fonts, ligatures)

    private fun block(markwon: Markwon, markdown: String): Node = markwon.parse(markdown).firstChild

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun tableCellArrow(ligatures: Boolean): List<Int> {
        val markwon = markwonFor(ligatures)
        val entry = TableBlockEntry(context, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "| Map |\n|---|\n| `a -> b` |") as TableBlock)
        return arrowGlyphs(textViews(holder.itemView).single { ARROW in it.text })
    }

    @Test
    fun `inline code in a table cell draws ligatures only when they are on`() {
        assertEquals(glyphs(jetBrainsPaint(null)), tableCellArrow(ligatures = true))
        assertEquals(glyphs(jetBrainsPaint(NO_CODE_LIGATURES)), tableCellArrow(ligatures = false))
    }

    @Test
    fun `the front matter card keeps reading-font ligatures after a code block without them`() {
        val classic = { features: String? ->
            TextPaint().apply {
                typeface = ResourcesCompat.getFont(context, fonts.readingRegular)
                textSize = TEXT_SIZE_PX
                fontFeatureSettings = features
            }
        }
        assertNotEquals(
            "precondition: the reading font joins fi",
            glyphs(classic(NO_CODE_LIGATURES), FI),
            glyphs(classic(null), FI),
        )
        val markwon = markwonFor(ligatures = false)
        val code = FencedCodeBlockEntry(context, fontSet = fonts, codeLigatures = false)
        val holder = code.createHolder(inflater, FrameLayout(context))
        code.bindHolder(markwon, holder, block(markwon, "```kotlin\nval f = { x -> x }\n```") as FencedCodeBlock)

        val yaml = FencedCodeBlock().apply {
            info = "yaml"
            literal = "title: The ${FI}rst\n"
        }
        FrontmatterBlockEntry(context, fontSet = fonts).bindHolder(markwon, holder, yaml)

        val card = holder.codeView
        assertEquals(glyphs(classic(null), FI), glyphs(paintAt(card, card.text.indexOf(FI)), FI))
    }

    @Test
    fun `ligatures on and off have their own reader instances`() {
        assertSame("on is the default instance", renderer.markwon, markwonFor(ligatures = true))
        val off = markwonFor(ligatures = false)
        assertNotSame(renderer.markwon, off)
        assertSame("built once", off, markwonFor(ligatures = false))
        assertNotSame(
            "a scaled instance too",
            renderer.markwonFor(DarkColorScheme, 1.2f, fonts),
            renderer.markwonFor(DarkColorScheme, 1.2f, fonts, codeLigatures = false),
        )
    }

    private companion object {
        const val ARROW = "->"
        const val FI = "fi"
        const val TEXT_SIZE_PX = 40f
    }
}
