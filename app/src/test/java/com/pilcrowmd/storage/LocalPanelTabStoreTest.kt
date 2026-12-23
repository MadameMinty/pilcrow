// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.StartTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

/** F61: the tab at start is Recent until chosen; the choice and the last tab are there in a new store. */
@RunWith(RobolectricTestRunner::class)
class LocalPanelTabStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val file: File by lazy { tempFolder.newFile("panel_tabs_test.preferences_pb") }

    private fun storeOver(dataStore: DataStore<Preferences>) =
        LocalPanelTabStore(ApplicationProvider.getApplicationContext(), dataStore)

    /** Runs [block] on a DataStore of its own over the same file, as one start of the app would. */
    private fun <T> onAStart(block: suspend (DataStore<Preferences>) -> T): T = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        try {
            block(PreferenceDataStoreFactory.create(scope = scope) { file })
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }

    @Test
    fun recentAndNoLastTabByDefault() {
        assertEquals(PanelStart(StartTab.RECENT, null), onAStart { storeOver(it).start.first() })
    }

    @Test
    fun eachChoiceIsKeptForANewStore() {
        StartTab.entries.forEach { choice ->
            onAStart { storeOver(it).setStartTab(choice) }
            assertEquals(choice, onAStart { storeOver(it).start.first() }.choice)
        }
    }

    @Test
    fun theLastTabIsKeptWhateverTheChoice() {
        onAStart { storeOver(it).saveLastTab("MY_FOLDERS") }
        assertEquals(PanelStart(StartTab.RECENT, "MY_FOLDERS"), onAStart { storeOver(it).start.first() })

        onAStart { storeOver(it).setStartTab(StartTab.LAST_USED) }
        assertEquals(PanelStart(StartTab.LAST_USED, "MY_FOLDERS"), onAStart { storeOver(it).start.first() })
    }

    @Test
    fun anUnknownStoredChoiceReadsAsRecent() {
        onAStart { data -> data.edit { it[stringPreferencesKey("start_tab")] = "NO_SUCH_TAB" } }
        assertEquals(StartTab.RECENT, onAStart { storeOver(it).start.first() }.choice)
    }

    @Test
    fun aFileThatCannotBeReadOrWrittenGivesTheDefault() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("unreadable") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("unwritable")
        }
        val store = storeOver(broken)
        store.setStartTab(StartTab.FAVORITES)
        store.saveLastTab("FAVORITES")
        assertEquals(PanelStart(), store.start.first())
    }
}
