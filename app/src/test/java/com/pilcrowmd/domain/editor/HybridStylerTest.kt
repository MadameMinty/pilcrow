// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

import com.pilcrowmd.domain.editor.HybridStyle.BLANK
import com.pilcrowmd.domain.editor.HybridStyle.BOLD
import com.pilcrowmd.domain.editor.HybridStyle.BOLD_ITALIC
import com.pilcrowmd.domain.editor.HybridStyle.CODE
import com.pilcrowmd.domain.editor.HybridStyle.CODE_BLOCK
import com.pilcrowmd.domain.editor.HybridStyle.CODE_FENCE
import com.pilcrowmd.domain.editor.HybridStyle.HEADING_MARKER
import com.pilcrowmd.domain.editor.HybridStyle.HEADING_TEXT
import com.pilcrowmd.domain.editor.HybridStyle.ITALIC
import com.pilcrowmd.domain.editor.HybridStyle.LINK_TEXT
import com.pilcrowmd.domain.editor.HybridStyle.LINK_URL
import com.pilcrowmd.domain.editor.HybridStyle.LIST_MARKER
import com.pilcrowmd.domain.editor.HybridStyle.MARKER
import com.pilcrowmd.domain.editor.HybridStyle.META
import com.pilcrowmd.domain.editor.HybridStyle.QUOTE_MARKER
import com.pilcrowmd.domain.editor.HybridStyle.RULE
import com.pilcrowmd.domain.editor.HybridStyle.STRIKETHROUGH
import com.pilcrowmd.domain.editor.HybridStyle.TABLE
import com.pilcrowmd.domain.editor.HybridStyle.TASK_CHECKED
import com.pilcrowmd.domain.editor.HybridStyle.TASK_UNCHECKED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hybrid mode's styles: the text stays, the runs say how each piece is drawn. */
class HybridStylerTest {

    /** The styled pieces as `STYLE:text`, in order of start, so a case reads as the Markdown does. */
    private fun pieces(text: String, from: Int = 0, to: Int = text.length): List<String> =
        HybridStyler.runs(text, from, to).sortedWith(compareBy({ it.start }, { -it.end }))
            .map { "${it.style}${if (it.level > 0) it.level else ""}:${text.substring(it.start, it.end)}" }

    @Test
    fun `an ATX heading has muted hashes and sized words`() {
        assertEquals(listOf("HEADING_MARKER2:## ", "HEADING_TEXT2:Title"), pieces("## Title"))
    }

    @Test
    fun `closing hashes are markers too`() {
        assertEquals(listOf("HEADING_MARKER1:# ", "HEADING_TEXT1:Title", "HEADING_MARKER1:##"), pieces("# Title ##"))
    }

    @Test
    fun `a bare hash line is a heading with no words`() {
        assertEquals(listOf("HEADING_MARKER1:#"), pieces("#"))
        assertEquals(listOf("HEADING_MARKER3:###"), pieces("### "))
    }

    @Test
    fun `a hash without a space is not a heading`() {
        assertEquals(emptyList<String>(), pieces("#hashtag"))
    }

    @Test
    fun `bold inside a heading keeps both styles`() {
        assertEquals(
            listOf("HEADING_MARKER1:# ", "HEADING_TEXT1:a **b**", "MARKER:**", "BOLD:b", "MARKER:**"),
            pieces("# a **b**"),
        )
    }

    @Test
    fun `emphasis delimiters are markers and the words take the style`() {
        assertEquals(listOf("MARKER:**", "BOLD:bold", "MARKER:**"), pieces("**bold**"))
        assertEquals(listOf("MARKER:*", "ITALIC:it", "MARKER:*"), pieces("*it*"))
        assertEquals(listOf("MARKER:_", "ITALIC:it", "MARKER:_"), pieces("_it_"))
        assertEquals(listOf("MARKER:***", "BOLD_ITALIC:both", "MARKER:***"), pieces("***both***"))
        assertEquals(listOf("MARKER:~~", "STRIKETHROUGH:gone", "MARKER:~~"), pieces("~~gone~~"))
    }

    @Test
    fun `an underscore inside a word is not emphasis`() {
        assertEquals(emptyList<String>(), pieces("snake_case_name"))
    }

    @Test
    fun `an opener followed by a space, or with no closer, styles nothing`() {
        assertEquals(emptyList<String>(), pieces("a * b * c"))
        assertEquals(emptyList<String>(), pieces("**never closed"))
    }

    @Test
    fun `nested emphasis styles both layers`() {
        val styles = HybridStyler.runs("**a *b* c**").map { it.style }
        assertTrue(BOLD in styles)
        assertTrue(ITALIC in styles)
    }

