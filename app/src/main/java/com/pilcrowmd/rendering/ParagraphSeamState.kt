// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import com.pilcrowmd.domain.markdown.FirstLineIndent
import com.pilcrowmd.domain.markdown.ParagraphSeams
import org.commonmark.node.Node

/**
 * How the shown document's paragraphs are drawn, read by [ProseBlockEntry] at bind time: where a split
 * paragraph's pieces meet (M-328), drawn with no gap, and which paragraphs start indented (F51). The
 * reader loads it with each model, like [DetailsState]; empty until then.
 */
class ParagraphSeamState {
    var seams: ParagraphSeams = ParagraphSeams.NONE

    /** The paragraphs whose first line is indented ([FirstLineIndent]); none with the setting off. */
    var indented: Set<Node> = emptySet()
}
