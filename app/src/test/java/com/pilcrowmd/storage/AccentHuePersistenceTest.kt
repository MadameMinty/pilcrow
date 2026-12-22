// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.storage

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.test.core.app.ApplicationProvider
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
 * Settings > Theme > Hue: the offset survives a restart, is 0 until set, and is kept within one turn.
 * The "restart" is a second [LocalStorageManager] over the same file, opened after the first store's
 * scope has ended, so the value can only come from disk.
 */
@RunWith(RobolectricTestRunner::class)
class AccentHuePersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()

    private fun open(file: File, stored: Int? = null): LocalStorageManager = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val scope = CoroutineScope(Dispatchers.IO + Job()).also { scopes += it }
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        if (stored != null) dataStore.edit { it[intPreferencesKey("accent_hue")] = stored }
        LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    @Test
    fun `unset, the hue is 0`() = runBlocking {
        assertEquals(0, open(tempFolder.newFile("unset.preferences_pb")).accentHue.first())
    }

    @Test
    fun `the hue survives a restart`() = runBlocking {
        val file = tempFolder.newFile("hue.preferences_pb")
        val first = open(file)
        first.setAccentHue(180)
        assertEquals(180, first.accentHue.first())

        scopes.single().coroutineContext[Job]!!.cancelAndJoin()

        assertEquals(180, open(file).accentHue.first())
    }

    @Test
    fun `the hue is kept within one turn`() = runBlocking {
        val store = open(tempFolder.newFile("turn.preferences_pb"))
        store.setAccentHue(370)
        assertEquals(10, store.accentHue.first())
        store.setAccentHue(-90)
        assertEquals(270, store.accentHue.first())
    }

    @Test
    fun `a stored value outside one turn reads within it`() = runBlocking {
        assertEquals(30, open(tempFolder.newFile("odd.preferences_pb"), stored = 390).accentHue.first())
    }
}
