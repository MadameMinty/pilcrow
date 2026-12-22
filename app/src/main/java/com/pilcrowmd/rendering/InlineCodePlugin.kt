// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.graphics.Typeface
import android.text.TextPaint
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonSpansFactory
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.core.spans.CodeSpan
import org.commonmark.node.Code

/**
 * Inline code, `` `x` `` and the `<code>` and `<kbd>` tags alike (they reuse this factory): text in
 * [textColor] and [face] (null: the system monospace) with [features], on a chip of [background] with
 * [cornerRadius] corners, in pixels. Fenced and indented code blocks keep Markwon's code text colour;
 * an HTML `<pre><code>` block is inline code here, a chip per line.
 *
 * The chip is a [TextBoxSpan], drawn from the code font's ascent to its descent, so it is even above
 * and below the text. Markwon's own chip fills the whole line box, and the reader's lines carry their
 * extra leading at the bottom of all but a paragraph's last line, so it sat low and reached the next line.
 * Registered after `CorePlugin`, whose inline code factory it replaces.
 */
internal class InlineCodePlugin(
    private val background: Int,
    private val textColor: Int,
    private val cornerRadius: Float,
    private val face: Typeface? = null,
    private val features: String? = null,
) : AbstractMarkwonPlugin() {
    override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
        builder.setFactory(Code::class.java) { configuration, _ ->
            arrayOf<Any>(
                InlineCodeSpan(configuration.theme(), textColor, face, features),
                TextBoxSpan(background, cornerRadius, beneath = true),
            )
        }
    }

    companion object {
        /** The chip's corner radius. */
        const val CORNER_RADIUS_DP = 2f
    }
}

/** Markwon's inline code span, in [textColor] and [face] with [features], without its line-box fill. */
internal class InlineCodeSpan(
    theme: MarkwonTheme,
    private val textColor: Int,
    private val face: Typeface?,
    private val features: String?,
) : CodeSpan(theme) {
    override fun updateMeasureState(p: TextPaint) {
        super.updateMeasureState(p)
        face?.let { p.applyCodeFont(it, features) }
    }

    override fun updateDrawState(ds: TextPaint) {
        super.updateDrawState(ds)
        face?.let { ds.applyCodeFont(it, features) }
        ds.color = textColor
        // The chip is the TextBoxSpan's.
        ds.bgColor = 0
    }
}
