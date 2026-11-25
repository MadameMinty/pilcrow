// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnotationPathsTest {

    private fun storage(id: String) = AnnotationPaths.segments(AnnotationPaths.EXTERNAL_STORAGE, id)

    private fun downloads(id: String) = AnnotationPaths.segments(AnnotationPaths.DOWNLOADS, id)

    @Test
    fun `a storage document id reads as volume and path`() {
        assertEquals(
            listOf("primary", "Documents", "stuff", "features.md"),
            storage("primary:Documents/stuff/features.md"),
        )
        assertEquals(listOf("1234-ABCD", "a.md"), storage("1234-ABCD:a.md"))
    }

    @Test
    fun `a raw downloads id is placed on its volume`() {
        assertEquals(listOf("primary", "Download", "a.md"), downloads("raw:/storage/emulated/0/Download/a.md"))
        assertEquals(listOf("1234-ABCD", "Download", "a.md"), downloads("raw:/storage/1234-ABCD/Download/a.md"))
    }

    @Test
    fun `ids that do not say where the file is are unknown`() {
        assertNull(downloads("msf:47"))
        assertNull(downloads("raw:/data/x.md"))
        assertNull(storage("nocolon"))
        assertNull(storage("primary:"))
        assertNull(storage("primary:a/../b.md"))
        assertNull(AnnotationPaths.segments("com.google.android.apps.docs.storage", "acc=1;doc=abc"))
        assertNull(AnnotationPaths.segments(null, "primary:a.md"))
    }

    @Test
    fun `the link climbs from the annotation file to its source`() {
        val source = storage("primary:Documents/stuff/features.md")
        assertEquals("features.md", AnnotationPaths.link(source, storage("primary:Documents/stuff/notes.md")))
        assertEquals(
            "../stuff/features.md",
            AnnotationPaths.link(source, storage("primary:Documents/annotations/features-annotations.md")),
        )
        assertEquals(
            "../Documents/stuff/features.md",
            AnnotationPaths.link(source, downloads("raw:/storage/emulated/0/Download/notes.md")),
        )
    }

    @Test
    fun `no link across volumes or to an unknown place`() {
        val source = storage("primary:Documents/features.md")
        assertNull(AnnotationPaths.link(source, storage("1234-ABCD:notes.md")))
        assertNull(AnnotationPaths.link(source, null))
        assertNull(AnnotationPaths.link(null, source))
    }
}
