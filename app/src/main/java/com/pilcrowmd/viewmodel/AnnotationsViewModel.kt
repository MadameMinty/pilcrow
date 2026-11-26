// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pilcrowmd.di.AppContainer
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.domain.annotations.AnnotationPlace
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.repository.AnnotationExporter
import com.pilcrowmd.repository.AnnotationShares
import com.pilcrowmd.repository.ExportedFile
import com.pilcrowmd.repository.SavedExport
import com.pilcrowmd.storage.AnnotationStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.util.UUID

/** Finds where an annotation from [start] to a block is in the source; null when it cannot be told now. */
typealias AnnotationLocator = suspend (start: TextPoint, endBlock: Int) -> AnnotationPlace?

/** A save waiting for the system picker: whose annotations, and the time the file is dated. */
data class PendingAnnotationSave(val uris: List<String>, val at: LocalDateTime)

/** A file ready to share, and the [token] by which the share sheet's pick is reported back. */
data class AnnotationShare(val file: ExportedFile, val token: String)

/**
 * Annotations: the open document's, made, changed and deleted here, and every document's for
 * Settings. The [AnnotationStore] is the truth: each change is written to it, and what is shown
 * follows it, so an export or a discard from either place shows in both.
 *
 * An export clears what it exported: a save once it is written, a share once the share sheet
 * reports a pick (`shareChosen`). [cleared] keeps the last clearing for an undo.
 *
 * The screen reports every document it shows through [onDocumentShown]; one with no URI (not saved
 * yet) has no annotations.
 */
