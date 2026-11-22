// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.EditorSupport
import com.pilcrowmd.domain.model.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * M-309: the pane title of an open document. A document too large to edit (M-154) stays in the
 * reader when the mode is Editor or Hybrid; the title must say so: it names what is on screen. No
 * length keeps a document out of Hybrid, which only says a long one may be slow to open.
 */
@RunWith(RobolectricTestRunner::class)
class DocumentPaneTitleTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun readerModeIsTheReader() {
        assertEquals("Reader, a.md", documentPaneTitle(context, ViewMode.READER, EditorSupport.HIGHLIGHTED, "a.md"))
    }

    @Test
    fun editorModeIsTheEditor() {
        assertEquals("Editor, a.md", documentPaneTitle(context, ViewMode.EDITOR, EditorSupport.HIGHLIGHTED, "a.md"))
    }

    @Test
    fun aReadOnlyDocumentInEditorModeShowsTheReader() {
        assertEquals("Reader, big.md", documentPaneTitle(context, ViewMode.EDITOR, EditorSupport.READ_ONLY, "big.md"))
    }

    @Test
    fun hybridModeIsTheHybridEditor() {
        assertEquals(
            "Hybrid editor, a.md",
            documentPaneTitle(context, ViewMode.HYBRID, EditorSupport.HIGHLIGHTED, "a.md"),
        )
    }

    @Test
    fun aLongDocumentSaysHybridMayBeSlowFromTheSlowLengthOn() {
        val long = EditorSupport.HYBRID_SLOW_CHARS + 1
        assertEquals(com.pilcrowmd.R.string.main_hybrid_slow, hybridLengthNoticeText(long))
        assertEquals(null, hybridLengthNoticeText(long - 1))
    }

    @Test
    fun noLengthKeepsADocumentOutOfHybrid() {
        // The length Hybrid once gave up at, and well past it: the editor's own PLAIN support.
        val support = EditorSupport.of(VERY_LONG)
        assertEquals(EditorSupport.PLAIN, support)
        assertEquals(ViewMode.HYBRID, shownViewMode(ViewMode.HYBRID, support))
        assertEquals("Hybrid editor, long.md", documentPaneTitle(context, ViewMode.HYBRID, support, "long.md"))
        assertEquals(com.pilcrowmd.R.string.main_hybrid_slow, hybridLengthNoticeText(VERY_LONG))
        assertEquals(com.pilcrowmd.R.string.main_hybrid_slow, hybridLengthNoticeText(EditorSupport.EDIT_CEILING_CHARS))
    }

    @Test
    fun aReadOnlyDocumentInHybridModeShowsTheReader() {
        assertEquals("Reader, big.md", documentPaneTitle(context, ViewMode.HYBRID, EditorSupport.READ_ONLY, "big.md"))
    }

    private companion object {
        const val VERY_LONG = 3_000_000
    }
}
