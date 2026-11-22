// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.folders.OpenFileLine
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import com.pilcrowmd.testing.readerModelFor
import io.github.rosemoe.sora.widget.CodeEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The line that names the open file is one composable for every mode: it has the same bounds above
 * the reader and above the editor, and neither text size setting changes them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class OpenFileCaptionPlacementTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val text = "# Title\n\nText\n"
    private val line = OpenFileLine("plan.md", listOf("Notes", "projects"))

    private var reading by mutableStateOf(true)
    private var scale by mutableStateOf(1f)

    private fun show() {
        val editor = CodeEditor(ApplicationProvider.getApplicationContext())
        compose.setContent {
            if (reading) {
                val context = LocalContext.current
                val renderer = remember { warmedMarkwonRenderer(context) }
                MarkdownPreview(
                    model = remember { renderer.readerModelFor(text) },
                    renderer = renderer,
                    mermaidRenderer = NullMermaidRenderer,
                    fontScale = scale,
                    openFile = line,
                )
            } else {
                MarkdownEditor(
                    content = text,
                    onContentChange = {},
                    fontScale = scale,
                    codeEditorInstance = editor,
                    openFile = line,
                )
            }
        }
    }

    private fun bounds(read: Boolean, textScale: Float): Rect {
        reading = read
        scale = textScale
        compose.waitForIdle()
        return compose.onNodeWithTag(OPEN_FILE_CAPTION_TAG).fetchSemanticsNode().boundsInRoot
    }

    @Test
    fun `the line has the same bounds in Read and in Edit`() {
        show()

        val read = bounds(read = true, textScale = 1f)
        val edit = bounds(read = false, textScale = 1f)

        assertTrue("the line has a size: $read", read.width > 0f && read.height > 0f)
        assertEquals(read, edit)
    }

    @Test
    fun `the text size settings do not change the line`() {
        show()

        val small = bounds(read = true, textScale = SMALLEST)
        assertEquals("Read at the largest reading size", small, bounds(read = true, textScale = LARGEST))
        assertEquals("Edit at the smallest edit size", small, bounds(read = false, textScale = SMALLEST))
        assertEquals("Edit at the largest edit size", small, bounds(read = false, textScale = LARGEST))
    }

    @Test
    fun `the reader's line speaks the file once, like the editor's`() {
        show()
        compose.waitForIdle()

        compose.onNodeWithTag(OPEN_FILE_CAPTION_TAG).assertContentDescriptionEquals("File: Notes, projects, plan.md")
    }

    private companion object {
        const val SMALLEST = 0.85f
        const val LARGEST = 1.6f
    }
}