    @Test
    fun `a code span is code between markers and hides the delimiters inside it`() {
        assertEquals(listOf("MARKER:`", "CODE:a **b**", "MARKER:`"), pieces("`a **b**`"))
        assertEquals(listOf("MARKER:``", "CODE:a ` b", "MARKER:``"), pieces("``a ` b``"))
    }

    @Test
    fun `an unclosed backtick is plain text`() {
        assertEquals(emptyList<String>(), pieces("a ` b"))
    }

    @Test
    fun `a link has marked brackets, link words and a muted destination`() {
        assertEquals(
            listOf("MARKER:[", "LINK_TEXT:text", "MARKER:](", "LINK_URL:https://x.y", "MARKER:)"),
            pieces("[text](https://x.y)"),
        )
    }

    @Test
    fun `an image marks its bang with the bracket`() {
        assertEquals(
            listOf("MARKER:![", "LINK_TEXT:alt", "MARKER:](", "LINK_URL:a.png", "MARKER:)"),
            pieces("![alt](a.png)"),
        )
    }

    @Test
    fun `an autolink is a link between angle markers`() {
        assertEquals(listOf("MARKER:<", "LINK_TEXT:https://x.y", "MARKER:>"), pieces("<https://x.y>"))
        assertEquals(emptyList<String>(), pieces("a <b> c"))
    }

    @Test
    fun `brackets without a destination are plain text`() {
        assertEquals(emptyList<String>(), pieces("[not a link] here"))
    }

    @Test
    fun `list markers and task boxes`() {
        assertEquals(listOf("LIST_MARKER:-", "TASK_UNCHECKED:[ ]"), pieces("- [ ] todo"))
        assertEquals(listOf("LIST_MARKER:1.", "TASK_CHECKED:[x]"), pieces("1. [x] done"))
        assertEquals(listOf("LIST_MARKER:*", "MARKER:**", "BOLD:b", "MARKER:**"), pieces("* **b**"))
    }

    @Test
    fun `a bullet needs a space after it`() {
        assertEquals(emptyList<String>(), pieces("-not a list"))
    }

    @Test
    fun `quote markers, then the quoted line's own styles`() {
        assertEquals(listOf("QUOTE_MARKER:>", "QUOTE_MARKER:>", "LIST_MARKER:-"), pieces("> > - a"))
        assertEquals(listOf("QUOTE_MARKER:>", "HEADING_MARKER1:# ", "HEADING_TEXT1:h"), pieces("> # h"))
    }

    @Test
    fun `thematic breaks are rules, even with spaces`() {
        assertEquals(listOf("RULE:---"), pieces("---"))
        assertEquals(listOf("RULE:* * *"), pieces("* * *"))
        assertEquals(listOf("RULE:___"), pieces("___"))
    }

    @Test
    fun `a fenced block is a fence, code lines and a fence`() {
        assertEquals(
            listOf("CODE_FENCE:```kotlin", "CODE_BLOCK:val **x** = 1", "CODE_FENCE:```"),
            pieces("```kotlin\nval **x** = 1\n```"),
        )
    }

    @Test
    fun `a shorter closing fence does not close, a longer one does`() {
        assertEquals(
            listOf("CODE_FENCE:````", "CODE_BLOCK:```", "CODE_BLOCK:x", "CODE_FENCE:`````"),
            pieces("````\n```\nx\n`````"),
        )
    }

    @Test
    fun `an unclosed fence runs to the end`() {
        assertEquals(listOf("CODE_FENCE:~~~", "CODE_BLOCK:# not a heading"), pieces("~~~\n# not a heading"))
    }

    @Test
    fun `a backtick fence with a backtick in its info string is not a fence`() {
        assertEquals(listOf("MARKER:```", "CODE:a", "MARKER:```"), pieces("```a```"))
    }

    @Test
    fun `table rows are code-font rows with marked pipes`() {
        assertEquals(listOf("TABLE:| a | b |", "MARKER:|", "MARKER:|", "MARKER:|"), pieces("| a | b |"))
        assertEquals(listOf("TABLE:|---|---|", "MARKER:|", "MARKER:|", "MARKER:|"), pieces("|---|---|"))
    }

    @Test
    fun `front matter is meta line by line, and only at the very start`() {
        assertEquals(listOf("META:---", "META:title: x", "META:---", "RULE:---"), pieces("---\ntitle: x\n---\n---"))
        assertEquals(listOf("BLANK1:\n", "RULE:---"), pieces("\n---"))
    }

