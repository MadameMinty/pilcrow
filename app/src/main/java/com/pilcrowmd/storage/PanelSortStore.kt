// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.SortBy
import kotlinx.coroutines.flow.first
import java.io.IOException

/** F63: the sort of each file panel tab. A tab in its own order has none. No function throws an I/O error. */
interface PanelSortStore {
    suspend fun sorts(): Map<FilterTab, FileSort>

    /** Null: the tab's own order. */
    suspend fun setSort(tab: FilterTab, sort: FileSort?)

    companion object {
        /** No store: every tab starts in its own order. */
        val NONE: PanelSortStore = object : PanelSortStore {
            override suspend fun sorts(): Map<FilterTab, FileSort> = emptyMap()

            override suspend fun setSort(tab: FilterTab, sort: FileSort?) = Unit
        }
    }
}

// Process-singleton, like the other preferences stores: one DataStore per file per process.
private val Context.panelSortsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "panel_sorts",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** [PanelSortStore] in its own Preferences DataStore file, `panel_sorts`: `NAME asc` under the tab's name. */
class LocalPanelSortStore(
    context: Context,
    // Injected for tests (an ephemeral store per test); production uses the process singleton.
    private val dataStore: DataStore<Preferences> = context.applicationContext.panelSortsDataStore,
) : PanelSortStore {

    override suspend fun sorts(): Map<FilterTab, FileSort> {
        val prefs = try {
            dataStore.data.first()
        } catch (_: IOException) {
            return emptyMap()
        }
        return buildMap {
            for (tab in FilterTab.entries) {
                decode(prefs[keyOf(tab)])?.takeIf { it.by.control in tab.controls }?.let { put(tab, it) }
            }
        }
    }

    override suspend fun setSort(tab: FilterTab, sort: FileSort?) {
        try {
            dataStore.edit { if (sort == null) it.remove(keyOf(tab)) else it[keyOf(tab)] = encode(sort) }
        } catch (_: IOException) {
            // Not written: the next start uses the sort before it.
        }
    }

    private fun keyOf(tab: FilterTab) = stringPreferencesKey(tab.name)
}

private const val ASCENDING = "asc"
private const val DESCENDING = "desc"

private fun encode(sort: FileSort) = "${sort.by.name} ${if (sort.descending) DESCENDING else ASCENDING}"

/** Null for text that is no sort. */
private fun decode(raw: String?): FileSort? {
    val by = SortBy.entries.firstOrNull { it.name == raw?.substringBefore(' ') } ?: return null
    return when (raw?.substringAfter(' ')) {
        ASCENDING -> FileSort(by, descending = false)
        DESCENDING -> FileSort(by, descending = true)
        else -> null
    }
}
