// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

import com.pilcrowmd.domain.markdown.TextPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class AnnotationExportTest {

    private val at = LocalDateTime.of(2026, 11, 24, 14, 30, 5)

    private fun annotation(block: Int, line: Int = 0, heading: AnnotationHeading? = null, onHeading: Boolean = false) =
        Annotation("id$block", TextPoint(block, 0), TextPoint(block, 5), "quoted", "note", line, heading, onHeading)

    @Test
    fun `the file name fills the pattern with the stem and a colon-free time`() {
        assertEquals(
            "features_annotations_2026-11-24T14-30-05.md",
            AnnotationExport.fileName(AnnotationExport.DEFAULT_PATTERN, "features.md", at),
        )
        assertEquals("notes on my.plan.md", AnnotationExport.fileName("notes on {name}", "my.plan.md", at))
        assertEquals("README_annotations_2026-11-24T14-30-05.md", AnnotationExport.fileName("", "README", at))
    }

    @Test
    fun `characters a file name cannot hold become hyphens`() {
        assertEquals("a-b-c-features.md", AnnotationExport.fileName("a/b:c?{name}", "features.md", at))
        assertEquals("annotations.md", AnnotationExport.fileName("...", "features.md", at))
    }

    @Test
    fun `titles name the heading and the line`() {
        val tidying = AnnotationHeading("Repository tidying", "f1115-repository-tidying")
        assertEquals(
            "3. Repository tidying, line 226",
            AnnotationExport.title(3, annotation(1, line = 226, heading = tidying)),
        )
        assertEquals(
            "3. Repository tidying",
            AnnotationExport.title(3, annotation(1, line = 226, heading = tidying, onHeading = true)),
        )
        assertEquals("3. line 226", AnnotationExport.title(3, annotation(1, line = 226)))
        assertEquals("3. annotation", AnnotationExport.title(3, annotation(1)))
    }

    @Test
    fun `a long heading is cut in the title`() {
        val long = AnnotationHeading("word ".repeat(30), null)
        val title = AnnotationExport.title(1, annotation(1, line = 2, heading = long))
        assertEquals("1. " + "word ".repeat(12).trimEnd() + "…, line 2", title)
    }

    @Test
    fun `the file lists annotations in document order with links to the source`() {
        val tidying = AnnotationHeading("Tidying [draft]", "tidying-draft")
        val text = AnnotationExport.markdown(
            sourceName = "features.md",
            linkPath = "features.md",
            annotations = listOf(
                annotation(9, line = 226, heading = tidying).copy(quote = "two\n\nparagraphs", note = "  second  "),
                annotation(4, line = 100, heading = tidying, onHeading = true).copy(quote = "Tidying", note = "first"),
                annotation(12).copy(quote = "", note = "a picture"),
            ),
            at = at,
        )
        assertEquals(
            """
            # Annotations to features.md, 2026-11-24T14:30:05

            ## [1. Tidying \[draft\]](features.md#tidying-draft)

            > Tidying

            first

            ## [2. Tidying \[draft\], line 226](features.md#L226)

            > two
            >
            > paragraphs

            second

            ## [3. annotation](features.md)

            a picture

            """.trimIndent(),
            text,
        )
    }

    @Test
    fun `a link path is encoded where it would break the link`() {
        val one = listOf(annotation(0, line = 3))
        val text = AnnotationExport.markdown("my notes (1).md", "../my stuff/my notes (1).md", one, at)
        assert("](../my%20stuff/my%20notes%20%281%29.md#L3)" in text) { text }
        val accented = AnnotationExport.markdown("café.md", "café.md", one, at)
        assert("](café.md#L3)" in accented) { accented }
    }

    @Test
    fun `a relative path climbs out of the annotation file's folder`() {
        assertEquals("features.md", AnnotationExport.relativePath(listOf("stuff"), listOf("stuff", "features.md")))
        assertEquals(
            "../stuff/features.md",
            AnnotationExport.relativePath(listOf("annotations"), listOf("stuff", "features.md")),
        )
        assertEquals("../../features.md", AnnotationExport.relativePath(listOf("a", "b"), listOf("features.md")))
        assertEquals("a/b/features.md", AnnotationExport.relativePath(emptyList(), listOf("a", "b", "features.md")))
        assertEquals("x/x.md", AnnotationExport.relativePath(listOf("x"), listOf("x", "x", "x.md")))
    }
}
