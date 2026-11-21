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
 * reader when the mode is Editor or Hybrid, and one too long for Hybrid shows the editor; the title
 * must say so: it names what is on screen.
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
            documentPaneTitle(context, ViewMode.HYBRID, EditorSupport.HIGHLIGHTED, "a.md", contentLength = 10),
        )
    }

    @Test
    fun aDocumentTooLongForHybridShowsTheEditor() {
        val long = EditorSupport.HYBRID_CEILING_CHARS + 1
        assertEquals(
            "Editor, long.md",
            documentPaneTitle(context, ViewMode.HYBRID, EditorSupport.HIGHLIGHTED, "long.md", contentLength = long),
        )
        assertEquals(ViewMode.EDITOR, shownViewMode(ViewMode.HYBRID, EditorSupport.HIGHLIGHTED, long))
        assertEquals(ViewMode.HYBRID, shownViewMode(ViewMode.HYBRID, EditorSupport.HIGHLIGHTED, long - 1))
    }

    @Test
    fun aLongDocumentStillOpensInHybridAndSaysItMayBeSlow() {
        val long = EditorSupport.HYBRID_SLOW_CHARS + 1
        assertEquals(ViewMode.HYBRID, shownViewMode(ViewMode.HYBRID, EditorSupport.HIGHLIGHTED, long))
        assertEquals(com.pilcrowmd.R.string.main_hybrid_slow, hybridLengthNoticeText(long))
        assertEquals(null, hybridLengthNoticeText(long - 1))
        assertEquals(
            com.pilcrowmd.R.string.main_hybrid_too_long,
            hybridLengthNoticeText(EditorSupport.HYBRID_CEILING_CHARS + 1),
        )
        assertEquals(
            com.pilcrowmd.R.string.main_hybrid_slow,
            hybridLengthNoticeText(EditorSupport.HYBRID_CEILING_CHARS),
        )
    }

    @Test
    fun aReadOnlyDocumentInHybridModeShowsTheReader() {
        assertEquals("Reader, big.md", documentPaneTitle(context, ViewMode.HYBRID, EditorSupport.READ_ONLY, "big.md"))
    }
}
