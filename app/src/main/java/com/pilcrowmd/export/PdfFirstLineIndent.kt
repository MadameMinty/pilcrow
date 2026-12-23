// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.export

import com.pilcrowmd.domain.markdown.FirstLineIndent
import org.commonmark.node.Node

/** F51: marks the paragraphs of [nodes] to print indented, by the reader's rule; none when [on] is false. */
internal fun PdfContentLayoutBuilder.indentParagraphsOf(nodes: List<Node>, on: Boolean) {
    seams.indented = if (on) FirstLineIndent.paragraphs(nodes) else emptySet()
}
