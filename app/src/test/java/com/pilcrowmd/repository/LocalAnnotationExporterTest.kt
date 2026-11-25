// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.domain.annotations.AnnotationPaths
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.TextPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
class LocalAnnotationExporterTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val exporter = LocalAnnotationExporter(context, Dispatchers.Unconfined) {
        Uri.parse(
            "content://shared/" + it.name,
        )
    }
    private val at = LocalDateTime.of(2026, 11, 24, 14, 30, 5)
    private val pattern = AnnotationExport.DEFAULT_PATTERN

    private fun storageUri(documentId: String): Uri =
        DocumentsContract.buildDocumentUri(AnnotationPaths.EXTERNAL_STORAGE, documentId)

    private fun document(documentId: String): DocumentAnnotations {
        val name = documentId.substringAfterLast('/')
        val annotation = Annotation("a", TextPoint(0, 0), TextPoint(0, 4), "text", "note on $name", line = 3)
        return DocumentAnnotations(storageUri(documentId).toString(), name, listOf(annotation))
    }

    private fun save(target: Uri, documents: List<DocumentAnnotations>): Pair<SavedExport, ByteArray> = runBlocking {
        val out = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(target, out)
        exporter.save(target, documents, pattern, at).getOrThrow() to out.toByteArray()
    }

    private fun entries(zip: ByteArray): Map<String, String> = buildMap {
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                put(entry.name, input.readBytes().decodeToString())
            }
        }
    }

    @Test
    fun `one document saves as Markdown with a link relative to where it was saved`() {
        val source = document("primary:Documents/stuff/features.md")
        val (saved, bytes) = save(storageUri("primary:Documents/annotations/out.md"), listOf(source))
        assertTrue(saved.relativeLinks)
        val text = bytes.decodeToString()
        assertTrue(text, text.startsWith("# Annotations to features.md, 2026-11-24T14:30:05\n"))
        assertTrue(text, "](../stuff/features.md#L3)" in text)
    }

    @Test
    fun `a place the provider does not tell gets the bare file name`() {
        val source = document("primary:Documents/stuff/features.md")
        val (saved, bytes) = save(Uri.parse("content://com.example.cloud/doc/123"), listOf(source))
        assertFalse(saved.relativeLinks)
        assertTrue("](features.md#L3)" in bytes.decodeToString())
    }

    @Test
    fun `several documents save as a zip of Markdown files with bare links`() {
        val documents =
            listOf(document("primary:a/features.md"), document("primary:b/features.md"), document("primary:b/plan.md"))
        assertEquals("annotations_2026-11-24T14-30-05.zip", exporter.suggestedName(documents, pattern, at))
        assertEquals(LocalAnnotationExporter.ZIP_MIME, exporter.mimeType(documents))

        val (_, bytes) = save(storageUri("primary:out.zip"), documents)
        val files = entries(bytes)
        assertEquals(
            setOf(
                "features_annotations_2026-11-24T14-30-05.md",
                "features_annotations_2026-11-24T14-30-05 (2).md",
                "plan_annotations_2026-11-24T14-30-05.md",
            ),
            files.keys,
        )
        assertTrue(files.values.all { "](features.md#L3)" in it || "](plan.md#L3)" in it })
    }

    @Test
    fun `a share is a file in the cache with bare links, and the next share replaces it`() = runBlocking {
        val one = listOf(document("primary:Documents/stuff/features.md"))
        assertEquals("features_annotations_2026-11-24T14-30-05.md", exporter.suggestedName(one, pattern, at))
        val first = exporter.shareable(one, pattern, at).getOrThrow()
        assertEquals("features_annotations_2026-11-24T14-30-05.md", first.name)
        assertEquals(LocalAnnotationExporter.MARKDOWN_MIME, first.mimeType)
        assertEquals(Uri.parse("content://shared/" + first.name), first.uri)
        val dir = java.io.File(context.cacheDir, "annotations")
        assertTrue("](features.md#L3)" in java.io.File(dir, first.name).readText())

        val second = exporter.shareable(one + document("primary:plan.md"), pattern, at).getOrThrow()
        assertEquals(LocalAnnotationExporter.ZIP_MIME, second.mimeType)
        assertEquals(listOf(second.name), dir.list()!!.toList())
    }
}
