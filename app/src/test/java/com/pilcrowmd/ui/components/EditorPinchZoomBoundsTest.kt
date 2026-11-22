// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.util.TypedValue
import android.view.ScaleGestureDetector
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.FontScaleRange
import com.pilcrowmd.ui.theme.PilcrowTypography
import io.github.rosemoe.sora.widget.CodeEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The editor's pinch zoom covers the sizes the "Edit text size" setting covers, and no others. Driven
 * through Sora's own scale callback on a bare [CodeEditor] set up by [applyPinchZoomBounds], as
 * `MarkdownEditor`'s factory does.
 */
@RunWith(RobolectricTestRunner::class)
class EditorPinchZoomBoundsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun editorAt(scale: Float) = CodeEditor(context).apply {
        setTextSize(PilcrowTypography.EDITOR_BASE_FONT_SIZE_SP * scale)
        applyPinchZoomBounds(this)
    }

    private fun px(scale: Float) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        PilcrowTypography.EDITOR_BASE_FONT_SIZE_SP * scale,
        context.resources.displayMetrics,
    )

    /** One step of a pinch: the fingers moved to [factor] times their last distance. */
    private fun CodeEditor.pinch(factor: Float) {
        val listener = eventHandler
        val step = object : ScaleGestureDetector(context, listener) {
            override fun getScaleFactor() = factor
        }
        listener.onScale(step)
    }

    @Test
    fun theSmallestSettingCanBePinchedLarger() {
        val editor = editorAt(FontScaleRange.MIN)

        editor.pinch(1.05f)

        assertEquals(px(FontScaleRange.MIN) * 1.05f, editor.textSizePx, 0.01f)
    }

    @Test
    fun theLargestSettingCanBePinchedSmaller() {
        val editor = editorAt(FontScaleRange.MAX)

        editor.pinch(0.95f)

        assertEquals(px(FontScaleRange.MAX) * 0.95f, editor.textSizePx, 0.01f)
    }

    @Test
    fun pinchReachesBothEndsAndStopsThere() {
        val editor = editorAt(1f)

        repeat(200) { editor.pinch(0.98f) }
        val smallest = editor.textSizePx
        assertTrue("stops at the setting's minimum", smallest >= px(FontScaleRange.MIN))
        assertTrue("gets within one step of the minimum", smallest * 0.98f < px(FontScaleRange.MIN))

        repeat(200) { editor.pinch(1.02f) }
        val largest = editor.textSizePx
        assertTrue("stops at the setting's maximum", largest <= px(FontScaleRange.MAX))
        assertTrue("gets within one step of the maximum", largest * 1.02f > px(FontScaleRange.MAX))
    }
}
