// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.ui.theme.CodeFonts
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
 * The code font is stored apart from the reading font (`code_font_id` next to `font_set_id`). A user who
 * never picked one keeps the code font their reading font came with: Book had IBM Plex Mono, every other
 * set JetBrains Mono. Its ligatures are a third setting (`code_ligatures`), on unless turned off.
 */
@RunWith(RobolectricTestRunner::class)
class CodeFontPreferenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var storage: LocalStorageManager
    private lateinit var scope: CoroutineScope

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(Dispatchers.IO + Job())
        dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("code_font_test.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    /** What an older version left behind: a reading font id and no code font. */
    private fun storedByAnOlderVersion(fontSetId: String) = runBlocking {
        dataStore.edit { it[stringPreferencesKey("font_set_id")] = fontSetId }
    }

    @Test
    fun `a fresh install reads Classic with JetBrains Mono`() = runBlocking {
        assertEquals("source", storage.fontSetId.first())
        assertEquals(CodeFonts.JETBRAINS_MONO.id, storage.codeFontId.first())
    }

    @Test
    fun `an upgrading user keeps the code font of their font set`() {
        val expected = mapOf(
            "source" to CodeFonts.JETBRAINS_MONO,
            "book" to CodeFonts.IBM_PLEX_MONO,
            "modern" to CodeFonts.JETBRAINS_MONO,
            // Ids of an earlier lineup, read as Classic.
            "literata" to CodeFonts.JETBRAINS_MONO,
            "inter" to CodeFonts.JETBRAINS_MONO,
        )
        expected.forEach { (fontSetId, code) ->
            storedByAnOlderVersion(fontSetId)
            assertEquals("font_set_id=$fontSetId", code.id, runBlocking { storage.codeFontId.first() })
            assertEquals("the reading font is unchanged", fontSetId, runBlocking { storage.fontSetId.first() })
        }
    }

    @Test
    fun `an explicit code font wins over the font set`() = runBlocking {
        storedByAnOlderVersion("book")
        storage.saveCodeFontId(CodeFonts.JETBRAINS_MONO.id)
        assertEquals(CodeFonts.JETBRAINS_MONO.id, storage.codeFontId.first())

        storedByAnOlderVersion("source")
        storage.saveCodeFontId(CodeFonts.IBM_PLEX_MONO.id)
        assertEquals(CodeFonts.IBM_PLEX_MONO.id, storage.codeFontId.first())
    }

    @Test
    fun `each choice round-trips on its own`() = runBlocking {
        storage.saveFontSetId("modern")
        storage.saveCodeFontId(CodeFonts.IBM_PLEX_MONO.id)
        assertEquals("modern", storage.fontSetId.first())
        assertEquals(CodeFonts.IBM_PLEX_MONO.id, storage.codeFontId.first())

        storage.saveFontSetId("book")
        assertEquals("a new reading font keeps the code font", CodeFonts.IBM_PLEX_MONO.id, storage.codeFontId.first())
        storage.saveCodeFontId(CodeFonts.JETBRAINS_MONO.id)
        assertEquals("a new code font keeps the reading font", "book", storage.fontSetId.first())
        assertEquals(CodeFonts.JETBRAINS_MONO.id, storage.codeFontId.first())
    }

    @Test
    fun `code ligatures are on by default`() = runBlocking {
        assertEquals(true, storage.codeLigatures.first())
        storedByAnOlderVersion("book")
        assertEquals("an upgrade keeps them on", true, storage.codeLigatures.first())
    }

    @Test
    fun `code ligatures round-trip apart from the fonts`() = runBlocking {
        storage.saveCodeFontId(CodeFonts.IBM_PLEX_MONO.id)
        storage.setCodeLigatures(false)
        assertEquals(false, storage.codeLigatures.first())
        assertEquals(CodeFonts.IBM_PLEX_MONO.id, storage.codeFontId.first())

        storage.saveFontSetId("modern")
        storage.saveCodeFontId(CodeFonts.JETBRAINS_MONO.id)
        assertEquals("a font choice keeps them off", false, storage.codeLigatures.first())
        storage.setCodeLigatures(true)
        assertEquals(true, storage.codeLigatures.first())
    }

    @Test
    fun `a new reading font does not change a code font never picked`() = runBlocking {
        storedByAnOlderVersion("book")
        storage.saveFontSetId("source")
        assertEquals(CodeFonts.IBM_PLEX_MONO.id, storage.codeFontId.first())

        storedByAnOlderVersion("modern")
        dataStore.edit { it.remove(stringPreferencesKey("code_font_id")) }
        storage.saveFontSetId("book")
        assertEquals(CodeFonts.JETBRAINS_MONO.id, storage.codeFontId.first())
    }

    @Test
    fun `the slashed zero is off until set, and stays as set`() = runBlocking {
        assertEquals(false, storage.codeSlashedZero.first())
        storage.setCodeSlashedZero(true)
        assertEquals(true, storage.codeSlashedZero.first())
    }
}
