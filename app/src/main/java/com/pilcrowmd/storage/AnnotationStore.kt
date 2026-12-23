// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.domain.annotations.AnnotationHeading
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.TextPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** The annotations of every document, kept in the app's own storage until exported or discarded. */
interface AnnotationStore {
    /** Goes up with every change, so a list of all documents knows to read again. */
    val version: StateFlow<Int>

    /** The annotations of the document [uri]; null when it has none. */
    suspend fun get(uri: String): DocumentAnnotations?

    /** Replaces the document's annotations; an empty list forgets the document. */
    suspend fun put(document: DocumentAnnotations)

    suspend fun drop(uri: String)

    /** Every document that has annotations, by file name. */
    suspend fun all(): List<DocumentAnnotations>

    /** The URIs of those documents; null when one could not be read, so a missing URI proves nothing. */
    suspend fun documentUris(): Set<String>? = all().mapTo(HashSet()) { it.uri }

    /** The file name pattern for exports (`AnnotationExport.DEFAULT_PATTERN` until one is set). */
    suspend fun filePattern(): String

    /** Sets that pattern; a blank one goes back to the default. */
    suspend fun setFilePattern(pattern: String)
}

/**
 * [AnnotationStore] as one JSON file per document in [dir], named by the SHA-256 of the document's
 * URI. A file that does not read back is treated as absent.
 */
class LocalAnnotationStore(private val dir: File, private val io: CoroutineDispatcher = Dispatchers.IO) :
    AnnotationStore {

    private val mutex = Mutex()
    private val _version = MutableStateFlow(0)
    override val version: StateFlow<Int> = _version.asStateFlow()

    override suspend fun get(uri: String): DocumentAnnotations? = withContext(io) {
        mutex.withLock { read(fileOf(uri)) }
    }

    override suspend fun put(document: DocumentAnnotations) {
        if (document.annotations.isEmpty()) return drop(document.uri)
        withContext(io) {
            mutex.withLock {
                dir.mkdirs()
                val target = fileOf(document.uri)
                val temp = File(dir, target.name + TEMP_SUFFIX)
                temp.writeText(AnnotationJson.encode(document))
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
        _version.value++
    }

    override suspend fun drop(uri: String) {
        withContext(io) { mutex.withLock { fileOf(uri).delete() } }
        _version.value++
    }

    override suspend fun all(): List<DocumentAnnotations> = withContext(io) {
        mutex.withLock {
            dir.listFiles { file -> file.name.endsWith(SUFFIX) }.orEmpty()
                .mapNotNull(::read)
                .sortedWith(compareBy<DocumentAnnotations> { it.name.lowercase() }.thenBy { it.uri })
        }
    }

    override suspend fun documentUris(): Set<String>? = withContext(io) {
        mutex.withLock {
            if (!dir.exists()) return@withLock emptySet()
            val files = dir.listFiles { file -> file.name.endsWith(SUFFIX) } ?: return@withLock null
            val documents = files.map { file ->
                try {
                    AnnotationJson.decode(file.readText())
                } catch (ignored: IOException) {
                    null
                } ?: return@withLock null
            }
            documents.filter { it.annotations.isNotEmpty() }.mapTo(HashSet()) { it.uri }
        }
    }

    override suspend fun filePattern(): String = withContext(io) {
        try {
            patternFile.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }
        } catch (ignored: IOException) {
            null
        } ?: AnnotationExport.DEFAULT_PATTERN
    }

    override suspend fun setFilePattern(pattern: String) {
        withContext(io) {
            dir.mkdirs()
            if (pattern.isBlank()) patternFile.delete() else patternFile.writeText(pattern.trim())
        }
    }

    private val patternFile get() = File(dir, PATTERN_FILE)

    private fun read(file: File): DocumentAnnotations? = try {
        if (file.isFile) AnnotationJson.decode(file.readText())?.takeIf { it.annotations.isNotEmpty() } else null
    } catch (ignored: IOException) {
        null
    }

    private fun fileOf(uri: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray(Charsets.UTF_8))
        return File(dir, hash.joinToString("") { "%02x".format(it) } + SUFFIX)
    }

    private companion object {
        const val SUFFIX = ".json"
        const val TEMP_SUFFIX = ".tmp"
        const val PATTERN_FILE = "file-name-pattern.txt"
    }
}

/** A document's annotations as JSON text, and back; null for text that is not that. */
internal object AnnotationJson {

    fun encode(document: DocumentAnnotations): String = JSONObject()
        .put("uri", document.uri)
        .put("name", document.name)
        .put("annotations", JSONArray(document.annotations.map(::encode)))
        .toString()

    fun decode(text: String): DocumentAnnotations? = try {
        val json = JSONObject(text)
        val list = json.getJSONArray("annotations")
        DocumentAnnotations(
            uri = json.getString("uri"),
            name = json.getString("name"),
            annotations = (0 until list.length()).map { decode(list.getJSONObject(it)) },
        )
    } catch (ignored: JSONException) {
        null
    }

    private fun encode(a: Annotation): JSONObject = JSONObject()
        .put("id", a.id)
        .put("startBlock", a.start.block)
        .put("startOffset", a.start.offset)
        .put("endBlock", a.end.block)
        .put("endOffset", a.end.offset)
        .put("quote", a.quote)
        .put("note", a.note)
        .put("line", a.line)
        .put("onHeading", a.onHeading)
        .apply {
            a.heading?.let {
                put("headingText", it.text)
                it.anchor?.let { anchor -> put("headingAnchor", anchor) }
            }
        }

    private fun decode(json: JSONObject): Annotation = Annotation(
        id = json.getString("id"),
        start = TextPoint(json.getInt("startBlock"), json.getInt("startOffset")),
        end = TextPoint(json.getInt("endBlock"), json.getInt("endOffset")),
        quote = json.getString("quote"),
        note = json.getString("note"),
        line = json.optInt("line", 0),
        heading = if (json.has("headingText")) {
            AnnotationHeading(json.getString("headingText"), json.optString("headingAnchor").ifEmpty { null })
        } else {
            null
        },
        onHeading = json.optBoolean("onHeading", false),
    )
}