    @Test
    fun `a setext underline makes the line above a heading`() {
        assertEquals(listOf("HEADING_TEXT1:Title", "HEADING_MARKER1:==="), pieces("Title\n==="))
        assertEquals(listOf("HEADING_TEXT2:Title", "HEADING_MARKER2:---"), pieces("Title\n---"))
    }

    @Test
    fun `dashes after a list item or a blank line are a rule`() {
        assertEquals(listOf("LIST_MARKER:-", "RULE:---"), pieces("- a\n---"))
        assertEquals(listOf("BLANK1:\n", "RULE:---"), pieces("\n---"))
    }

    @Test
    fun `escaped delimiters style nothing`() {
        assertEquals(emptyList<String>(), pieces("\\*not italic\\*"))
    }

    @Test
    fun `no run is empty`() {
        val text = "# \n**\n- \n[]()\n``\n|\n"
        assertTrue(HybridStyler.runs(text).all { it.end > it.start })
    }

    @Test
    fun `a range styles only the lines it touches but sees the fence above`() {
        val text = "```\ncode\n```\nafter **b**"
        val codeLine = text.indexOf("code")
        assertEquals(listOf("CODE_BLOCK:code"), pieces(text, codeLine, codeLine + 4))
        val after = text.indexOf("after")
        assertEquals(listOf("MARKER:**", "BOLD:b", "MARKER:**"), pieces(text, after, text.length))
    }

    @Test
    fun `a range on an empty line styles that line alone and does not throw`() {
        assertEquals(listOf("BLANK:\n"), pieces("a\n\nb", 2, 2))
    }

    @Test
    fun `a blank line takes its newline, a line of spaces too, the last line nothing`() {
        assertEquals(listOf("BLOCK_END:\n", "BLANK:\n", "BLANK:  \n"), pieces("a\n\n  \nb\n"))
        assertEquals(emptyList<String>(), pieces("a\n"))
    }

    private fun blanks(text: String, from: Int = 0, to: Int = text.length): List<Int> =
        HybridStyler.runs(text, from, to).filter { it.style == BLANK }.map { it.level }

    @Test
    fun `a blank line counts the list items, quotes and rules next to it`() {
        assertEquals(listOf(0), blanks("para\n\npara"))
        assertEquals(listOf(0, 0), blanks("# Heading\n\n| a |\n\n```\ncode\n```"))
        assertEquals(listOf(1, 1), blanks("para\n\n- item\n\npara"))
        assertEquals(listOf(1, 1), blanks("# Heading\n\n1. item\n\n## Heading"))
        assertEquals(listOf(1, 1), blanks("para\n\n> quote\n\npara"))
        assertEquals(listOf(1, 1), blanks("para\n\n***\n\npara"))
        assertEquals(listOf(2, 2), blanks("- item\n\n> quote\n\n---\n"))
        assertEquals(listOf(1), blanks("> # Quoted heading\n\npara"))
    }

    @Test
    fun `a blank line counts no neighbor that only looks like a list item or a rule`() {
        // A setext underline, the front matter's end, a code line, another blank line.
        assertEquals(listOf(0), blanks("Title\n---\n\npara"))
        assertEquals(listOf(0), blanks("---\nk: v\n---\n\npara"))
        assertEquals(listOf(0, 0), blanks("para\n\n```\n- code\n```\n\npara"))
        assertEquals(listOf(1, 0, 1), blanks("- item\n\n\n\n- item"))
    }

    @Test
    fun `a range that starts on a blank line still sees the line above it`() {
        val text = "- item\n\npara\n\n> quote"
        assertEquals(listOf(1), blanks(text, 7, 7))
        assertEquals(listOf(1), blanks(text, 13, 13))
    }

    @Test
    fun `the newline before a blank line ends a block`() {
        assertEquals(listOf("BLOCK_END:\n", "BLANK:\n"), pieces("a\nb\n\nc"))
        // Not before the text's last line, which is no gap, and not inside a code block.
        assertEquals(emptyList<String>(), pieces("a\n").filter { it.startsWith("BLOCK_END") })
        assertEquals(emptyList<String>(), pieces("```\na\n\nb\n```").filter { it.startsWith("BLOCK_END") })
    }

    @Test
    fun `an empty line inside a code block is code, not a gap`() {
        assertEquals(listOf("CODE_FENCE:```", "CODE_BLOCK:\n", "CODE_FENCE:```"), pieces("```\n\n```"))
    }

