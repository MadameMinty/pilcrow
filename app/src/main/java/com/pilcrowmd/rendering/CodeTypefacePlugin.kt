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
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.IndentedCodeBlock

/**
 * Draws code blocks in [face], the chosen code font, with [features] (null: the font's
 * own, ligatures included; see [com.pilcrowmd.ui.theme.codeFontFeatures]). Markwon's code spans set the
 * system monospace on the paint, over the TextView's own typeface; these do the same and then set
 * [face], so colors and sizes stay Markwon's. The theme's `codeTypeface` is not used: with it set,
 * Markwon drops the smaller size of inline code. Inline code takes [face] from [InlineCodePlugin].
 */
internal class CodeTypefacePlugin(private val face: Typeface, private val features: String? = null) :
    AbstractMarkwonPlugin() {
    override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
        val block = SpanFactory { configuration, _ -> FacedCodeBlockSpan(configuration.theme(), face, features) }
        builder.setFactory(FencedCodeBlock::class.java, block)
        builder.setFactory(IndentedCodeBlock::class.java, block)
    }
}

/** Markwon's code block span, drawn in [face] with [features]. */
internal class FacedCodeBlockSpan(
    theme: MarkwonTheme,
    private val face: Typeface,
    private val features: String? = null,
) : CodeBlockSpan(theme) {
    override fun updateMeasureState(p: TextPaint) {
        super.updateMeasureState(p)
        p.applyCodeFont(face, features)
    }

    override fun updateDrawState(ds: TextPaint) {
        super.updateDrawState(ds)
        ds.applyCodeFont(face, features)
    }
}

internal fun TextPaint.applyCodeFont(face: Typeface, features: String?) {
    typeface = face
    if (features != null) fontFeatureSettings = features
}
