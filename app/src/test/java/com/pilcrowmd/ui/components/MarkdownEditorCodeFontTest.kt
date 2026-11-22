// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.R
import com.pilcrowmd.testing.withRealSize
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Edit mode draws in the chosen code font, whatever reading font it is chosen with, and its ligatures as set. */
@RunWith(RobolectricTestRunner::class)
class MarkdownEditorCodeFontTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun editor(fontSet: FontSet): AccessibleCodeEditor {
        val editor = AccessibleCodeEditor(context).withRealSize()
        compose.setContent {
            MarkdownEditor(
                content = "# Title\n\n`a -> b`\n",
                onContentChange = {},
                codeEditorInstance = editor,
                fontSet = fontSet,
            )
        }
        compose.waitForIdle()
        return editor
    }

    private fun editorFace(fontSetId: String, codeFontId: String): Any? =
        editor(FontSets.of(fontSetId, codeFontId)).typefaceText

    @Test
    fun `the editor draws ligatures by default`() {
        assertTrue(editor(FontSets.of("source", "jetbrains_mono")).isLigatureEnabled)
    }

    @Test
    fun `the editor draws no ligatures when they are off`() {
        assertFalse(editor(FontSets.of("source", "jetbrains_mono", codeLigatures = false)).isLigatureEnabled)
    }

    @Test
    fun `Classic with IBM Plex Mono edits in IBM Plex Mono`() {
        assertSame(
            ResourcesCompat.getFont(context, R.font.ibm_plex_mono_regular),
            editorFace("source", "ibm_plex_mono"),
        )
    }

    @Test
    fun `Book with JetBrains Mono edits in JetBrains Mono`() {
        assertSame(
            ResourcesCompat.getFont(context, R.font.jetbrains_mono_regular),
            editorFace("book", "jetbrains_mono"),
        )
    }
}
