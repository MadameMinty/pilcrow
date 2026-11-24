// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.domain.annotations.AnnotationPaths
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A file made for one export: [uri] to hand out, its [name] and [mimeType]. */
data class ExportedFile(val uri: Uri, val name: String, val mimeType: String)

/** The outcome of a save: [relativeLinks] false means the links name the source by file name only. */
data class SavedExport(val relativeLinks: Boolean)

/**
 * Writes annotation files ([AnnotationExport]): one document's as Markdown, several documents' as a
 * zip of such files. [pattern] is the file name pattern from Settings.
 */
interface AnnotationExporter {
    /** The name to offer for a save of [documents] made at [at]. */
    fun suggestedName(documents: List<DocumentAnnotations>, pattern: String, at: LocalDateTime): String

    /** The MIME type of that file. */
    fun mimeType(documents: List<DocumentAnnotations>): String

    /**
     * Writes [documents] to [target], a document the user just created. One document's links are
     * relative to [target] when both places are known; a zip's name the sources by file name.
     */
    suspend fun save(
        target: Uri,
        documents: List<DocumentAnnotations>,
        pattern: String,
        at: LocalDateTime,
    ): Result<SavedExport>

    /** A temporary file with [documents], to share; its links name the sources by file name. */
    suspend fun shareable(
        documents: List<DocumentAnnotations>,
        pattern: String,
        at: LocalDateTime,
    ): Result<ExportedFile>
}

/**
 * [AnnotationExporter] over the content resolver and the app's cache: shared files live in
 * `cache/annotations/` and are served by the FileProvider `<applicationId>.annotations`. The folder
 * is emptied before each share, so it never holds more than the last one.
 */
class LocalAnnotationExporter(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    // The content URI other apps read a shared file through. A test gives its own: FileProvider
    // compares paths with "/" and so finds no folder under a JVM on Windows.
    private val uriFor: (File) -> Uri = { file ->
        FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
    },
) : AnnotationExporter {

    override fun suggestedName(documents: List<DocumentAnnotations>, pattern: String, at: LocalDateTime): String =
        documents.singleOrNull()?.let { AnnotationExport.fileName(pattern, it.name, at) }
            ?: "annotations_${ZIP_TIME.format(at)}$ZIP_EXTENSION"

    override fun mimeType(documents: List<DocumentAnnotations>): String =
        if (documents.size == 1) MARKDOWN_MIME else ZIP_MIME

    override suspend fun save(
        target: Uri,
        documents: List<DocumentAnnotations>,
        pattern: String,
        at: LocalDateTime,
    ): Result<SavedExport> = withContext(io) {
        runCatching {
            val single = documents.singleOrNull()
            val link = single?.let { AnnotationPaths.link(segmentsOf(Uri.parse(it.uri)), segmentsOf(target)) }
            val stream = context.contentResolver.openOutputStream(target, "wt")
                ?: throw IOException("no stream for the picked file")
            stream.use { out ->
                if (single != null) {
                    out.write(
                        AnnotationExport.markdown(
                            single.name,
                            link ?: single.name,
                            single.annotations,
                            at,
                        ).toByteArray(),
                    )
                } else {
                    writeZip(out, documents, pattern, at)
                }
            }
            SavedExport(relativeLinks = link != null)
        }
    }

    override suspend fun shareable(
        documents: List<DocumentAnnotations>,
        pattern: String,
        at: LocalDateTime,
    ): Result<ExportedFile> = withContext(io) {
        runCatching {
            val dir = File(context.cacheDir, SHARE_DIR)
            dir.listFiles()?.forEach { it.delete() }
            dir.mkdirs()
            val name = suggestedName(documents, pattern, at)
            val file = File(dir, name)
            file.outputStream().use { out ->
                val single = documents.singleOrNull()
                if (single != null) {
                    out.write(AnnotationExport.markdown(single.name, single.name, single.annotations, at).toByteArray())
                } else {
                    writeZip(out, documents, pattern, at)
                }
            }
            ExportedFile(uriFor(file), name, mimeType(documents))
        }
    }

    private fun writeZip(out: OutputStream, documents: List<DocumentAnnotations>, pattern: String, at: LocalDateTime) {
        ZipOutputStream(out).use { zip ->
            val used = HashSet<String>()
            for (document in documents) {
                zip.putNextEntry(ZipEntry(unique(AnnotationExport.fileName(pattern, document.name, at), used)))
                zip.write(
                    AnnotationExport.markdown(document.name, document.name, document.annotations, at).toByteArray(),
                )
                zip.closeEntry()
            }
        }
    }

    /** [name], or `name (2).md` and so on when two documents share a file name. */
    private fun unique(name: String, used: MutableSet<String>): String {
        var candidate = name
        var count = 1
        while (!used.add(candidate.lowercase())) {
            count++
            candidate = name.removeSuffix(AnnotationExport.EXTENSION) + " ($count)" + AnnotationExport.EXTENSION
        }
        return candidate
    }

    /** Where the provider's document ID says the file is; null for a URI that is no such document. */
    private fun segmentsOf(uri: Uri): List<String>? = try {
        AnnotationPaths.segments(uri.authority, DocumentsContract.getDocumentId(uri))
    } catch (ignored: IllegalArgumentException) {
        null
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".annotations"
        const val MARKDOWN_MIME = "text/markdown"
        const val ZIP_MIME = "application/zip"
        private const val SHARE_DIR = "annotations"
        private const val ZIP_EXTENSION = ".zip"
        private val ZIP_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss")
    }
}
