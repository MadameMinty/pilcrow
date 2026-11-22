// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The default is OFF: switch OFF must be exactly today's behaviour (S8-A41). Hybrid's own switch likewise. */
@RunWith(RobolectricTestRunner::class)
class FullScreenReadingPreferenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storage: LocalStorageManager
    private lateinit var scope: CoroutineScope

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("full_screen_reading_test.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `full-screen reading is OFF by default`() = runBlocking {
        assertFalse(storage.fullScreenReading.first())
    }

    @Test
    fun `the setting persists both ways`() = runBlocking {
        storage.setFullScreenReading(true)
        assertTrue(storage.fullScreenReading.first())
        storage.setFullScreenReading(false)
        assertFalse(storage.fullScreenReading.first())
    }

    @Test
    fun `full-screen Hybrid is OFF by default`() = runBlocking {
        assertFalse(storage.fullScreenHybrid.first())
    }

    @Test
    fun `the Hybrid setting persists both ways`() = runBlocking {
        storage.setFullScreenHybrid(true)
        assertTrue(storage.fullScreenHybrid.first())
        storage.setFullScreenHybrid(false)
        assertFalse(storage.fullScreenHybrid.first())
    }

    @Test
    fun `the two switches are stored apart`() = runBlocking {
        storage.setFullScreenHybrid(true)
        assertFalse(storage.fullScreenReading.first())
        storage.setFullScreenReading(true)
        storage.setFullScreenHybrid(false)
        assertTrue(storage.fullScreenReading.first())
        assertFalse(storage.fullScreenHybrid.first())
    }
}
