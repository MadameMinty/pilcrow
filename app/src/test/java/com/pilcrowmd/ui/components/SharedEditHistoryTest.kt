// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.editor.DocumentHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/**
 * Edit and Hybrid share the document's undo history: a step made in one mode is undone in the other,
 * and a switch of mode forgets nothing. The two boxes are driven as the screen drives them: the one
 * coming on screen is told what to show ([DocumentHistory.show]) and given the text.
 */
@RunWith(RobolectricTestRunner::class)
class SharedEditHistoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val history = DocumentHistory()
    private val document = Any()
    private lateinit var edit: PilcrowCodeEditor
    private lateinit var hybrid: HybridEditText

    @Before
    fun boxes() {
        edit = PilcrowCodeEditor(context).apply { history = this@SharedEditHistoryTest.history.steps }
        hybrid = HybridEditText(context).apply {
            history = this@SharedEditHistoryTest.history.steps
            onFileTextChanged = { this@SharedEditHistoryTest.history.edited(it) }
        }
        acceptInput()
    }

    // Sora builds its layout on its own threads and refuses edits until it is done, after every new text.
    private fun acceptInput() {
        val deadline = System.currentTimeMillis() + 30_000
        while (!edit.isEditable && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(10)
        }
        assertTrue("precondition: the editor must accept input", edit.isEditable)
    }

    private fun idle() = ShadowLooper.idleMainLooper()

    private fun showInEdit(content: String) {
        history.show(document, content)
        if (!edit.holdsFileText(content)) edit.setFileText(content)
        acceptInput()
    }

    private fun showInHybrid(content: String) {
        history.show(document, content)
        if (!hybrid.holdsFileText(content)) hybrid.setFileText(content)
    }

    /** An edit in Edit mode, reported as MarkdownEditor reports it, with the main loop run after. */
    private fun editInsert(offset: Int, s: String) {
        val at = edit.text.indexer.getCharPosition(offset)
        edit.text.insert(at.line, at.column, s)
        history.edited(edit.fileText())
        idle()
    }

    private fun editUndo() {
        edit.undo()
        history.edited(edit.fileText())
    }

    @Test
    fun `a step made in Edit is undone in Hybrid, and one made in Hybrid in Edit`() {
        showInEdit("one")
        editInsert(3, " two")
        assertEquals("one two", edit.fileText())

        showInHybrid(edit.fileText())
        assertTrue("the switch keeps the step", hybrid.canUndo)
        hybrid.text!!.insert(7, " three")
        assertEquals("one two three", hybrid.fileText())

        showInEdit(hybrid.fileText())
        assertTrue(edit.canUndo())
        editUndo()
        assertEquals("one two", edit.fileText())
        editUndo()
        assertEquals("one", edit.fileText())
        assertFalse(edit.canUndo())

        showInHybrid(edit.fileText())
        hybrid.redo()
        hybrid.redo()
        assertEquals("one two three", hybrid.fileText())
        assertFalse(hybrid.canRedo)
    }

    @Test
    fun `Sora's own undo is off while the history is shared, on every text`() {
        showInEdit("one")
        editInsert(3, " two")
        assertFalse(edit.text.canUndo())
        showInEdit("another")
        editInsert(0, "x")
        assertFalse(edit.text.canUndo())
        assertTrue(edit.canUndo())
    }

    @Test
    fun `the edits of one turn in Edit are one step`() {
        showInEdit("- a")
        // Enter, then the list marker it brings: two edits before the main loop runs again.
        edit.text.insert(0, 3, "\n")
        edit.text.insert(1, 0, "- ")
        idle()
        assertEquals("- a\n- ", edit.fileText())
        editUndo()
        assertEquals("- a", edit.fileText())
        assertFalse(edit.canUndo())
    }

    @Test
    fun `letters typed in Edit undo as one word`() {
        showInEdit("")
        "hi you".forEachIndexed { i, ch -> editInsert(i, ch.toString()) }
        editUndo()
        assertEquals("hi", edit.fileText())
        editUndo()
        assertEquals("", edit.fileText())
    }

    @Test
    fun `a replace in Edit is one step and comes back whole`() {
        showInEdit("one two")
        edit.text.replace(4, 7, "2")
        history.edited(edit.fileText())
        idle()
        assertEquals("one 2", edit.fileText())
        editUndo()
        assertEquals("one two", edit.fileText())
        edit.redo()
        assertEquals("one 2", edit.fileText())
    }

    @Test
    fun `a text changed outside the editors becomes a step`() {
        showInHybrid("- [ ] a")
        hybrid.text!!.insert(7, "b")
        // The reader ticked the box; Hybrid comes back on screen.
        showInHybrid("- [x] ab")
        hybrid.undo()
        assertEquals("- [ ] ab", hybrid.fileText())
        hybrid.undo()
        assertEquals("- [ ] a", hybrid.fileText())
    }

    @Test
    fun `another document starts the history over`() {
        showInEdit("one")
        editInsert(3, " two")
        history.show(Any(), "other")
        hybrid.setFileText("other")
        assertFalse(hybrid.canUndo)
    }

    @Test
    fun `a step undone across a line cut for the editor keeps the file text`() {
        val long = "a".repeat(com.pilcrowmd.domain.model.EditorSupport.MAX_EDITOR_LINE_CHARS + 10)
        showInEdit(long)
        val end = edit.text.length
        editInsert(end, "Z")
        assertEquals(long + "Z", edit.fileText())
        showInHybrid(edit.fileText())
        hybrid.undo()
        assertEquals(long, hybrid.fileText())
        showInEdit(hybrid.fileText())
        edit.redo()
        assertEquals(long + "Z", edit.fileText())
    }
}
