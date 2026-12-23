// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.reading.Reading
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.domain.reading.TaskCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

/** F66: a file has one reading record under all its URIs; saved positions are taken in once. */
@RunWith(RobolectricTestRunner::class)
class LocalReadingStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var file: File
    private lateinit var dataStore: DataStore<Preferences>

    private val storage = "content://com.android.externalstorage.documents"
    private val picked = Uri.parse("$storage/document/primary%3AWork%2Fa.md")
    private val inVault = Uri.parse("$storage/tree/primary%3AWork/document/primary%3AWork%2Fa.md")
    private val media = Uri.parse("content://com.android.providers.media.documents/document/document%3A112")
    private val other = Uri.parse("content://test/other.md")

    private val mediaStore = FileAliases { uri ->
        if (uri == other) emptySet() else setOf(mediaRowKey(112), fileKey(inVault))
    }

    private val full = Reading(
        byRules = ReadingStatus.STARTED,
        byHand = ReadingStatus.DONE,
        print = "12:ab",
        scrolled = true,
        endShown = true,
        tasks = TaskCount(open = 2, total = 5),
    )

    @Before
    fun setUp() {
        file = File(tempFolder.root, "reading.preferences_pb")
        openDataStore()
    }

    private fun openDataStore() {
        scope = CoroutineScope(Dispatchers.IO + Job())
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
    }

    @After
    fun tearDown() = runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }

    private fun store(data: DataStore<Preferences> = dataStore, positions: Map<Uri, ScrollAnchor> = emptyMap()) =
        LocalReadingStore(ApplicationProvider.getApplicationContext(), mediaStore, { positions }, data)

    private suspend fun LocalReadingStore.status(uri: Uri) = statuses.first().of(uri)

    @Test
    fun nothingIsKnownByDefault() = runBlocking {
        assertNull(store().readingOf(picked))
        assertEquals(ReadingStatus.NOT_STARTED, store().status(picked))
    }

    @Test
    fun aReadingIsKeptForANewStoreWithAllItsFields() = runBlocking {
        listOf(full, Reading(tasks = TaskCount(1, 1))).forEach { reading ->
            store().save(picked, reading)
            scope.coroutineContext[Job]!!.cancelAndJoin()
            openDataStore()
            assertEquals(reading, store().readingOf(picked))
            assertNull(store().readingOf(other))
        }
    }

    @Test
    fun everyUriOfAFileFindsItInTheListOfStatusesToo() = runBlocking {
        val store = store()
        store.save(media, full)
        listOf(picked, inVault, media).forEach {
            assertEquals(full, store.readingOf(it))
            assertEquals("$it", ReadingStatus.DONE, store.status(it))
        }
        store.save(inVault, Reading(ReadingStatus.STARTED))
        listOf(picked, inVault, media).forEach { assertEquals("$it", ReadingStatus.STARTED, store.status(it)) }
    }

    @Test
    fun savedPositionsBelowTheTopAreTakenInOnceAsStarted() = runBlocking {
        val store = store(positions = mapOf(picked to ScrollAnchor(0, -40), other to ScrollAnchor(0, 0)))
        assertEquals(ReadingStatus.STARTED, store.status(inVault))
        assertEquals(ReadingStatus.NOT_STARTED, store.status(other))

        // Set to Not started: the old position does not bring it back, not in a new store either.
        store.mark(picked, ReadingStatus.NOT_STARTED)
        val later = store(positions = mapOf(picked to ScrollAnchor(3, 0), other to ScrollAnchor(3, 0)))
        assertEquals(ReadingStatus.NOT_STARTED, later.status(picked))
        assertEquals(ReadingStatus.NOT_STARTED, later.status(other))
    }

    @Test
    fun aSavedPositionCountsUnderEveryUriOfItsFile() = runBlocking {
        val store = store(positions = mapOf(media to ScrollAnchor(3, 0)))
        listOf(picked, inVault, media).forEach { assertEquals("$it", ReadingStatus.STARTED, store.status(it)) }
    }

    @Test
    fun recordsAreReadAndWrittenOffTheCallersThread() = runBlocking {
        val threads = mutableSetOf<Thread>()
        val watched = object : DataStore<Preferences> {
            override val data = dataStore.data.onEach { threads += Thread.currentThread() }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) =
                dataStore.updateData {
                    threads += Thread.currentThread()
                    transform(it)
                }
        }
        val store = store(data = watched)
        store.mark(picked, ReadingStatus.DONE)
        store.stamp(picked, "1:a")
        assertEquals("1:a", store.readingOf(picked)?.print)
        assertFalse("$threads", Thread.currentThread() in threads)
    }

    @Test
    fun aMarkIsStoredThenToldAndTakesOneStamp() = runBlocking {
        val store = store()
        val told = async(start = CoroutineStart.UNDISPATCHED) { store.marks.first() }
        store.mark(picked, ReadingStatus.DONE)
        assertEquals(picked, told.await())
        assertEquals(ReadingStatus.DONE, store.status(inVault))

        store.stamp(inVault, "1:a")
        store.stamp(inVault, "2:b")
        assertEquals("1:a", store.readingOf(picked)?.print)
    }

    @Test
    fun aStampWithoutAMarkIsIgnored() = runBlocking {
        val store = store()
        store.stamp(picked, "1:a")
        assertNull(store.readingOf(picked))
        store.save(picked, Reading(ReadingStatus.DONE))
        store.stamp(picked, "1:a")
        assertNull(store.readingOf(picked)?.print)
    }

    @Test
    fun aRecordThatDoesNotParseIsSkipped() = runBlocking {
        val good = "DONE\t\t\t1\t1\t0\t0\t${Uri.encode(fileKey(other))}"
        dataStore.edit {
            it[stringPreferencesKey("records")] = "NOPE\t\t\t1\t1\t0\t0\tx\nDONE\t\t\t1\t1\ty\t0\tx\nDONE\n\n$good"
        }
        assertEquals(Reading(ReadingStatus.DONE, scrolled = true, endShown = true), store().readingOf(other))
        assertNull(store().readingOf(Uri.parse("x")))
    }

    @Test
    fun aStoreThatCannotBeReadOrWrittenKnowsNothing() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("unreadable") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("unwritable")
        }
        val store = store(data = broken)
        store.mark(picked, ReadingStatus.DONE)
        store.save(picked, full)
        assertNull(store.readingOf(picked))
        assertEquals(ReadingStatus.NOT_STARTED, store.status(picked))
    }
}
