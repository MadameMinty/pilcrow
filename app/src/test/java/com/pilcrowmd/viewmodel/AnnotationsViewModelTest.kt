// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import android.os.Looper
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationHeading
import com.pilcrowmd.domain.annotations.AnnotationPlace
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.storage.AnnotationStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AnnotationsViewModelTest {

    private class FakeStore : AnnotationStore {
        val documents = LinkedHashMap<String, DocumentAnnotations>()
        override val version = MutableStateFlow(0)
        override suspend fun get(uri: String) = documents[uri]
        override suspend fun put(document: DocumentAnnotations) {
            if (document.annotations.isEmpty()) documents.remove(document.uri) else documents[document.uri] = document
        }

        override suspend fun drop(uri: String) {
            documents.remove(uri)
        }

        override suspend fun all() = documents.values.toList()
    }

    private val store = FakeStore()
    private var ids = 0
    private val vm = AnnotationsViewModel(store) { "id${++ids}" }
    private val uri = Uri.parse("content://test/features.md")
    private val key = uri.toString()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun range(block: Int, from: Int = 0, to: Int = 5) =
        ReaderSelectionRange(TextPoint(block, from), TextPoint(block, to))

    private fun shown(): List<Annotation> = vm.current.value!!.annotations

    private fun open() {
        vm.onDocumentShown(uri, "features.md")
        idle()
    }

    @Test
    fun `an added annotation is shown in document order and stored`() {
        open()
        val place = AnnotationPlace(226, AnnotationHeading("Tidying", "tidying"), onHeading = false)
        vm.add(range(9), "later", "  second  ", place)
        vm.add(range(2), "earlier", "first", null)
        idle()

        assertEquals(listOf("first", "second"), shown().map { it.note })
        assertEquals(226, shown()[1].line)
        assertEquals("Tidying", shown()[1].heading?.text)
        assertEquals(0, shown()[0].line)
        assertEquals(shown(), store.documents.getValue(key).annotations)
        assertEquals("features.md", store.documents.getValue(key).name)
    }

    @Test
    fun `a document's stored annotations come back when it is shown again`() {
        open()
        vm.add(range(1), "q", "note", null)
        idle()
        vm.onDocumentShown(null, "")
        assertNull(vm.current.value)
        open()
        assertEquals(listOf("note"), shown().map { it.note })
    }

    @Test
    fun `a note is edited and an annotation deleted, the last one forgetting the document`() {
        open()
        vm.add(range(1), "q", "note", null)
        idle()
        val id = shown().single().id
        vm.setNote(id, "changed")
        idle()
        assertEquals("changed", store.documents.getValue(key).annotations.single().note)
        vm.delete(id)
        idle()
        assertEquals(emptyList<Annotation>(), shown())
        assertNull(store.documents[key])
    }

    @Test
    fun `a moved annotation is stored at its new place and a lost one is unanchored`() {
        open()
        vm.add(range(1), "moved", "a", null)
        vm.add(range(4), "lost", "b", null)
        idle()
        val (moved, lost) = shown().map { it.id }
        vm.onPlaced(uri, mapOf(moved to range(3, 2, 7), lost to null))
        idle()

        assertEquals(setOf(lost), vm.unanchored.value)
        val stored = store.documents.getValue(key).annotations.associateBy { it.id }
        assertEquals(range(3, 2, 7), stored.getValue(moved).range)
        assertEquals("a lost annotation keeps its stored place", range(4), stored.getValue(lost).range)
    }

    @Test
    fun `places reported for another document are ignored`() {
        open()
        vm.add(range(1), "q", "a", null)
        idle()
        val id = shown().single().id
        vm.onPlaced(Uri.parse("content://test/other.md"), mapOf(id to null))
        idle()
        assertEquals(emptySet<String>(), vm.unanchored.value)
    }

    @Test
    fun `refreshing places updates lines and headings of anchored annotations only`() = runBlocking {
        open()
        vm.add(range(1), "q", "a", AnnotationPlace(10, null, false))
        vm.add(range(4), "q", "b", AnnotationPlace(40, null, false))
        idle()
        val (kept, lost) = shown().map { it.id }
        vm.onPlaced(uri, mapOf(kept to range(1), lost to null))
        idle()
        vm.refreshPlaces { start, _ -> AnnotationPlace(start.block * 100, AnnotationHeading("H", "h"), true) }

        val byId = shown().associateBy { it.id }
        assertEquals(100, byId.getValue(kept).line)
        assertEquals(true, byId.getValue(kept).onHeading)
        assertEquals(40, byId.getValue(lost).line)
        assertEquals(100, store.documents.getValue(key).annotations.first().line)
    }

    @Test
    fun `clearing forgets the annotations and restoring brings them back`() = runBlocking {
        open()
        vm.add(range(1), "q", "a", null)
        idle()
        val cleared = vm.clearAll()!!
        assertEquals(emptyList<Annotation>(), shown())
        assertNull(store.documents[key])
        assertNull("nothing left to clear", vm.clearAll())

        vm.restore(cleared)
        idle()
        assertEquals(listOf("a"), shown().map { it.note })
        assertEquals(cleared, store.documents[key])
    }

    @Test
    fun `a document with no uri has no annotations and takes none`() {
        vm.onDocumentShown(null, "Untitled.md")
        vm.add(range(1), "q", "a", null)
        idle()
        assertNull(vm.current.value)
        assertEquals(emptyList<DocumentAnnotations>(), store.documents.values.toList())
    }
}
