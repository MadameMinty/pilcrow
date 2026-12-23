// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Hedera: Reset hints in Settings shows the panel's swipe hint again. */
@RunWith(RobolectricTestRunner::class)
class PanelHintResetTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resetShowsTheSwipeHintAndTheButtonLabelsAgain() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val store = LocalPanelHintStore(
            ApplicationProvider.getApplicationContext(),
            PreferenceDataStoreFactory.create(scope = scope) { tempFolder.newFile("panel_hints_reset.preferences_pb") },
        )
        store.markSwipeHintShown()
        assertEquals(true, store.swipeHintShown.first())
        store.markButtonTapped(PanelButton.OPEN_FILE)
        assertEquals(setOf(PanelButton.OPEN_FILE), store.tappedButtons.first())
        store.resetHints()
        assertEquals(false, store.swipeHintShown.first())
        assertEquals(emptySet<PanelButton>(), store.tappedButtons.first())
        scope.coroutineContext[Job]!!.cancelAndJoin()
    }
}
