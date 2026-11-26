// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import android.os.Looper
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.domain.annotations.AnnotationHeading
import com.pilcrowmd.domain.annotations.AnnotationPlace
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.repository.AnnotationExporter
import com.pilcrowmd.repository.ExportedFile
import com.pilcrowmd.repository.SavedExport
import com.pilcrowmd.storage.AnnotationStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.IOException
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
class AnnotationsViewModelTest {

    private class FakeStore : AnnotationStore {
        val documents = LinkedHashMap<String, DocumentAnnotations>()
        var pattern = AnnotationExport.DEFAULT_PATTERN
        override val version = MutableStateFlow(0)
        override suspend fun get(uri: String) = documents[uri]
        override suspend fun put(document: DocumentAnnotations) {
            if (document.annotations.isEmpty()) documents.remove(document.uri) else documents[document.uri] = document
            version.value++
        }

        override suspend fun drop(uri: String) {
            documents.remove(uri)
            version.value++
        }

        override suspend fun all() = documents.values.sortedBy { it.name }
        override suspend fun filePattern() = pattern
        override suspend fun setFilePattern(pattern: String) {
            this.pattern = pattern.ifBlank { AnnotationExport.DEFAULT_PATTERN }
        }
    }

    private class FakeExporter : AnnotationExporter {
        var fails = false
        val saved = mutableListOf<Pair<Uri, List<DocumentAnnotations>>>()
        override fun suggestedName(documents: List<DocumentAnnotations>, pattern: String, at: LocalDateTime) =
            "${documents.size} files, $pattern"

        override fun mimeType(documents: List<DocumentAnnotations>) = if (documents.size ==
            1
        ) {
            "text/markdown"
        } else {
            "zip"
        }

        override suspend fun save(
            target: Uri,
            documents: List<DocumentAnnotations>,
            pattern: String,
            at: LocalDateTime,
        ): Result<SavedExport> {
            if (fails) return Result.failure(IOException("full"))
            saved += target to documents
            return Result.success(SavedExport(relativeLinks = true))
        }

        override suspend fun shareable(
            documents: List<DocumentAnnotations>,
            pattern: String,
            at: LocalDateTime,
        ): Result<ExportedFile> = if (fails) {
            Result.failure(IOException("full"))
        } else {
            Result.success(ExportedFile(Uri.parse("content://share/x"), "x.md", "text/markdown"))
        }
    }

    private val store = FakeStore()
    private val exporter = FakeExporter()
    private val shareChosen = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private var ids = 0
    private val vm = AnnotationsViewModel(store, exporter, shareChosen) { "id${++ids}" }
    private val uri = Uri.parse("content://test/features.md")
    private val key = uri.toString()
    private val target = Uri.parse("content://test/out.md")
    private val at = LocalDateTime.of(2026, 11, 24, 14, 30, 5)
    private val pattern = AnnotationExport.DEFAULT_PATTERN

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun range(block: Int, from: Int = 0, to: Int = 5) =
        ReaderSelectionRange(TextPoint(block, from), TextPoint(block, to))

    private fun shown(): List<Annotation> = vm.current.value!!.annotations

    private fun open() {
        vm.onDocumentShown(uri, "features.md")
        idle()
    }

    /** The open document with one annotation, noted [note]. */
    private fun openWithOne(note: String = "a") {
        open()
        vm.add(range(1), "q", note, null)
        idle()
    }

    private fun other(name: String) = DocumentAnnotations(
        "content://test/$name",
        name,
        listOf(Annotation("x-$name", TextPoint(0, 0), TextPoint(0, 1), "q", name)),
    )

    // ---- the open document ----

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
    fun `stored annotations come back when the document is shown again`() {
        openWithOne("note")
        vm.onDocumentShown(null, "")
        assertNull(vm.current.value)
        open()
        assertEquals(listOf("note"), shown().map { it.note })
    }

