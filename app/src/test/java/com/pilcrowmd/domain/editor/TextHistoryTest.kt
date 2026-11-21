// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The document undo history: a text box driven through it, with the steps a writer expects. */
class TextHistoryTest {

    /** A text with a history, edited the way the editor edits: every change recorded, undo applied back. */
    private class Box {
        val history = TextHistory()
        var text = ""

        fun replace(start: Int, end: Int, with: String) {
            history.record(start, text.substring(start, end), with)
            text = text.replaceRange(start, end, with)
        }

        fun type(s: String) = replace(text.length, text.length, s)

        fun backspace() = replace(text.length - 1, text.length, "")

        fun undo() = history.undo()?.let { apply(it) }

        fun redo() = history.redo()?.let { apply(it) }

        private fun apply(change: TextHistory.Change) {
            val present = text.substring(change.start, change.start + change.before.length)
            assertEquals("the change fits the text", change.before, present)
            text = text.replaceRange(change.start, change.start + change.before.length, change.after)
        }
    }

    @Test
    fun `nothing to undo or redo at first`() {
        val h = TextHistory()
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
        assertNull(h.undo())
        assertNull(h.redo())
    }

    @Test
    fun `letters typed in a row undo as one word, a space starts the next step`() {
        val box = Box()
        "hello world".forEach { box.type(it.toString()) }
        box.undo()
        assertEquals("hello", box.text)
        box.undo()
        assertEquals("", box.text)
        box.redo()
        assertEquals("hello", box.text)
        box.redo()
        box.redo()
        assertEquals("hello world", box.text)
        assertFalse(box.history.canRedo)
    }

    @Test
    fun `a newline is a step of its own`() {
        val box = Box()
        box.type("a")
        box.type("\n")
        box.type("b")
        box.undo()
        assertEquals("a\n", box.text)
        box.undo()
        assertEquals("a", box.text)
    }

    @Test
    fun `the keyboard rewriting the word it composes stays one step`() {
        val box = Box()
        box.type("h")
        box.replace(0, 1, "he")
        box.replace(0, 2, "hel")
        box.replace(0, 3, "hello")
        box.undo()
        assertEquals("", box.text)
    }

    @Test
    fun `backspaces in a row are one step`() {
        val box = Box()
        box.type("abc ")
        box.type("def")
        repeat(3) { box.backspace() }
        assertEquals("abc ", box.text)
        box.undo()
        assertEquals("abc def", box.text)
    }

    @Test
    fun `deleting a selection is its own step`() {
        val box = Box()
        box.type("abcdef")
        box.replace(1, 4, "")
        assertEquals("aef", box.text)
        box.undo()
        assertEquals("abcdef", box.text)
        box.undo()
        assertEquals("", box.text)
    }

    @Test
    fun `a new change forgets the redo steps`() {
        val box = Box()
        box.type("a")
        box.type(" ")
        box.undo()
        assertTrue(box.history.canRedo)
        box.type("b")
        assertFalse(box.history.canRedo)
        assertEquals("ab", box.text)
    }

    @Test
    fun `a change that changes nothing is not a step`() {
        val h = TextHistory()
        h.record(0, "a", "a")
        assertFalse(h.canUndo)
    }

    @Test
    fun `a group of edits is one step, whatever its shape`() {
        val box = Box()
        box.type("abc def")
        // A bold wrap: two inserts, last to first, as the formatting bar makes them.
        box.history.group({ from, to -> box.text.substring(from, to) }) {
            box.replace(7, 7, "**")
            box.replace(4, 4, "**")
        }
        assertEquals("abc **def**", box.text)
        box.undo()
        assertEquals("abc def", box.text)
        box.redo()
        assertEquals("abc **def**", box.text)
    }

    @Test
    fun `a group with an overlapping second edit still composes`() {
        val box = Box()
        box.type("- a")
        box.history.group({ from, to -> box.text.substring(from, to) }) {
            box.replace(3, 3, "\n")
            box.replace(4, 4, "- ")
            box.replace(0, 6, "- a\n")
        }
        assertEquals("- a\n", box.text)
        box.undo()
        assertEquals("- a", box.text)
        box.redo()
        assertEquals("- a\n", box.text)
    }

    @Test
    fun `a group with the last step joins the change before it`() {
        val box = Box()
        box.type("- a")
        box.type("\n")
        box.history.group({ from, to -> box.text.substring(from, to) }, withLast = true) { box.replace(4, 4, "- ") }
        assertEquals("- a\n- ", box.text)
        box.undo()
        assertEquals("- a", box.text)
    }

    @Test
    fun `an empty group adds no step`() {
        val h = TextHistory()
        h.group({ _, _ -> "" }) {}
        assertFalse(h.canUndo)
    }

    @Test
    fun `the history is capped`() {
        val h = TextHistory(limit = 2)
        h.record(0, "", "a")
        h.record(0, "", "\n")
        h.record(0, "", "\n")
        assertEquals("\n", h.undo()?.before)
        assertEquals("\n", h.undo()?.before)
        assertNull(h.undo())
    }

    @Test
    fun `clear forgets both directions`() {
        val h = TextHistory()
        h.record(0, "", "a")
        h.record(0, "", "\n")
        h.undo()
        h.clear()
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
    }

    @Test
    fun `an open group closed with a merge joins typing into a word`() {
        val box = Box()
        "hi you".forEach { ch ->
            box.history.beginGroup()
            box.type(ch.toString())
            box.history.endGroup({ from, to -> box.text.substring(from, to) }, mergeWithPrevious = true)
        }
        box.undo()
        assertEquals("hi", box.text)
        box.undo()
        assertEquals("", box.text)
    }

    @Test
    fun `a delete and an insert in one open group are one replacement`() {
        val box = Box()
        box.type("one two")
        box.history.beginGroup()
        box.replace(4, 7, "")
        box.replace(4, 4, "2")
        box.history.endGroup({ from, to -> box.text.substring(from, to) }, mergeWithPrevious = true)
        box.undo()
        assertEquals("one two", box.text)
    }

    @Test
    fun `a whole-text change is one step from the first difference to the last`() {
        val h = TextHistory()
        h.recordWhole("- [ ] task", "- [x] task")
        assertEquals(TextHistory.Change(3, "x", " "), h.undo())
        h.recordWhole("same", "same")
        assertFalse(h.canUndo)
    }

    @Test
    fun `a whole-text change never splits a surrogate pair`() {
        val h = TextHistory()
        // U+1F600 and U+1F601 share their high surrogate.
        h.recordWhole("a\uD83D\uDE00b", "a\uD83D\uDE01b")
        assertEquals(TextHistory.Change(1, "\uD83D\uDE01", "\uD83D\uDE00"), h.undo())
    }

    @Test
    fun `every change to the answers is announced`() {
        val h = TextHistory()
        var calls = 0
        h.onChanged = { calls++ }
        h.record(0, "", "a")
        h.undo()
        h.redo()
        h.clear()
        assertEquals(4, calls)
    }
}
