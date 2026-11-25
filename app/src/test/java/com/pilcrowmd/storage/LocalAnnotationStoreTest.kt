// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationHeading
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.TextPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LocalAnnotationStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store() = LocalAnnotationStore(File(temp.root, "annotations"), Dispatchers.Unconfined)

    private val full = Annotation(
        id = "a",
        start = TextPoint(3, 4),
        end = TextPoint(5, TextPoint.END),
        quote = "quote \"with\" quotes\n\nand lines",
        note = "note ✓",
        line = 226,
        heading = AnnotationHeading("Tidying", "tidying"),
        onHeading = true,
    )
    private val bare = Annotation("b", TextPoint(0, 0), TextPoint(0, 1), "", "")
    private val nested = full.copy(id = "c", heading = AnnotationHeading("In a quote", null))

    @Test
    fun `annotations read back as written`() = runBlocking {
        val document = DocumentAnnotations("content://x/features.md", "features.md", listOf(full, bare, nested))
        store().put(document)
        assertEquals(document, store().get(document.uri))
    }

    @Test
    fun `a document with none is absent, and an empty list forgets it`() = runBlocking {
        val store = store()
        assertNull(store.get("content://x/a.md"))
        store.put(DocumentAnnotations("content://x/a.md", "a.md", listOf(bare)))
        store.put(DocumentAnnotations("content://x/a.md", "a.md", emptyList()))
        assertNull(store.get("content://x/a.md"))
        assertEquals(emptyList<DocumentAnnotations>(), store.all())
    }

    @Test
    fun `all lists every document by name, and drop removes one`() = runBlocking {
        val store = store()
        val b = DocumentAnnotations("content://x/1", "b.md", listOf(bare))
        val a = DocumentAnnotations("content://x/2", "A.md", listOf(full))
        store.put(b)
        store.put(a)
        assertEquals(listOf(a, b), store.all())
        store.drop(a.uri)
        assertEquals(listOf(b), store.all())
    }

    @Test
    fun `every change raises the version`() = runBlocking {
        val store = store()
        val before = store.version.value
        store.put(DocumentAnnotations("content://x/1", "b.md", listOf(bare)))
        store.drop("content://x/1")
        assertEquals(before + 2, store.version.value)
    }

    @Test
    fun `a file that is not annotations is treated as absent`() = runBlocking {
        val store = store()
        store.put(DocumentAnnotations("content://x/1", "b.md", listOf(bare)))
        File(temp.root, "annotations").listFiles()!!.single().writeText("{ not json")
        assertNull(store.get("content://x/1"))
        assertEquals(emptyList<DocumentAnnotations>(), store.all())
    }
}
