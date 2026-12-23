// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import com.pilcrowmd.domain.model.RenderMode
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.domain.reading.Reading
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.domain.reading.ReadingStatus.DONE
import com.pilcrowmd.domain.reading.ReadingStatus.NOT_STARTED
import com.pilcrowmd.domain.reading.ReadingStatus.STARTED
import com.pilcrowmd.domain.reading.ReadingView
import com.pilcrowmd.domain.reading.TaskCount
import com.pilcrowmd.storage.ReadingStatuses
import com.pilcrowmd.storage.ReadingStore
import com.pilcrowmd.storage.ScrollAnchor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** F66: which exits decide the status, what a visit is, and which text and reports count. */
@RunWith(RobolectricTestRunner::class)
class ReadingKeeperTest {

    private val file = Uri.parse("content://test/notes.md")
    private val other = Uri.parse("content://test/other.md")

    private class FakeStore : ReadingStore {
        val readings = HashMap<Uri, Reading>()
        var saves = 0
        override val statuses: Flow<ReadingStatuses> = flowOf(ReadingStatuses())
        override val marks = MutableSharedFlow<Uri>()

        override suspend fun readingOf(uri: Uri) = readings[uri]

        override suspend fun save(uri: Uri, reading: Reading) {
            saves++
            readings[uri] = reading
        }

        override suspend fun mark(uri: Uri, status: ReadingStatus) {
            readings[uri] = (readings[uri] ?: Reading()).marked(status)
            marks.emit(uri)
        }

        override suspend fun stamp(uri: Uri, print: String) = Unit
    }

    private val store = FakeStore()
    private val slot = DocumentSlot()
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val keeper =
        ReadingKeeper(store, scope, Dispatchers.Unconfined, slot, CoroutineScope(Dispatchers.Unconfined))

