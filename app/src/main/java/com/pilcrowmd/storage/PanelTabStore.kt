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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Hedera: the tab last selected in the file panel, for the "Last used" start tab. */
interface PanelTabStore {
    /** Its name; null: none selected yet. */
    val lastTab: Flow<String?>

    /** Kept whatever the setting is, so Last used works from the first start after it is chosen. */
    suspend fun saveLastTab(name: String)

    companion object {
        /** No store: no tab was ever selected. */
        val NONE: PanelTabStore = object : PanelTabStore {
            override val lastTab: Flow<String?> = flowOf(null)

            override suspend fun saveLastTab(name: String) = Unit
        }
    }
}

// Process-singleton, like the other preferences stores: one DataStore per file per process.
private val Context.panelTabsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "panel_tabs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** [PanelTabStore] in its own Preferences DataStore file, `panel_tabs`. */
class LocalPanelTabStore(
    context: Context,
    // Injected for tests (an ephemeral store per test); production uses the process singleton.
    private val dataStore: DataStore<Preferences> = context.applicationContext.panelTabsDataStore,
) : PanelTabStore {
    private val lastTabKey = stringPreferencesKey("last_tab")

    override val lastTab: Flow<String?> =
        dataStore.data
            .map { it[lastTabKey] }
            // The panel waits for this answer, so a file that cannot be read gives none.
            .catch { if (it is IOException) emit(null) else throw it }
            .distinctUntilChanged()

    override suspend fun saveLastTab(name: String) {
        try {
            dataStore.edit { it[lastTabKey] = name }
        } catch (_: IOException) {
            // Not written: the next start uses the tab before it. Nothing else depends on it.
        }
    }
}
