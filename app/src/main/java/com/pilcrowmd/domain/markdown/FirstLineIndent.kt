// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.markdown

import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.Image
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak

/**
 * F51, the printed-book rule: which paragraphs start with their first line indented.
 *
 * Every top-level paragraph of prose, except the first of a section: at the top, or after a heading,
 * a thematic break, front matter or an HTML block (a `<details>` header is one). Never the second or
 * later piece of a split paragraph, and never a paragraph of images alone. Lists, quotes, callouts,
 * tables, headings and code are other blocks, so they are never indented.
 */
object FirstLineIndent {

    /** The indent, as a multiple of the text size. */
    const val EMS = 1.5f

    /** The paragraphs among [blocks], the document's top-level blocks in order, that start indented. */
    fun paragraphs(blocks: List<Node>, seams: ParagraphSeams = ParagraphSeams.NONE): Set<Node> {
        val indented = identitySet<Node>()
        var previous: Node? = null
        for (block in blocks) {
            val opensPiece = block is Paragraph && !seams.continuesPrevious(block)
            if (opensPiece && hasProse(block as Paragraph) && continuesSection(previous)) indented += block
            previous = block
        }
        return indented
    }

    /** Whether a paragraph after [previous] is not the first of its section. */
    private fun continuesSection(previous: Node?): Boolean = when (previous) {
        null, is Heading, is ThematicBreak, is HtmlBlock -> false
        is FencedCodeBlock -> !previous.isFrontmatter()
        else -> true
    }

    /** Whether [paragraph] holds text, not only images and line breaks. */
    private fun hasProse(paragraph: Paragraph): Boolean {
        var child = paragraph.firstChild
        while (child != null) {
            when (child) {
                is Image, is SoftLineBreak, is HardLineBreak -> Unit
                is Text -> if (child.literal.isNotBlank()) return true
                else -> return true
            }
            child = child.next
        }
        return false
    }

    private fun <T> identitySet(): MutableSet<T> = java.util.Collections.newSetFromMap(java.util.IdentityHashMap())
}
