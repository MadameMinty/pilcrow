// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * M-92: the AMOLED choice survives a restart through the existing storage abstraction — the theme is
 * stored by name, so a new [ThemeMode] needs no new mechanism. The "restart" is a second
 * [LocalStorageManager] over the same file, opened after the first store's scope has ended, so the
 * value can only come from disk.
 */
@RunWith(RobolectricTestRunner::class)
class ThemeModePersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()

    private fun open(file: File): LocalStorageManager {
        val context: Context = ApplicationProvider.getApplicationContext()
        val scope = CoroutineScope(Dispatchers.IO + Job()).also { scopes += it }
        return LocalStorageManager(context, PreferenceDataStoreFactory.create(scope = scope) { file })
    }

    /** A store whose file already holds [stored], as an earlier version of the app left it. */
    private suspend fun open(file: File, vararg stored: Pair<String, Any>): LocalStorageManager {
        val context: Context = ApplicationProvider.getApplicationContext()
        val scope = CoroutineScope(Dispatchers.IO + Job()).also { scopes += it }
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        dataStore.edit { prefs ->
            stored.forEach { (name, value) ->
                when (value) {
                    is Boolean -> prefs[booleanPreferencesKey(name)] = value
                    else -> prefs[stringPreferencesKey(name)] = value.toString()
                }
            }
        }
        return LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    @Test
    fun `AMOLED survives a restart`() = runBlocking {
        val file = tempFolder.newFile("theme_mode_test.preferences_pb")
        val first = open(file)
        first.setThemeMode(ThemeMode.AMOLED)
        assertEquals(ThemeMode.AMOLED, first.themeMode.first())

        scopes.single().coroutineContext[Job]!!.cancelAndJoin()

        assertEquals(ThemeMode.AMOLED, open(file).themeMode.first())
    }

    @Test
    fun `Follow system and the night theme survive a restart, and default to on and Dark`() = runBlocking {
        val file = tempFolder.newFile("follow_system_test.preferences_pb")
        val first = open(file)
        assertEquals("Hedera: a new install follows the system", true, first.followSystemTheme.first())
        assertEquals(ThemeMode.DARK, first.nightTheme.first())
        first.setFollowSystemTheme(true)
        first.setNightTheme(ThemeMode.AMOLED)

        scopes.single().coroutineContext[Job]!!.cancelAndJoin()

        val second = open(file)
        assertEquals(true, second.followSystemTheme.first())
        assertEquals(ThemeMode.AMOLED, second.nightTheme.first())
    }

    @Test
    fun `picking a fixed theme turns Follow system off in the same write`() = runBlocking {
        val store = open(tempFolder.newFile("fixed_theme_test.preferences_pb"))
        store.setFollowSystemTheme(true)
        store.setThemeMode(ThemeMode.LIGHT)
        assertEquals(false, store.followSystemTheme.first())
        assertEquals(ThemeMode.LIGHT, store.themeMode.first())
    }

    @Test
    fun `a stored theme alone means a fixed theme`() = runBlocking {
        val store = open(tempFolder.newFile("stored_theme_test.preferences_pb"), "theme_mode" to "LIGHT")
        assertEquals(false, store.followSystemTheme.first())
    }

    @Test
    fun `the System choice stored under Hedera's earlier keys is kept`() = runBlocking {
        val store = open(
            tempFolder.newFile("legacy_keys_test.preferences_pb"),
            "theme_mode" to "LIGHT",
            "theme_follows_system" to true,
            "theme_system_night" to "AMOLED",
        )
        assertEquals(true, store.followSystemTheme.first())
        assertEquals(ThemeMode.AMOLED, store.nightTheme.first())
        // THE CONTROL: the keys upstream reads win once written.
        store.setNightTheme(ThemeMode.DARK)
        store.setThemeMode(ThemeMode.LIGHT)
        assertEquals(false, store.followSystemTheme.first())
        assertEquals(ThemeMode.DARK, store.nightTheme.first())
    }

    @Test
    fun `Confirm before exit defaults to on and survives a restart`() = runBlocking {
        val file = tempFolder.newFile("confirm_exit_test.preferences_pb")
        val first = open(file)
        assertEquals(true, first.confirmExit.first())
        first.setConfirmExit(false)

        scopes.single().coroutineContext[Job]!!.cancelAndJoin()

        assertEquals(false, open(file).confirmExit.first())
    }
}
