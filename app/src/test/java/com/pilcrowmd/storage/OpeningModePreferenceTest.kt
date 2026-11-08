// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The Opening mode setting (M-90, widened to Read, Edit and Hybrid): Hybrid until chosen otherwise,
 * the choice persists, and the switch it replaced is read as the mode it meant.
 */
@RunWith(RobolectricTestRunner::class)
class OpeningModePreferenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storage: LocalStorageManager
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(Dispatchers.IO + Job())
        dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("opening_mode_test.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `Hybrid by default`() = runBlocking {
        assertEquals(ViewMode.HYBRID, storage.openingMode.first())
    }

    @Test
    fun `every choice persists`() = runBlocking {
        ViewMode.entries.forEach { mode ->
            storage.setOpeningMode(mode)
            assertEquals(mode, storage.openingMode.first())
        }
    }

    @Test
    fun `the old edit-mode switch is read as Edit when it was on and Read when it was turned off`() = runBlocking {
        val legacy = booleanPreferencesKey("open_in_edit_mode")
        dataStore.edit { it[legacy] = true }
        assertEquals(ViewMode.EDITOR, storage.openingMode.first())
        dataStore.edit { it[legacy] = false }
        assertEquals(ViewMode.READER, storage.openingMode.first())
    }

    @Test
    fun `a stored choice wins over the old switch`() = runBlocking {
        dataStore.edit { it[booleanPreferencesKey("open_in_edit_mode")] = true }
        storage.setOpeningMode(ViewMode.HYBRID)
        assertEquals(ViewMode.HYBRID, storage.openingMode.first())
    }

    @Test
    fun `an unknown stored name falls back to the default`() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("opening_mode")] = "SPLIT" }
        assertEquals(ViewMode.HYBRID, storage.openingMode.first())
    }
}