@Suppress("TooManyFunctions") // One per thing the reader, the drawer and Settings do with annotations.
class AnnotationsViewModel(
    private val store: AnnotationStore,
    private val exporter: AnnotationExporter? = null,
    shareChosen: Flow<String> = emptyFlow(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _current = MutableStateFlow<DocumentAnnotations?>(null)

    /** The open document's annotations in document order; null when it cannot have any. */
    val current: StateFlow<DocumentAnnotations?> = _current.asStateFlow()

    private val _unanchored = MutableStateFlow<Set<String>>(emptySet())

    /** The open document's annotations whose text is no longer found in it. */
    val unanchored: StateFlow<Set<String>> = _unanchored.asStateFlow()

    private val _all = MutableStateFlow<List<DocumentAnnotations>>(emptyList())

    /** Every document that has annotations, by file name. */
    val all: StateFlow<List<DocumentAnnotations>> = _all.asStateFlow()

    private val _cleared = MutableStateFlow<List<DocumentAnnotations>>(emptyList())

    /** What the last export or discard cleared, until undone or dismissed. */
    val cleared: StateFlow<List<DocumentAnnotations>> = _cleared.asStateFlow()

    private val _filePattern = MutableStateFlow(AnnotationExport.DEFAULT_PATTERN)

    /** The file name pattern for exports, as set in Settings. */
    val filePattern: StateFlow<String> = _filePattern.asStateFlow()

    /** Kept here so it outlives the screen while the picker is up (a rotation). */
    var pendingSave: PendingAnnotationSave? = null

    // One change at a time, each on what the one before left.
    private val mutex = Mutex()
    private val pendingShares = HashMap<String, List<String>>()

    init {
        viewModelScope.launch { _filePattern.value = store.filePattern() }
        viewModelScope.launch { store.version.collect { follow() } }
        viewModelScope.launch { shareChosen.collect { token -> pendingShares.remove(token)?.let { clear(it) } } }
    }

    fun onDocumentShown(uri: Uri?, name: String) {
        val key = uri?.toString()
        val shown = _current.value
        if (key == shown?.uri) {
            // A rename (Save as keeps the document): the new name goes with the next write.
            if (shown != null && shown.name != name) _current.value = shown.copy(name = name)
            return
        }
        _unanchored.value = emptySet()
        _current.value = key?.let { DocumentAnnotations(it, name, emptyList()) }
        viewModelScope.launch { follow() }
    }

    /** Shows what the store holds: the open document's annotations, and the list of all. */
    private suspend fun follow() = mutex.withLock {
        _current.value?.let { shown ->
            val stored = store.get(shown.uri)?.annotations.orEmpty().sortedWith(DocumentAnnotations.ORDER)
            if (_current.value?.uri == shown.uri && stored != shown.annotations) {
                _current.value = shown.copy(annotations = stored)
                _unanchored.value = _unanchored.value.intersect(stored.map { it.id }.toSet())
            }
        }
        _all.value = store.all()
    }

    fun add(range: ReaderSelectionRange, quote: String, note: String, place: AnnotationPlace?) = change { annotations ->
        annotations + Annotation(
            id = newId(),
            start = range.start,
            end = range.end,
            quote = quote,
            note = note.trim(),
            line = place?.line ?: 0,
            heading = place?.heading,
            onHeading = place?.onHeading ?: false,
        )
    }

    fun setNote(id: String, note: String) = change { annotations ->
        annotations.map { if (it.id == id) it.copy(note = note.trim()) else it }
    }

    fun delete(id: String) = change { annotations -> annotations.filterNot { it.id == id } }

    /**
     * The reader found where each annotation is now ([com.pilcrowmd.domain.annotations.AnnotationPlacement]):
     * one that moved is stored at its new place, one not found is unanchored.
     */
    fun onPlaced(uri: Uri?, places: Map<String, ReaderSelectionRange?>) {
        if (uri?.toString() != _current.value?.uri) return
        _unanchored.value = places.filterValues { it == null }.keys
        change { annotations ->
            annotations.map { a ->
                val at = places[a.id]
                if (at == null || at == a.range) a else a.copy(start = at.start, end = at.end)
            }
        }
    }

    /** Works out every anchored annotation's line and heading again, before an export or a close. */
    suspend fun refreshPlaces(locate: AnnotationLocator) {
        val document = _current.value ?: return
        val lost = _unanchored.value
        val places = document.annotations.filterNot { it.id in lost }
            .associate { it.id to locate(it.start, it.end.block) }
        change { annotations ->
            annotations.map { a ->
                val place = places[a.id]
                if (place ==
                    null
                ) {
                    a
                } else {
                    a.copy(line = place.line, heading = place.heading, onHeading = place.onHeading)
                }
            }
        }.join()
    }

    /**
     * The document [from] is now reached as [to] (the user picked its file again, under another
     * address): its annotations move there, joining any that [to] already has.
     */
    fun moveTo(from: String, to: String): Job = viewModelScope.launch {
        if (from == to) return@launch
        mutex.withLock {
            val moved = store.get(from) ?: return@withLock
            val there = store.get(to)?.annotations.orEmpty()
            val joined = (there + moved.annotations).distinctBy { it.id }.sortedWith(DocumentAnnotations.ORDER)
            store.put(DocumentAnnotations(to, moved.name, joined))
            store.drop(from)
        }
        follow()
    }

    private fun change(transform: (List<Annotation>) -> List<Annotation>): Job = viewModelScope.launch {
        mutex.withLock {
            val shown = _current.value ?: return@withLock
            // The store, not the screen, is what a change builds on: the screen may not have followed yet.
            val stored = store.get(shown.uri)?.annotations.orEmpty()
            val changed = transform(stored).sortedWith(DocumentAnnotations.ORDER)
            if (_current.value?.uri == shown.uri) _current.value = shown.copy(annotations = changed)
            if (changed != stored) store.put(shown.copy(annotations = changed))
        }
    }

    // ---- export ---------------------------------------------------------------------------------

    /** Settings: the file name pattern; blank goes back to the default. */
    fun setFilePattern(pattern: String) {
        _filePattern.value = pattern.trim().ifEmpty { AnnotationExport.DEFAULT_PATTERN }
        viewModelScope.launch { store.setFilePattern(pattern) }
    }

    /** The stored annotations of each of [uris] that has any, in that order. */
    suspend fun documents(uris: List<String>): List<DocumentAnnotations> = uris.mapNotNull { store.get(it) }

    /** The file name to offer for a save of [documents]; null with no exporter. */
    fun suggestedName(documents: List<DocumentAnnotations>, pattern: String, at: LocalDateTime): String? =
        exporter?.suggestedName(documents, pattern, at)

    fun mimeType(documents: List<DocumentAnnotations>): String? = exporter?.mimeType(documents)

    /**
     * Writes the annotations of [uris] to [target] and, once written, clears them. Null when
     * nothing was written.
     */
    suspend fun save(target: Uri, uris: List<String>, pattern: String, at: LocalDateTime): SavedExport? {
        val documents = documents(uris)
        if (documents.isEmpty()) return null
        val saved = exporter?.save(target, documents, pattern, at)?.getOrNull() ?: return null
        clear(documents.map { it.uri })
        return saved
    }

    /**
     * A file with the annotations of [uris] to hand to the share sheet. They are cleared when
     * `shareChosen` reports the token; backing out of the sheet keeps them.
     */
    suspend fun share(uris: List<String>, pattern: String, at: LocalDateTime): AnnotationShare? {
        val documents = documents(uris)
        if (documents.isEmpty()) return null
        val file = exporter?.shareable(documents, pattern, at)?.getOrNull() ?: return null
        val token = newId()
        pendingShares[token] = documents.map { it.uri }
        return AnnotationShare(file, token)
    }

    /** Discard: forgets the annotations of [uris]; [cleared] holds them for an undo. */
    fun discard(uris: List<String>) {
        viewModelScope.launch { clear(uris) }
    }

    private suspend fun clear(uris: List<String>) {
        val gone = mutex.withLock { documents(uris).onEach { store.drop(it.uri) } }
        if (gone.isNotEmpty()) _cleared.value = gone
    }

    /** Puts back what the last export or discard cleared. */
    fun undoClear() {
        val back = _cleared.value
        _cleared.value = emptyList()
        viewModelScope.launch { mutex.withLock { back.forEach { store.put(it) } } }
    }

    fun dismissCleared() {
        _cleared.value = emptyList()
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AnnotationsViewModel(
                container.annotationStore,
                container.annotationExporter,
                AnnotationShares.chosen,
            ) as T
        }
    }
}
