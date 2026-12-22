// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.text.Spanned
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonVisitor
import org.commonmark.node.Node
import java.util.TreeMap

/**
 * Adds a [TextBoxPainterSpan] per paragraph that holds a [TextBoxSpan] (`==marks==`, inline code chips),
 * as [TextBoxPainterSpan.cover] sets them. Register it LAST: plugins' `afterRender` run in registration
 * order, and `HtmlPlugin` sets the `<code>` and `<kbd>` chips in its own.
 */
internal class TextBoxPainterPlugin : AbstractMarkwonPlugin() {

    // Their place among the spans does not matter here: no code-block fill lies under a mark or a chip.
    override fun afterRender(node: Node, visitor: MarkwonVisitor) {
        val builder = visitor.builder()
        val paragraphs = TreeMap<Int, Int>()
        for (span in builder.getSpans(0, visitor.length())) {
            if (span.what is TextBoxSpan) TextBoxPainterSpan.addParagraphs(builder, span.start, span.end, paragraphs)
        }
        for ((start, end) in paragraphs) {
            builder.setSpan(TextBoxPainterSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
