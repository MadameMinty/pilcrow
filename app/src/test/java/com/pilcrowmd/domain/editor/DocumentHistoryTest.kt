// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which document the shared undo history belongs to, and what a switch of editor keeps. */
class DocumentHistoryTest {

    private val a = Any()
    private val b = Any()

    private fun DocumentHistory.edit(start: Int, before: String, after: String, text: String) {
        steps.record(start, before, after)
        edited(text)
    }

    @Test
    fun `the same document shown again with the text it had keeps its steps`() {
        val h = DocumentHistory()
        h.show(a, "one")
        h.edit(3, "", " two", "one two")
        h.show(a, "one two")
        assertTrue(h.steps.canUndo)
        assertEquals(TextHistory.Change(3, " two", ""), h.steps.undo())
    }

    @Test
    fun `another document starts over`() {
        val h = DocumentHistory()
        h.show(a, "one")
        h.edit(3, "", " two", "one two")
        h.show(b, "one two")
        assertFalse(h.steps.canUndo)
    }

    @Test
    fun `no document never keeps steps`() {
        val h = DocumentHistory()
        h.show(null, "one")
        h.edit(3, "", " two", "one two")
        h.show(null, "one two")
        assertFalse(h.steps.canUndo)
    }

    @Test
    fun `a text changed elsewhere is one more step, after the ones before it`() {
        val h = DocumentHistory()
        h.show(a, "- [ ] a")
        h.edit(7, "", "b", "- [ ] ab")
        h.show(a, "- [x] ab")
        assertEquals(TextHistory.Change(3, "x", " "), h.steps.undo())
        assertEquals(TextHistory.Change(7, "b", ""), h.steps.undo())
        assertFalse(h.steps.canUndo)
    }
}
