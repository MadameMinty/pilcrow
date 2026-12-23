// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import com.pilcrowmd.domain.markdown.TaskListToggle
import com.pilcrowmd.domain.model.DocumentKind
import com.pilcrowmd.domain.model.RenderMode
import com.pilcrowmd.domain.reading.Reading
import com.pilcrowmd.domain.reading.ReadingRules
import com.pilcrowmd.domain.reading.ReadingView
import com.pilcrowmd.domain.reading.Seen
import com.pilcrowmd.domain.reading.TaskCount
import com.pilcrowmd.repository.ByteFingerprint
import com.pilcrowmd.storage.ReadingStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** F66: where Read, Edit and Hybrid say what they show of one document. Called on the main thread. */
interface ReadingReporter {
    /** What the screen shows now, however it got there. */
    fun onView(view: ReadingView)

    /** The user scrolled the document: a drag, a fling or a jump they asked for, that moved it. */
    fun onUserScroll()
}

/**
 * F66: keeps the reading status of the open file.
 *
 * It watches the open document, as [DraftKeeper] does, and gathers what the screen reports until the
 * document is left: closed, replaced, or gone with the app ([flush]). [ReadingRules] then decide. Before
 * that it stores only what cannot be undone by reading on: the first scroll, and new task counts of the
 * saved text. A [flush] is not the end while the document stays open: leaving it decides again, from
 * what was known when it was opened.
 *
 * A reload is the same visit; another mode too. Unsaved text never counts.
 */
internal class ReadingKeeper(
    private val store: ReadingStore,
    /** Main; ends with the ViewModel. */
    private val scope: CoroutineScope,
    private val cpu: CoroutineDispatcher,
    private val slot: DocumentSlot,
    /** Outlives the ViewModel, so the last write is made. */
    private val writes: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    /** One visit to a document. */
    private class Session(var id: DocumentId, var uri: Uri?, var text: String, var plain: Boolean) {
        // Main thread only.
        var view: ReadingView? = null
        var scrolled = false
        var endShown = false
        var markedMeanwhile = false

        // Under [mutex] only.
        var loadedFor: Uri? = null
        var before: Reading? = null
        var written: Reading? = null
        var counted: Pair<String, TaskCount>? = null
    }

    private val enabled = store !== ReadingStore.NONE
    private val mutex = Mutex()
    private var session: Session? = null
    private var reporter: Pair<DocumentId, ReadingReporter>? = null

    init {
        if (enabled) scope.launch { store.marks.collect { onMarked() } }
    }

    /** The open document changed (every emission of the slot's document). */
    fun onDocument(doc: Document?) {
        if (!enabled) return
        val open = session
        when {
            doc == null -> {
                // After a save and close in one step only the slot has the saved text.
                open?.text = slot.baseline
                leave()
            }
            open == null || (doc.id != open.id && (doc.uri == null || doc.uri != open.uri)) -> {
                leave()
                val plain = DocumentKind.fromDisplayName(doc.displayName) == DocumentKind.PLAIN_TEXT
                session = Session(doc.id, doc.uri, savedTextOf(doc), plain).also { look(it) }
            }
            else -> goOn(open, doc)
        }
    }

    /** The app is going away, maybe for good: store the status as if the document were left now. */
    fun flush() {
        session?.let { look(it, leaving = true) }
    }

    /** Where the screen showing document [id] reports; a report for a document no longer open is dropped. */
    fun reporterFor(id: DocumentId): ReadingReporter {
        reporter?.let { (known, reporter) -> if (known == id) return reporter }
        return object : ReadingReporter {
            override fun onView(view: ReadingView) {
                val open = session?.takeIf { it.id == id } ?: return
                open.plain = slot.renderMode.value == RenderMode.PLAIN
                open.view = view
                // A note that fits may still grow (a picture arriving), so that end counts only on leaving.
                if (view.endShown && !view.fits) open.endShown = true
            }

            override fun onUserScroll() {
                val open = session?.takeIf { it.id == id && !it.scrolled } ?: return
                open.scrolled = true
                look(open)
            }
        }.also { reporter = id to it }
    }

    /** The open document was read again, edited, saved, or now has another file (Save a copy, Allow editing). */
    private fun goOn(open: Session, doc: Document) {
        val text = savedTextOf(doc)
        val moved = doc.uri != open.uri
        if (moved) look(open, leaving = true)
        if (doc.id != open.id) open.view = null
        val changed = moved || doc.id != open.id || text !== open.text
        open.id = doc.id
        open.uri = doc.uri
        open.text = text
        if (changed) look(open)
    }

    private fun savedTextOf(doc: Document) = if (doc.dirty) slot.baseline else doc.content

    private fun leave() {
        session?.let { look(it, leaving = true) }
        session = null
    }

    /** Applies the rules to what was seen so far, in the order of the calls, and stores what changed. */
    private fun look(open: Session, leaving: Boolean = false) {
        val uri = open.uri ?: return // no file yet: nothing to keep it by
        val text = open.text
        val plain = open.plain
        val view = open.view.takeIf { leaving && text.isNotBlank() }
        val seen = Seen(
            scrolled = open.scrolled,
            endShown = open.endShown || view?.endShown == true,
            leftNearEnd = view?.nearEnd == true,
            readWhole = view != null && view.fits && view.endShown && !open.markedMeanwhile,
        )
        writes.launch(start = CoroutineStart.UNDISPATCHED) {
            mutex.withLock { withContext(cpu) { open.record(uri, text, plain, seen) } }
        }
    }

    private suspend fun Session.record(at: Uri, text: String, plain: Boolean, seen: Seen) {
        if (loadedFor != at) {
            // A file without a status of its own (a new copy, say) goes on from the document's.
            written = store.readingOf(at)
            before = written ?: before
            loadedFor = at
        }
        val from = before ?: Reading()
        val print = if (from.byHand == null) null else ByteFingerprint.of(text)
        val next = ReadingRules.next(from, seen.copy(tasks = if (plain) TaskCount() else tasksOf(text), print = print))
        // For the rest of the visit: a status by hand that ended stays ended, one without a print has this one.
        if (from.byHand != null) before = if (next.byHand == null) from.withoutHand() else from.copy(print = next.print)
        if (next == (written ?: Reading())) return
        store.save(at, next)
        written = next
    }

    private fun Session.tasksOf(text: String): TaskCount {
        counted?.let { (known, tasks) -> if (known === text) return tasks }
        val boxes = TaskListToggle.taskBoxOffsets(text, 0, text.length)
        return TaskCount(open = boxes.count { text[it] == ' ' }, total = boxes.size).also { counted = text to it }
    }

    /** The user set a status: if it is the open file's, this visit starts over from it. */
    private suspend fun onMarked() {
        val open = session ?: return
        val text = open.text
        mutex.withLock {
            val at = open.loadedFor ?: return
            val stored = store.readingOf(at)
            if (stored?.copy(print = null) == open.written?.copy(print = null)) return
            // It holds for this text, whatever the next look sees.
            open.before = if (stored?.byHand != null && stored.print == null) {
                stored.copy(print = withContext(cpu) { ByteFingerprint.of(text) })
            } else {
                stored
            }
            open.written = stored
            open.scrolled = false
            open.endShown = false
            open.markedMeanwhile = true
        }
    }
}
