// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.ui.components.NearCaretConnection.Companion.LIMIT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What Hybrid tells the keyboard about its text: all of a short one, the part around the caret of a long one. */
@RunWith(RobolectricTestRunner::class)
class NearCaretConnectionTest {

    private val info = EditorInfo()
    private lateinit var box: HybridEditText

    private fun connect(text: String): InputConnection {
        box = HybridEditText(ApplicationProvider.getApplicationContext<Context>())
        // The input type is what makes it an editor for the keyboard.
        box.inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
        box.setFileText(text)
        return box.onCreateInputConnection(info)!!
    }

    private val long = (0 until 100_000).joinToString("") { "%06d\n".format(it) }

    @Test
    fun aShortTextIsToldWhole() {
        val keyboard = connect("one two")
        box.setSelection(3)
        val told = keyboard.getExtractedText(ExtractedTextRequest(), 0)
        assertEquals("one two", told.text.toString())
        assertEquals(3, told.startOffset + told.selectionStart)
    }

    @Test
    fun aLongTextIsToldAroundTheCaretWithItsPlace() {
        val keyboard = connect(long)
        for (caret in listOf(0, 5, 350_000, long.length - 1, long.length)) {
            box.setSelection(caret)
            val told = keyboard.getExtractedText(ExtractedTextRequest(), InputConnection.GET_EXTRACTED_TEXT_MONITOR)
            assertTrue("$caret: ${told.text.length}", told.text.length <= LIMIT)
            assertEquals("$caret", caret, told.startOffset + told.selectionStart)
            assertEquals("$caret", caret, told.startOffset + told.selectionEnd)
            val place = told.startOffset until told.startOffset + told.text.length
            assertEquals("$caret", long.substring(place), told.text.toString())
        }
    }

    @Test
    fun anEmojiIsNotCutInHalf() {
        val keyboard = connect("a" + "\uD83D\uDE00".repeat(LIMIT))
        for (caret in listOf(LIMIT - 1, LIMIT + 1)) {
            box.setSelection(caret)
            val told = keyboard.getExtractedText(ExtractedTextRequest(), 0).text
            assertTrue(!told.first().isLowSurrogate() && !told.last().isHighSurrogate())
        }
    }

    @Test
    fun aSelectionOrAStretchTooLongToSendIsNot() {
        val keyboard = connect(long)
        box.setSelection(long.length)
        assertEquals(LIMIT, keyboard.getTextBeforeCursor(Int.MAX_VALUE, 0)?.length)
        box.setSelection(0, 10)
        assertEquals(long.take(10), keyboard.getSelectedText(0).toString())
        box.selectAll()
        assertNull(keyboard.getSelectedText(0))
    }

    @Test
    fun typingThroughItEditsTheWholeText() {
        val keyboard = connect(long)
        box.setSelection(350_000)
        keyboard.commitText("x", 1)
        assertEquals(long.take(350_000) + "x" + long.drop(350_000), box.fileText())
    }

    @Test
    fun theKeyboardDoesNotCoverTheTextInLandscape() {
        connect("a")
        assertTrue(info.imeOptions and EditorInfo.IME_FLAG_NO_EXTRACT_UI != 0)
    }
}
