// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.SortBy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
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

/** F63: each tab's sort is there in a new store; a tab in its own order has none. */
@RunWith(RobolectricTestRunner::class)
class LocalPanelSortStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val file: File by lazy { tempFolder.newFile("panel_sorts_test.preferences_pb") }

    private val none = emptyMap<FilterTab, FileSort>()

    private fun storeOver(dataStore: DataStore<Preferences>) =
        LocalPanelSortStore(ApplicationProvider.getApplicationContext(), dataStore)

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
    fun noTabHasASortByDefault() {
        assertEquals(none, onAStart { storeOver(it).sorts() })
    }

    @Test
    fun eachTabKeepsItsOwnSortForANewStore() {
        val sorts = mapOf(
            FilterTab.RECENT to FileSort(SortBy.NAME, descending = true),
            FilterTab.VAULTS to FileSort(SortBy.MODIFIED, descending = false),
            FilterTab.FAVORITES to FileSort(SortBy.MODIFIED, descending = true),
            FilterTab.ANNOTATIONS to FileSort(SortBy.NAME, descending = false),
        )
        onAStart { data -> sorts.forEach { (tab, sort) -> storeOver(data).setSort(tab, sort) } }
        assertEquals(sorts, onAStart { storeOver(it).sorts() })

        onAStart { storeOver(it).setSort(FilterTab.RECENT, null) }
        assertEquals(sorts - FilterTab.RECENT, onAStart { storeOver(it).sorts() })
    }

    @Test
    fun aStoredValueTheTabCannotUseIsNoSort() {
        onAStart { data ->
            data.edit {
                it[stringPreferencesKey("RECENT")] = "SIZE asc"
                it[stringPreferencesKey("VAULTS")] = "NAME"
                it[stringPreferencesKey("ANNOTATIONS")] = "MODIFIED desc"
            }
        }
        assertEquals(none, onAStart { storeOver(it).sorts() })
    }

    @Test
    fun aFileThatCannotBeReadOrWrittenGivesNoSorts() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("unreadable") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("unwritable")
        }
        val store = storeOver(broken)
        store.setSort(FilterTab.RECENT, FileSort(SortBy.NAME))
        assertEquals(none, store.sorts())
    }
}