    init {
        scope.launch { slot.document.collect { keeper.onDocument(it) } }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun open(uri: Uri? = file, text: String = "text", name: String = "notes.md"): DocumentId {
        val document = Document(uri = uri, content = text, displayName = name)
        val publication = Publication(
            document = document,
            lineEnding = "LF",
            transient = false,
            openIn = ViewMode.READER,
            renderMode = if (name.endsWith(".txt")) RenderMode.PLAIN else RenderMode.MARKDOWN,
            plainToggleAvailable = false,
            headings = emptyList(),
            previewScroll = ScrollAnchor(),
            resetEditorScroll = true,
        )
        slot.publish(slot.claim(), publication, ReplacePolicy.DISCARD)
        return document.id
    }

    private fun close() = slot.publishClose(slot.claim(), ReplacePolicy.DISCARD)

    private fun DocumentId.shows(distance: Int, fits: Boolean = false) =
        keeper.reporterFor(this).onView(ReadingView(distance, viewport = 100, fits = fits))

    private fun DocumentId.userScrolls() = keeper.reporterFor(this).onUserScroll()

    private fun status(uri: Uri = file) = store.readings[uri]?.status ?: NOT_STARTED

    /** Scrolls to the end, then stops [distance] from it. */
    private fun DocumentId.readLeaving(distance: Int) {
        shows(500)
        userScrolls()
        shows(0)
        shows(distance)
    }

    @Test
    fun aFileOnlyOpenedStoresNothing() {
        open().shows(500)
        close()
        assertEquals(0, store.saves)
    }

    @Test
    fun theFirstScrollIsStoredAtOnceAndTheRestOnClosing() {
        val id = open()
        id.readLeaving(distance = 100)
        id.userScrolls()
        assertEquals(STARTED, status())
        assertEquals("one write for the whole reading", 1, store.saves)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun aLookAtTheEndAndBackIsNotDone() {
        open().readLeaving(distance = 101)
        close()
        assertEquals(STARTED, status())
    }

    @Test
    fun anotherFileLeavesThisOneToo() {
        open().readLeaving(distance = 0)
        open(other)
        assertEquals(DONE, status())
        assertEquals(NOT_STARTED, status(other))
    }

    @Test
    fun aNoteThatFitsIsDoneWhenLeftUnlessItGrew() {
        val id = open()
        id.shows(-20, fits = true)
        assertEquals(NOT_STARTED, status())
        id.shows(50, fits = false) // its picture arrived: the end was never really shown
        close()
        assertEquals(NOT_STARTED, status())

        open().shows(-20, fits = true)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun anEmptyNoteIsNeverDone() {
        open(text = "\n").shows(0, fits = true)
        close()
        assertEquals(NOT_STARTED, status())
    }

    @Test
    fun theBackgroundIsNotTheEndOfTheVisit() {
        val id = open()
        id.readLeaving(distance = 0)
        keeper.flush()
        assertEquals("kept in case the app is killed", DONE, status())
        id.shows(5_000)
        close()
        assertEquals("the reader came back and left it at the top", STARTED, status())
    }

    @Test
    fun doneStaysWhenOpenedAgainAndLeftAtTheTop() {
        open().readLeaving(distance = 0)
        close()
        open().shows(500)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun aReloadGoesOnWithTheVisitAndDropsTheOldView() {
        val before = open()
        before.readLeaving(distance = 0)
        open(text = "text, longer now")
        before.shows(0) // a late report of the old text
        close()
        assertEquals("nothing was shown of the new text", STARTED, status())
    }

    @Test
    fun aReloadedNoteLeftNearItsEndIsDone() {
        open().readLeaving(distance = 0)
        open(text = "text, longer now").shows(80)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun onlySavedTicksCount() {
        val id = open(text = "- [ ] a\n- [ ] b")
        assertEquals(TaskCount(2, 2), store.readings[file]?.tasks)
        slot.updateContent(id, "- [x] a\n- [x] b")
        close() // discarded
        assertEquals(NOT_STARTED, status())

        val saved = open(text = "- [ ] a\n- [ ] b")
        slot.updateContent(saved, "- [x] a\n- [ ] b")
        slot.markSaved(saved, "- [x] a\n- [ ] b")
        assertEquals(STARTED, status())
        slot.updateContent(saved, "- [x] a\n- [x] b")
        slot.markSaved(saved, "- [x] a\n- [x] b")
        close()
        assertEquals(DONE, status())
        assertEquals(TaskCount(0, 2), store.readings[file]?.tasks)
    }

    @Test
    fun plainTextHasNoTasks() {
        open(text = "- [ ] a", name = "notes.txt").readLeaving(distance = 0)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun aNewDocumentGetsItsStatusWithItsFile() {
        val id = open(uri = null, text = "")
        slot.updateContent(id, "typed")
        id.readLeaving(distance = 0)
        assertEquals(0, store.saves)
        slot.adoptIdentity(id, "typed", file, "notes.md", transient = false)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun aCopyGoesOnFromTheOriginalAndLeavesIt() {
        store.readings[file] = Reading(STARTED, scrolled = true)
        val id = open()
        id.shows(0)
        slot.adoptIdentity(id, "text", other, "other.md", transient = false)
        assertEquals("left near its end", DONE, status(file))
        id.shows(500)
        close()
        assertEquals(DONE, status(file))
        assertEquals(STARTED, status(other))
    }

    @Test
    fun aStatusSetByHandHoldsUntilASave() {
        store.readings[file] = Reading().marked(DONE)
        val id = open(text = "- [ ] a")
        slot.updateContent(id, "- [ ] a, more")
        close()
        assertEquals("not saved", DONE, status())

        val again = open(text = "- [ ] a")
        slot.updateContent(again, "- [ ] ab")
        slot.markSaved(again, "- [ ] ab")
        assertEquals(STARTED, status())
        slot.updateContent(again, "- [ ] a")
        slot.markSaved(again, "- [ ] a")
        assertEquals("ended, though the old text is back", STARTED, status())
    }

    @Test
    fun aStatusSetByHandOnTheOpenFileHoldsUntilItsNextSaveOrReload() = runBlocking {
        val id = open(text = "text")
        store.mark(file, DONE)
        slot.updateContent(id, "text\n- [ ] a")
        assertEquals("not saved", DONE, status())
        slot.markSaved(id, "text\n- [ ] a")
        assertEquals(STARTED, status())

        store.mark(file, DONE)
        open(text = "text\n- [ ] changed elsewhere")
        assertEquals(STARTED, status())
    }

    @Test
    fun aStatusSetByHandEndsWithAChangeMadeElsewhere() {
        store.readings[file] = Reading().marked(DONE)
        open(text = "- [ ] a")
        close()
        assertEquals(DONE, status())
        open(text = "- [ ] changed elsewhere")
        assertEquals(STARTED, status())
    }

    @Test
    fun notStartedOnTheOpenFileStartsTheVisitOver() = runBlocking {
        open().readLeaving(distance = 0)
        store.mark(file, NOT_STARTED)
        close()
        assertEquals(NOT_STARTED, status())

        // Opened at its old place, at the end, and left there.
        open().shows(0)
        close()
        assertEquals(NOT_STARTED, status())

        open().readLeaving(distance = 500)
        close()
        assertEquals(STARTED, status())
        assertNull(store.readings[file]?.byHand)
    }

    @Test
    fun notStartedOnAnOpenNoteThatFitsHoldsUntilTheNextVisit() = runBlocking {
        open().shows(0, fits = true)
        store.mark(file, NOT_STARTED)
        close()
        assertEquals(NOT_STARTED, status())
        open().shows(0, fits = true)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun aMarkOnAnotherFileChangesNothingHere() = runBlocking {
        open().readLeaving(distance = 0)
        store.mark(other, DONE)
        close()
        assertEquals(DONE, status())
    }

    @Test
    fun theLastFlushOutlivesTheViewModel() {
        open().readLeaving(distance = 0)
        scope.cancel()
        keeper.flush()
        assertEquals(DONE, status())
    }
}
