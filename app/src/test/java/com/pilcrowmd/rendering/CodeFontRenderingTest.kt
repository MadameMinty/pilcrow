// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.content.Context
import android.graphics.Typeface
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.markdown.ReaderWords
import com.pilcrowmd.ui.theme.CodeFont
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import io.noties.markwon.Markwon
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The reading font and the code font are chosen apart: code in the reader (code blocks, indented code,
 * inline code, also in a table cell) draws in the code font, the text around it in the reading font. Each
 * case runs a mixed choice both ways, so neither font can be the one a set happened to come with.
 */
@RunWith(RobolectricTestRunner::class)
class CodeFontRenderingTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val renderer = warmedMarkwonRenderer(context)
    private val inflater = LayoutInflater.from(context)

    private fun face(res: Int): Typeface = ResourcesCompat.getFont(context, res)!!

    private fun markwonFor(fonts: FontSet): Markwon = renderer.markwonFor(DarkColorScheme, 1f, fonts.monoRegular)

    /** The typeface and size the text at [index] of [view] is measured with, after its spans. */
    private fun paintAt(view: TextView, index: Int): TextPaint {
        // Robolectric's copy constructor leaves the typeface behind, so it is copied by hand.
        val paint = TextPaint(view.paint).apply { typeface = view.paint.typeface }
        val text = view.text as? Spanned ?: return paint
        text.getSpans(index, index + 1, MetricAffectingSpan::class.java).forEach { it.updateMeasureState(paint) }
        return paint
    }

    private fun faceOf(view: TextView, word: String): Typeface? {
        val at = view.text.indexOf(word)
        check(at >= 0) { "\"$word\" not in \"${view.text}\"" }
        return paintAt(view, at).typeface
    }

    private fun block(markwon: Markwon, markdown: String): Node = markwon.parse(markdown).firstChild

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun mixes(): List<FontSet> = listOf(
        FontSets.CLASSIC.withCode(CodeFonts.IBM_PLEX_MONO),
        FontSets.BOOK.withCode(CodeFonts.JETBRAINS_MONO),
    )

    @Test
    fun `a code block draws in the code font`() = mixes().forEach { fonts ->
        val markwon = markwonFor(fonts)
        val entry = FencedCodeBlockEntry(context, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "```kotlin\nval answer = 42\n```") as FencedCodeBlock)

        assertSame(fonts.toString(), face(fonts.monoRegular), faceOf(holder.codeView, "answer"))
    }

    @Test
    fun `inline code draws in the code font and the text around it in the reading font`() = mixes().forEach { fonts ->
        val markwon = markwonFor(fonts)
        val entry = ProseBlockEntry(context, ReaderWords.ENGLISH, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "Call `launch()` now."))

        assertSame(fonts.toString(), face(fonts.monoRegular), faceOf(holder.textView, "launch"))
        assertSame(fonts.toString(), face(fonts.readingRegular), faceOf(holder.textView, "Call"))
    }

    @Test
    fun `indented code draws in the code font`() = mixes().forEach { fonts ->
        val markwon = markwonFor(fonts)
        val entry = ProseBlockEntry(context, ReaderWords.ENGLISH, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "    val indented = 1\n"))

        assertSame(fonts.toString(), face(fonts.monoRegular), faceOf(holder.textView, "indented"))
    }

    @Test
    fun `inline code in a table cell draws in the code font`() = mixes().forEach { fonts ->
        val markwon = markwonFor(fonts)
        val entry = TableBlockEntry(context, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "| Name |\n|---|\n| `cell()` text |") as TableBlock)
        val cell = textViews(holder.itemView).single { "cell()" in it.text }

        assertSame(fonts.toString(), face(fonts.monoRegular), faceOf(cell, "cell"))
        assertSame(fonts.toString(), face(fonts.readingRegular), faceOf(cell, "text"))
    }

    @Test
    fun `inline code keeps its smaller size`() {
        val fonts = FontSets.CLASSIC.withCode(CodeFonts.IBM_PLEX_MONO)
        val markwon = markwonFor(fonts)
        val entry = ProseBlockEntry(context, ReaderWords.ENGLISH, fontSet = fonts)
        val holder = entry.createHolder(inflater, FrameLayout(context))
        entry.bindHolder(markwon, holder, block(markwon, "Call `launch()` now."))
        val text = holder.textView.text.toString()

        val prose = paintAt(holder.textView, text.indexOf("Call")).textSize
        val code = paintAt(holder.textView, text.indexOf("launch")).textSize
        assertEquals(prose * MARKWON_INLINE_CODE_RATIO, code, 0.01f)
    }

    @Test
    fun `each code font has its own reader instance`() {
        val jetBrains = renderer.markwonFor(DarkColorScheme, 1f, CodeFonts.JETBRAINS_MONO.regular)
        val plex = renderer.markwonFor(DarkColorScheme, 1f, CodeFonts.IBM_PLEX_MONO.regular)

        assertSame("the default is JetBrains Mono's", renderer.markwon, jetBrains)
        assertSame("the default is JetBrains Mono's", jetBrains, renderer.markwonFor(DarkColorScheme))
        assertNotSame(jetBrains, plex)
        assertSame("built once", plex, renderer.markwonFor(DarkColorScheme, 1f, CodeFonts.IBM_PLEX_MONO.regular))
        assertCodeFont(
            CodeFonts.IBM_PLEX_MONO,
            renderer.markwonFor(DarkColorScheme, 1.2f, CodeFonts.IBM_PLEX_MONO.regular),
        )
        assertCodeFont(CodeFonts.JETBRAINS_MONO, renderer.markwonFor(DarkColorScheme, 1.2f))
    }

    @Test
    fun `a code font's full-size instance outlasts a pinch session`() {
        val plex = renderer.markwonFor(DarkColorScheme, 1f, CodeFonts.IBM_PLEX_MONO.regular)
        PINCHED_SCALES.forEach { renderer.markwonFor(DarkColorScheme, it, CodeFonts.IBM_PLEX_MONO.regular) }

        assertSame("not rebuilt", plex, renderer.markwonFor(DarkColorScheme, 1f, CodeFonts.IBM_PLEX_MONO.regular))
    }

    private fun assertCodeFont(code: CodeFont, markwon: Markwon) {
        val view = TextView(context)
        markwon.setParsedMarkdown(view, markwon.render(markwon.parse("`x`")))
        assertSame(code.id, face(code.regular), faceOf(view, "x"))
    }

    private companion object {
        // Markwon's inline code size: 87% of the text around it (MarkwonTheme.applyCodeTextStyle).
        const val MARKWON_INLINE_CODE_RATIO = 0.87f

        // More sizes than the reader keeps besides 100%.
        val PINCHED_SCALES = listOf(0.85f, 1.15f, 1.3f, 1.45f, 1.6f)
    }
}
