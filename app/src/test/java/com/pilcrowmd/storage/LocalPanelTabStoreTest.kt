// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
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

/** F61: the tab last selected is there in a new store. */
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
    fun noLastTabByDefault() {
        assertEquals(null, onAStart { storeOver(it).lastTab.first() })
    }

    @Test
    fun theLastTabIsKeptForANewStore() {
        onAStart { storeOver(it).saveLastTab("MY_FOLDERS") }
        assertEquals("MY_FOLDERS", onAStart { storeOver(it).lastTab.first() })
    }

    @Test
    fun aFileThatCannotBeReadOrWrittenGivesNone() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("unreadable") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("unwritable")
        }
        val store = storeOver(broken)
        store.saveLastTab("FAVORITES")
        assertEquals(null, store.lastTab.first())
    }
}