    @Test
    fun `a note is edited and an annotation deleted, the last one forgetting the document`() {
        openWithOne("note")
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
        openWithOne()
        vm.onPlaced(Uri.parse("content://test/other.md"), mapOf(shown().single().id to null))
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
    fun `a document with no uri has no annotations and takes none`() {
        vm.onDocumentShown(null, "Untitled.md")
        vm.add(range(1), "q", "a", null)
        idle()
        assertNull(vm.current.value)
        assertEquals(emptyList<DocumentAnnotations>(), store.documents.values.toList())
    }

    // ---- every document, and exports ----

    @Test
    fun `the list of all documents follows the store`() = runBlocking {
        openWithOne()
        store.put(other("b.md"))
        idle()
        assertEquals(listOf("b.md", "features.md"), vm.all.value.map { it.name })
    }

    @Test
    fun `a save clears what it wrote, and undo brings it back`() = runBlocking {
        openWithOne()
        store.put(other("b.md"))
        idle()

        val saved = vm.save(target, listOf(key, "content://test/b.md"), pattern, at)
        idle()
        assertEquals(SavedExport(relativeLinks = true), saved)
        assertEquals(listOf("features.md", "b.md"), exporter.saved.single().second.map { it.name })
        assertEquals(emptyList<Annotation>(), shown())
        assertEquals(emptyList<DocumentAnnotations>(), vm.all.value)
        assertEquals(2, vm.cleared.value.size)

        vm.undoClear()
        idle()
        assertEquals(listOf("a"), shown().map { it.note })
        assertEquals(2, vm.all.value.size)
        assertEquals(emptyList<DocumentAnnotations>(), vm.cleared.value)
    }

    @Test
    fun `a save that fails clears nothing`() = runBlocking {
        openWithOne()
        exporter.fails = true
        assertNull(vm.save(target, listOf(key), pattern, at))
        idle()
        assertEquals(1, shown().size)
        assertEquals(emptyList<DocumentAnnotations>(), vm.cleared.value)
    }

    @Test
    fun `a share clears only once the share sheet reports a pick`() = runBlocking {
        openWithOne()
        val share = vm.share(listOf(key), pattern, at)!!
        idle()
        assertEquals("backing out of the sheet keeps them", 1, shown().size)

        shareChosen.emit("some other share")
        idle()
        assertEquals(1, shown().size)

        shareChosen.emit(share.token)
        idle()
        assertEquals(emptyList<Annotation>(), shown())
        assertEquals(1, vm.cleared.value.size)
    }

    @Test
    fun `discard clears and can be undone or dismissed`() {
        openWithOne()
        vm.discard(listOf(key))
        idle()
        assertEquals(emptyList<Annotation>(), shown())
        assertNull(store.documents[key])
        vm.dismissCleared()
        vm.undoClear()
        idle()
        assertEquals("a dismissed clearing is gone for good", emptyList<Annotation>(), shown())
    }

    @Test
    fun `nothing to export gives nothing`() = runBlocking {
        open()
        assertNull(vm.save(target, listOf(key), pattern, at))
        assertNull(vm.share(listOf(key), pattern, at))
        assertEquals(0, exporter.saved.size)
    }

    @Test
    fun `the file name pattern is kept, and a blank one is the default again`() {
        idle()
        assertEquals(AnnotationExport.DEFAULT_PATTERN, vm.filePattern.value)
        vm.setFilePattern("  notes on {name} ")
        idle()
        assertEquals("notes on {name}", vm.filePattern.value)
        assertEquals("notes on {name}", store.pattern.trim())
        vm.setFilePattern(" ")
        idle()
        assertEquals(AnnotationExport.DEFAULT_PATTERN, vm.filePattern.value)
        assertEquals(AnnotationExport.DEFAULT_PATTERN, store.pattern)
    }

    @Test
    fun `annotations move with a document picked again under another address`() = runBlocking {
        store.put(other("b.md"))
        store.put(other("c.md").copy(uri = "content://elsewhere/b.md", name = "b.md"))
        idle()
        vm.moveTo("content://test/b.md", "content://elsewhere/b.md").join()
        idle()
        assertEquals("the old address is forgotten", null, store.get("content://test/b.md"))
        val moved = store.get("content://elsewhere/b.md")!!
        assertEquals("both sets, joined", setOf("x-b.md", "x-c.md"), moved.annotations.map { it.id }.toSet())
        assertEquals(listOf("content://elsewhere/b.md"), vm.all.value.map { it.uri })
    }

    @Test
    fun `moving to the same address or from an unknown one changes nothing`() = runBlocking {
        store.put(other("b.md"))
        idle()
        vm.moveTo("content://test/b.md", "content://test/b.md").join()
        vm.moveTo("content://test/none.md", "content://test/b.md").join()
        idle()
        assertEquals(listOf("x-b.md"), store.get("content://test/b.md")!!.annotations.map { it.id })
    }
}