    @Test
    fun `every style has a home`() {
        val text = "---\nk: v\n---\n# H **b** *i* ***bi*** ~~s~~ `c` [t](u) <https://a>\n" +
            "- [ ] a\n- [x] b\n> q\n|a|\n---\n```\nx\n```\n\nend"
        val styles = HybridStyler.runs(text).map { it.style }.toSet()
        val expected = setOf(
            META, HEADING_MARKER, HEADING_TEXT, MARKER, BOLD, ITALIC, BOLD_ITALIC, STRIKETHROUGH, CODE,
            LINK_TEXT, LINK_URL, LIST_MARKER, TASK_UNCHECKED, TASK_CHECKED, QUOTE_MARKER, TABLE, RULE,
            CODE_FENCE, CODE_BLOCK, BLANK,
        )
        assertEquals(expected, styles)
        assertFalse(styles.isEmpty())
    }

    @Test
    fun `styling from a line, given the fence open there, equals styling from the top`() {
        val text = "---\nk: v\n---\n# H\n\npara\n===\n\n```kotlin\ncode\n\n~~~\n```\nafter\n\n" +
            "~~~~\nx\n```\n~~~~\n- [ ] t\n"
        val starts = listOf(0) + text.indices.filter { text[it] == '\n' && it + 1 < text.length }.map { it + 1 }
        // The fence open at each line start, as a caller keeps it: from the code line just before it.
        val whole = HybridStyler.style(text, 0, text.length).runs
        fun fenceAt(lineStart: Int): OpenFence? = whole
            .filter { it.style == CODE_BLOCK || it.style == CODE_FENCE }
            .lastOrNull { it.start < lineStart }
            ?.takeIf { run -> text.indexOf('\n', run.end - 1).let { it >= 0 && it + 1 == lineStart } }
            ?.fenceAfter
        starts.forEachIndexed { index, from ->
            val readFrom = starts[(index - 2).coerceAtLeast(0)]
            val resumed = HybridStyler.style(text, from, text.length, readFrom, fenceAt(readFrom)).runs
            assertEquals("from line $index", HybridStyler.runs(text, from, text.length), resumed)
        }
    }

    @Test
    fun `a text starts set apart when its first line is a list item, a quote or a rule`() {
        listOf("- a\n\nb", "1. a", "- [ ] a", "> a", "> ```", "---\n\nb", "***", "* a").forEach {
            assertTrue(it, HybridStyler.startsSetApart(it))
        }
        listOf("a\n- b", "# a", "-", "```\n- a", "| a |", "", "\n- a", "---\nk: v\n---\n- a").forEach {
            assertFalse(it, HybridStyler.startsSetApart(it))
        }
    }

    @Test
    fun `the fence open after the last styled line is reported`() {
        val text = "a\n```\ncode\n```\nb"
        assertEquals(OpenFence('`', 3), HybridStyler.style(text, 0, text.indexOf("code")).fenceAtEnd)
        assertEquals(null, HybridStyler.style(text, 0, text.length).fenceAtEnd)
    }

    /** The first words of the lines [HybridStyler] marks as indented paragraph starts. */
    private fun indented(text: String, from: Int = 0, to: Int = text.length, readFrom: Int = 0): List<String> =
        HybridStyler.style(text, from, to, readFrom, indents = true).runs
            .filter { it.style == HybridStyle.PARAGRAPH_START }
            .map { text.substring(it.start, it.end).substringBefore(' ') }

    @Test
    fun `indents follow the reader's rule`() {
        val text = "---\nk: v\n---\n\na1\n\na2 more\nstill a2\n\n# H\n\nb1\n\n- item\n\nb2\n\n***\n\nc1\n\n" +
            "```\ncode\n```\nc2\n\nSetext\n===\n\nd1\n\n<div>\n\nd2\n\n  e\n\n> q\n\nf\n"
        assertEquals(listOf("a2", "b2", "c2", "f"), indented(text))
    }

    @Test
    fun `no indents unless asked for`() {
        val starts = HybridStyler.runs("a\n\nb").filter { it.style == HybridStyle.PARAGRAPH_START }
        assertEquals(emptyList<StyleRun>(), starts)
    }

    @Test
    fun `a line styled on its own reads the lines above it for its indent`() {
        val text = "# H\n\n\nb1\n\nb2\n"
        val b1 = text.indexOf("b1")
        val b2 = text.indexOf("b2")
        assertEquals(emptyList<String>(), indented(text, b1, b1, readFrom = b1))
        assertEquals(listOf("b2"), indented(text, b2, b2, readFrom = b2))
    }

    @Test
    fun `a paragraph's first line that a setext underline makes a heading is not indented`() {
        assertEquals(emptyList<String>(), indented("a\n\nTitle\n===\n"))
    }
}
