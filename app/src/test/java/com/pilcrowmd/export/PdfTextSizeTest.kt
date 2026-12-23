// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.FontScaleRange
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The export at both ends of Hedera's reading text sizes. Real text metrics, so the heights mean something. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfTextSizeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val exporter = PdfExporter(context, warmedMarkwonRenderer(context), NullMermaidRenderer)

    @Test
    fun testEveryBlockMeasuresAtBothEndsOfTheReadingTextSize() {
        // The export takes the "Reading text size" setting as its font scale.
        val content = listOf(
            "# Heading",
            "A paragraph with a note[^1] and `code`.",
            "- item\n- [x] task",
            "| A | B |\n|---|---|\n| 1 | 2 |",
            "```kotlin\nval x = 42\n```",
            "> A blockquote",
            "[^1]: The note.",
        ).joinToString("\n\n")

        val heights = listOf(FontScaleRange.MIN, 1.0f, FontScaleRange.MAX).map { scale ->
            val bounds = exporter.measureBlockBounds(content, fontScale = scale)
            assertEquals("every block is measured at $scale", 7, bounds.size)
            bounds.forEach { (top, bottom) -> assertTrue("a block has height at $scale", bottom > top) }
            bounds.last().second
        }
        assertTrue("smaller text makes a shorter document", heights[0] < heights[1])
        assertTrue("larger text makes a taller document", heights[1] < heights[2])
    }
}
