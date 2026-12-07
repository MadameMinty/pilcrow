// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.markdown

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.rendering.buildPilcrowMarkwon
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.Text
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** F51: which paragraphs start indented, by the printed-book rule, on the reader's own parse. */
@RunWith(RobolectricTestRunner::class)
class FirstLineIndentTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val markwon = buildPilcrowMarkwon(context)

    private fun blocks(markdown: String): List<Node> = buildList {
        var node = markwon.parse(markdown).firstChild
        while (node != null) {
            add(node)
            node = node.next
        }
    }

    /** The first word of each indented paragraph of [markdown]. */
    private fun indented(markdown: String): List<String> {
        val blocks = blocks(markdown)
        val set = FirstLineIndent.paragraphs(blocks)
        return blocks.filter { it in set }.map { ((it as Paragraph).firstChild as Text).literal.substringBefore(' ') }
    }

    @Test
    fun `every paragraph but the first of a section`() {
        assertEquals(listOf("two", "three"), indented("one\n\ntwo\n\nthree\n"))
    }

    @Test
    fun `a heading, a rule or front matter starts a section`() {
        assertEquals(
            listOf("b2", "c2"),
            indented("---\nk: v\n---\n\na1\n\n# H\n\nb1\n\nb2\n\n---\n\nc1\n\nc2\n"),
        )
    }

    @Test
    fun `a paragraph after a list, a quote or code is indented`() {
        assertEquals(listOf("b", "c", "d"), indented("a\n\n- item\n\nb\n\n> q\n\nc\n\n```\nx\n```\n\nd\n"))
    }

    @Test
    fun `an HTML block starts a section`() {
        assertEquals(emptyList<String>(), indented("<details>\n<summary>S</summary>\n\nfirst\n\n</details>\n\nnext\n"))
    }

    @Test
    fun `a paragraph of images alone is not indented`() {
        val blocks = blocks("a\n\n![x](x.png)\n\nb\n")
        val set = FirstLineIndent.paragraphs(blocks)
        assertEquals(listOf(false, false, true), blocks.map { it in set })
    }

    @Test
    fun `a later piece of a split paragraph is not indented, its first piece is`() {
        val blocks = blocks("a\n\nb\n\nc\n")
        val seams = ParagraphSeams(continuesPrevious = listOf(blocks[2]), continuesNext = listOf(blocks[1]))
        val set = FirstLineIndent.paragraphs(blocks, seams)
        assertEquals(listOf(false, true, false), blocks.map { it in set })
    }
}
