// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.markdown.FormatAction
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Hybrid editor's own behaviour: its history, its CRLF fold and list continuation. */
@RunWith(RobolectricTestRunner::class)
class HybridEditTextTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun editor(text: String): HybridEditText = HybridEditText(context).apply {
        layoutParams = ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT)
        look = hybridLook(context, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
        setFileText(text)
        measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        layout(0, 0, WIDTH, measuredHeight)
    }

    private fun HybridEditText.typeAt(offset: Int, s: String) {
        text!!.insert(offset, s)
    }

    @Test
    fun `a loaded text has no history, an edit has one and undo takes it back`() {
        val box = editor("hello")
        assertFalse(box.canUndo)
        box.typeAt(5, " world")
        assertTrue(box.canUndo)
        box.undo()
        assertEquals("hello", box.fileText())
        assertTrue(box.canRedo)
        box.redo()
        assertEquals("hello world", box.fileText())
    }

    @Test
    fun `every change is reported, an undo too`() {
        val box = editor("a")
        val seen = mutableListOf<String>()
        box.onFileTextChanged = { seen += it }
        box.typeAt(1, "b")
        box.undo()
        assertEquals(listOf("ab", "a"), seen)
    }

    @Test
    fun `a pasted CRLF is folded to LF`() {
        val box = editor("")
        box.text!!.replace(0, 0, "a\r\nb")
        assertEquals("a\nb", box.fileText())
    }

    @Test
    fun `Enter on a list item writes the next marker, as one undo step`() {
        val box = editor("- one")
        box.typeAt(5, "\n")
        assertEquals("- one\n- ", box.fileText())
        box.undo()
        assertEquals("- one", box.fileText())
    }

    @Test
    fun `Enter on a task item writes an unticked box`() {
        val box = editor("- [x] done")
        box.typeAt(10, "\n")
        assertEquals("- [x] done\n- [ ] ", box.fileText())
    }

    @Test
    fun `Enter on an empty item ends the list`() {
        val box = editor("- one\n- ")
        box.typeAt(8, "\n")
        assertEquals("- one\n", box.fileText())
    }

    @Test
    fun `a formatting button is one undo step`() {
        val box = editor("word")
        box.setSelection(0, 4)
        box.applyFormat(FormatAction.Bold)
        assertEquals("**word**", box.fileText())
        box.undo()
        assertEquals("word", box.fileText())
    }

    private companion object {
        const val WIDTH = 1080
    }
}
