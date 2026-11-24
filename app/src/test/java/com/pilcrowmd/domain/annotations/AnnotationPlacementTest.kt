// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnotationPlacementTest {

    private val blocks = listOf("Heading", "The quick brown fox.", "A lazy dog sleeps.", "The end.")

    private fun annotate(blocks: List<String>, start: TextPoint, end: TextPoint): Annotation {
        val quote = ReaderSelectionRange(start, end).text { blocks.getOrNull(it) }
        return Annotation("a", start, end, quote, "note")
    }

    private fun place(annotation: Annotation, now: List<String>): ReaderSelectionRange? =
        AnnotationPlacement.place(listOf(annotation), now.size) { now.getOrNull(it) }.getValue("a")

    @Test
    fun `an unchanged document keeps the stored place`() {
        val a = annotate(blocks, TextPoint(1, 4), TextPoint(1, 9))
        assertEquals("quick", a.quote)
        assertEquals(a.range, place(a, blocks))
    }

    @Test
    fun `blocks added above move the annotation down with its text`() {
        val a = annotate(blocks, TextPoint(1, 4), TextPoint(1, 9))
        val now = listOf("New", "New too") + blocks
        assertEquals(ReaderSelectionRange(TextPoint(3, 4), TextPoint(3, 9)), place(a, now))
    }

    @Test
    fun `blocks removed above move it up`() {
        val a = annotate(blocks, TextPoint(2, 2), TextPoint(2, 6))
        assertEquals(ReaderSelectionRange(TextPoint(1, 2), TextPoint(1, 6)), place(a, blocks.drop(1)))
    }

    @Test
    fun `text typed before the quote in its block moves the offsets`() {
        val a = annotate(blocks, TextPoint(1, 4), TextPoint(1, 9))
        val now = blocks.toMutableList().also { it[1] = "Surely the quick brown fox." }
        assertEquals(ReaderSelectionRange(TextPoint(1, 11), TextPoint(1, 16)), place(a, now))
    }

    @Test
    fun `of two occurrences the one nearest the old offset is taken`() {
        val before = listOf("one two one two one")
        val a = annotate(before, TextPoint(0, 8), TextPoint(0, 11))
        val now = listOf("x one two one two one")
        assertEquals(ReaderSelectionRange(TextPoint(0, 10), TextPoint(0, 13)), place(a, now))
    }

    @Test
    fun `a selection across blocks follows a shift of whole blocks`() {
        val a = annotate(blocks, TextPoint(1, 10), TextPoint(2, 6))
        assertEquals("brown fox.\n\nA lazy", a.quote)
        val now = listOf("New") + blocks
        assertEquals(ReaderSelectionRange(TextPoint(2, 10), TextPoint(3, 6)), place(a, now))
    }

    @Test
    fun `a quote that is gone has no place`() {
        val a = annotate(blocks, TextPoint(1, 4), TextPoint(1, 9))
        val now = blocks.toMutableList().also { it[1] = "The slow brown fox." }
        assertNull(place(a, now))
    }

    @Test
    fun `a quote further away than the search reaches has no place`() {
        val a = annotate(blocks, TextPoint(1, 4), TextPoint(1, 9))
        val now = List(AnnotationPlacement.SEARCH_RADIUS + 1) { "filler" } + blocks
        assertNull(place(a, now))
    }

    @Test
    fun `a block with no text keeps its place while the block exists`() {
        val a = Annotation("a", TextPoint(2, 0), TextPoint(2, TextPoint.END), quote = "", note = "n")
        assertEquals(a.range, place(a, blocks))
        assertNull(place(a, blocks.take(2)))
    }
}
