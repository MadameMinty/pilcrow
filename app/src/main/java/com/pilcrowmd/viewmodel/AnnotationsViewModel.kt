// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pilcrowmd.di.AppContainer
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.AnnotationPlace
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.storage.AnnotationStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** Finds where an annotation from [start] to a block is in the source; null when it cannot be told now. */
typealias AnnotationLocator = suspend (start: TextPoint, endBlock: Int) -> AnnotationPlace?

/**
 * The open document's annotations: made, changed and deleted here, and written to the
 * [AnnotationStore] after every change. A document with no URI (not saved yet) has none.
 *
 * The screen reports every document it shows through [onDocumentShown].
 */
class AnnotationsViewModel(
    private val store: AnnotationStore,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _current = MutableStateFlow<DocumentAnnotations?>(null)

    /** The open document's annotations in document order; null when it cannot have any. */
    val current: StateFlow<DocumentAnnotations?> = _current.asStateFlow()

    private val _unanchored = MutableStateFlow<Set<String>>(emptySet())

    /** The annotations whose text is no longer found in the document. */
    val unanchored: StateFlow<Set<String>> = _unanchored.asStateFlow()

    // Every change waits for the document's annotations to be read first, so none is lost to the read.
    private var load: Job? = null

    fun onDocumentShown(uri: Uri?, name: String) {
        val key = uri?.toString()
        val shown = _current.value
        if (key == shown?.uri) {
            // A rename (Save as keeps the document): the new name goes with the next write.
            if (shown != null && shown.name != name) _current.value = shown.copy(name = name)
            return
        }
        load?.cancel()
        _unanchored.value = emptySet()
        _current.value = key?.let { DocumentAnnotations(it, name, emptyList()) }
        load = key?.let {
            viewModelScope.launch {
                val stored = store.get(it) ?: return@launch
                if (_current.value?.uri == it) _current.value = stored.copy(name = name).sorted()
            }
        }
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
        load?.join()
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

    /** Forgets the open document's annotations (exported, or discarded); returns them for an undo. */
    suspend fun clearAll(): DocumentAnnotations? {
        load?.join()
        val document = _current.value?.takeIf { it.annotations.isNotEmpty() } ?: return null
        _current.value = document.copy(annotations = emptyList())
        _unanchored.value = emptySet()
        store.drop(document.uri)
        return document
    }

    /** Undo of [clearAll], or of a discard in Settings: [document]'s annotations are back. */
    fun restore(document: DocumentAnnotations) {
        viewModelScope.launch {
            load?.join()
            store.put(document)
            if (_current.value?.uri == document.uri) _current.value = document.sorted()
        }
    }

    private fun change(transform: (List<Annotation>) -> List<Annotation>): Job = viewModelScope.launch {
        load?.join()
        val document = _current.value ?: return@launch
        val changed = document.copy(annotations = transform(document.annotations)).sorted()
        if (changed == document) return@launch
        _current.value = changed
        store.put(changed)
    }

    private fun DocumentAnnotations.sorted() = copy(annotations = annotations.sortedWith(DocumentAnnotations.ORDER))

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AnnotationsViewModel(container.annotationStore) as T
        }
    }
}
