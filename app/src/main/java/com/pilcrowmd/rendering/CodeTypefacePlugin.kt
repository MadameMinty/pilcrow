// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.graphics.Typeface
import android.text.TextPaint
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonSpansFactory
import io.noties.markwon.SpanFactory
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.core.spans.CodeBlockSpan
import io.noties.markwon.core.spans.CodeSpan
import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.IndentedCodeBlock

/**
 * Draws inline code and code blocks in [face], the chosen code font. Markwon's code spans set the
 * system monospace on the paint, over the TextView's own typeface; these do the same and then set
 * [face], so colours and sizes stay Markwon's. The theme's `codeTypeface` is not used: with it set,
 * Markwon drops the smaller size of inline code.
 */
internal class CodeTypefacePlugin(private val face: Typeface) : AbstractMarkwonPlugin() {
    override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
        builder.setFactory(Code::class.java) { configuration, _ -> FacedCodeSpan(configuration.theme(), face) }
        val block = SpanFactory { configuration, _ -> FacedCodeBlockSpan(configuration.theme(), face) }
        builder.setFactory(FencedCodeBlock::class.java, block)
        builder.setFactory(IndentedCodeBlock::class.java, block)
    }
}

/** Markwon's inline code span, drawn in [face]. */
internal class FacedCodeSpan(theme: MarkwonTheme, private val face: Typeface) : CodeSpan(theme) {
    override fun updateMeasureState(p: TextPaint) {
        super.updateMeasureState(p)
        p.typeface = face
    }

    override fun updateDrawState(ds: TextPaint) {
        super.updateDrawState(ds)
        ds.typeface = face
    }
}

/** Markwon's code block span, drawn in [face]. */
internal class FacedCodeBlockSpan(theme: MarkwonTheme, private val face: Typeface) : CodeBlockSpan(theme) {
    override fun updateMeasureState(p: TextPaint) {
        super.updateMeasureState(p)
        p.typeface = face
    }

    override fun updateDrawState(ds: TextPaint) {
        super.updateDrawState(ds)
        ds.typeface = face
    }
}
