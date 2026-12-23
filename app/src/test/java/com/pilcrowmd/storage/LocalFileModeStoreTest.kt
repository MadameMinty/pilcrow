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
import com.pilcrowmd.domain.model.ViewMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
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

/** F65: a file has one own mode under all its URIs, and none by default. */
@RunWith(RobolectricTestRunner::class)
class LocalFileModeStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var file: File
    private lateinit var dataStore: DataStore<Preferences>

    // One file: from the picker, inside a vault, as the media provider names it, and as Downloads does.
    private val picked = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AWork%2Fa.md")
    private val inVault = Uri.parse(
        "content://com.android.externalstorage.documents/tree/primary%3AWork/document/primary%3AWork%2Fa.md",
    )
    private val media = Uri.parse("content://com.android.providers.media.documents/document/document%3A112")
    private val download = Uri.parse("content://com.android.providers.downloads.documents/document/msf%3A112")
    private val other = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AWork%2Fb.md")

    private var aliasesAsked = 0

    // What the media store answers for that file; [folderGranted]: a vault covers it.
    private var folderGranted = true
    private val mediaStore = FileAliases { uri ->
        aliasesAsked++
        when (uri) {
            picked, inVault -> setOf(mediaRowKey(112))
            media, download -> setOfNotNull(mediaRowKey(112), fileKey(inVault).takeIf { folderGranted })
            else -> emptySet()
        }
    }

    @Before
    fun setUp() {
        file = tempFolder.newFile("file_modes_test.preferences_pb")
        openDataStore()
    }

    private fun openDataStore() {
        scope = CoroutineScope(Dispatchers.IO + Job())
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
    }

    @After
    fun tearDown() = runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }

    private fun store(aliases: FileAliases = mediaStore, data: DataStore<Preferences> = dataStore) =
        LocalFileModeStore(ApplicationProvider.getApplicationContext(), aliases, data)

    private suspend fun stored(): String? = dataStore.data.first()[stringPreferencesKey("records")]

    @Test
    fun noneByDefaultAndNoAliasIsAskedFor() = runBlocking {
        assertNull(store().modeOf(picked))
        assertEquals(0, aliasesAsked)
    }

    @Test
    fun eachModeIsKeptForANewStoreAndForThatFileOnly() = runBlocking {
        ViewMode.entries.forEach { mode ->
            store().setMode(picked, mode)
            scope.coroutineContext[Job]!!.cancelAndJoin()
            openDataStore()
            assertEquals(mode, store().modeOf(picked))
            assertNull(store().modeOf(other))
        }
    }

    @Test
    fun defaultStoresNothing() = runBlocking {
        val store = store()
        store.setMode(picked, ViewMode.READER)
        store.setMode(picked, null)
        assertNull(store.modeOf(picked))
        assertNull(stored())
    }

    @Test
    fun aModeSetUnderAnyUriHoldsUnderEveryOther() = runBlocking {
        val uris = listOf(picked, inVault, media, download)
        val store = store()
        uris.forEach { set ->
            store.setMode(set, ViewMode.EDITOR)
            uris.forEach { asked -> assertEquals("set as $set, asked as $asked", ViewMode.EDITOR, store.modeOf(asked)) }
            uris.forEach { cleared ->
                store.setMode(set, ViewMode.EDITOR)
                store.setMode(cleared, null)
                assertNull("set as $set, cleared as $cleared", stored())
            }
        }
    }

    @Test
    fun aVaultAddedAfterTheModeWasSetStillFindsIt() = runBlocking {
        folderGranted = false
        store().setMode(media, ViewMode.EDITOR)
        folderGranted = true
        assertEquals(ViewMode.EDITOR, store().modeOf(inVault))
    }

    @Test
    fun theLastChoiceWinsAndLeavesOneRecord() = runBlocking {
        val store = store()
        store.setMode(other, ViewMode.READER)
        store.setMode(picked, ViewMode.READER)
        store.setMode(media, ViewMode.EDITOR)
        store.setMode(inVault, ViewMode.HYBRID)
        assertEquals(ViewMode.HYBRID, store.modeOf(media))
        assertEquals(ViewMode.READER, store.modeOf(other))
        assertEquals(2, stored()!!.lines().size)
    }

    @Test
    fun carryKeepsTheModeUnderBothUris() = runBlocking {
        val sent = Uri.parse("content://some.mail/attachment/7")
        val store = store()
        store.setMode(sent, ViewMode.EDITOR)
        store.carry(from = sent, to = picked)
        listOf(sent, picked, media).forEach { assertEquals(ViewMode.EDITOR, store.modeOf(it)) }
        assertEquals(1, stored()!!.lines().size)
    }

    @Test
    fun carryOfAFileWithoutAModeLeavesTheOtherAlone() = runBlocking {
        val store = store()
        store.setMode(picked, ViewMode.READER)
        store.carry(from = other, to = picked)
        assertEquals(ViewMode.READER, store.modeOf(picked))
        assertNull(store.modeOf(other))
    }

    @Test
    fun aReadWaitsForTheChoiceMadeBeforeIt() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val slowAliases = FileAliases {
            runBlocking { release.await() }
            emptySet()
        }
        val store = store(slowAliases)
        launch(start = CoroutineStart.UNDISPATCHED) { store.setMode(picked, ViewMode.EDITOR) }
        val asked = async(start = CoroutineStart.UNDISPATCHED) { store.modeOf(picked) }
        assertFalse("the read overtook the write", asked.isCompleted)
        release.complete(Unit)
        assertEquals(ViewMode.EDITOR, asked.await())
    }

    @Test
    fun aRecordThatDoesNotParseIsSkipped() = runBlocking {
        dataStore.edit {
            it[stringPreferencesKey("records")] =
                "NO_SUCH_MODE\tx\nREADER\n\nEDITOR\t${Uri.encode(fileKey(other))}"
        }
        assertEquals(ViewMode.EDITOR, store().modeOf(other))
        assertNull(store().modeOf(Uri.parse("x")))
    }

    @Test
    fun aFileThatCannotBeReadOrWrittenGivesNoMode() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("unreadable") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("unwritable")
        }
        val store = store(data = broken)
        store.setMode(picked, ViewMode.READER)
        store.carry(picked, media)
        assertNull(store.modeOf(picked))
    }
}
