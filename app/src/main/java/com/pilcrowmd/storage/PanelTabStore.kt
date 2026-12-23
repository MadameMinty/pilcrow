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
import com.pilcrowmd.domain.model.StartTab
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException

/** What decides the panel's tab at start: the setting, and the name of the tab last selected (null: none yet). */
data class PanelStart(val choice: StartTab = StartTab.RECENT, val lastTab: String? = null)

/** Hedera: which tab the file panel starts on. */
interface PanelTabStore {
    val start: Flow<PanelStart>

    suspend fun setStartTab(choice: StartTab)

    /** Kept whatever the setting is, so Last used works from the first start after it is chosen. */
    suspend fun saveLastTab(name: String)

    companion object {
        /** No store: the panel always starts on Recent. */
        val NONE: PanelTabStore = object : PanelTabStore {
            override val start: Flow<PanelStart> = flowOf(PanelStart())

            override suspend fun setStartTab(choice: StartTab) = Unit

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
    private val startTabKey = stringPreferencesKey("start_tab")
    private val lastTabKey = stringPreferencesKey("last_tab")

    override val start: Flow<PanelStart> =
        dataStore.data
            .map { prefs ->
                val choice = StartTab.entries.firstOrNull { it.name == prefs[startTabKey] } ?: StartTab.RECENT
                PanelStart(choice, prefs[lastTabKey])
            }
            // The panel waits for this answer, so a file that cannot be read gives the default.
            .catch { if (it is IOException) emit(PanelStart()) else throw it }
            .distinctUntilChanged()

    override suspend fun setStartTab(choice: StartTab) = write(startTabKey, choice.name)

    override suspend fun saveLastTab(name: String) = write(lastTabKey, name)

    private suspend fun write(key: Preferences.Key<String>, value: String) {
        try {
            dataStore.edit { it[key] = value }
        } catch (_: IOException) {
            // Not written: the next start uses the value before it. Nothing else depends on it.
        }
    }
}
