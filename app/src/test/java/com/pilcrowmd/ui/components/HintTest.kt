// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.storage.LocalStorageManager
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The one-time hints: which one is due, that a seen one never comes back, and the annotations hint
 * in its panel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class HintTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Suppress("LongParameterList") // Mirrors hintToShow, one default per condition.
    private fun due(
        enabled: Boolean = true,
        seen: Set<String>? = emptySet(),
        startScreenShown: Boolean = false,
        annotationsPanelOpen: Boolean = false,
        modeButtonShown: Boolean = true,
        mode: ViewMode = ViewMode.READER,
        canEdit: Boolean = true,
    ) = hintToShow(enabled, seen, startScreenShown, annotationsPanelOpen, modeButtonShown, mode, canEdit)

    @Test
    fun `Read and Edit show the Hybrid hint, Hybrid does not`() {
        assertEquals(Hint.HYBRID_LONG_PRESS, due(mode = ViewMode.READER))
        assertEquals(Hint.HYBRID_LONG_PRESS, due(mode = ViewMode.EDITOR))
        assertNull(due(mode = ViewMode.HYBRID))
    }

    @Test
    fun `the Hybrid hint needs its button on screen and a document that can be edited`() {
        assertNull("no toolbar, or something covers it", due(modeButtonShown = false))
        assertNull("too large to edit: Hybrid is not on offer", due(canEdit = false))
    }

    @Test
    fun `the start screen shows the Vaults hint, then the Open hint, each once`() {
        assertEquals(Hint.VAULTS, due(startScreenShown = true, modeButtonShown = false))
        assertEquals(
            "then the Open hint, at the next touch",
            Hint.OPEN_LONG_PRESS,
            due(startScreenShown = true, modeButtonShown = false, seen = setOf(Hint.VAULTS.id)),
        )
        assertNull(
            due(
                startScreenShown = true,
                modeButtonShown = false,
                seen = setOf(Hint.VAULTS.id, Hint.OPEN_LONG_PRESS.id),
            ),
        )
    }

    @Test
    fun `the open annotations panel shows its own hint instead`() {
        assertEquals(Hint.ANNOTATIONS_EXPORT, due(annotationsPanelOpen = true, modeButtonShown = false))
        assertNull(
            "seen: nothing in the panel, and not the other hint under it",
            due(annotationsPanelOpen = true, seen = setOf(Hint.ANNOTATIONS_EXPORT.id)),
        )
    }

    @Test
    fun `a seen hint, an unread store and a switched-off screen show nothing`() {
        assertNull(due(seen = setOf(Hint.HYBRID_LONG_PRESS.id)))
        assertNull("not read yet: do not flash a hint that was seen", due(seen = null))
        assertNull(due(enabled = false))
    }

    @Test
    fun `a seen hint is stored for good`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val storage = LocalStorageManager(
            context,
            PreferenceDataStoreFactory.create(scope = scope) { tempFolder.newFile("hints.preferences_pb") },
        )
        assertEquals(emptySet<String>(), storage.seenHints.first())
        storage.markHintSeen(Hint.HYBRID_LONG_PRESS.id)
        storage.markHintSeen(Hint.ANNOTATIONS_EXPORT.id)
        assertEquals(setOf("hybrid_long_press", "annotations_export"), storage.seenHints.first())
        storage.resetHints()
        assertEquals("reset: every hint is due again", emptySet<String>(), storage.seenHints.first())
        scope.cancel()
    }

    @Test
    fun `the annotations panel shows its hint only when asked, and a tap on it reports`() {
        var dismissed = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                AnnotationsDrawer(onExportHintDismissed = { dismissed++ })
            }
        }
        composeRule.onNodeWithText("Saving or sharing your annotations clears them from the app").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `the annotations panel has no hint by default`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) { AnnotationsDrawer() }
        }
        composeRule.onNodeWithText("Saving or sharing", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a hint shows under its control until tapped`() {
        var shown by mutableStateOf(true)
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                HintHost {
                    Box {
                        Text("Vaults")
                        if (shown) HintPopup("About vaults") { shown = false }
                    }
                }
            }
        }
        composeRule.onNodeWithText("About vaults").assertExists().performClick()
        composeRule.onNodeWithText("About vaults").assertDoesNotExist()
        composeRule.onNodeWithText("Vaults").assertExists()
    }

    @Test
    fun `Settings has a Reset hints row only when handed its action, and a tap runs it`() {
        var resets = 0
        var offered by mutableStateOf(true)
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(onResetHints = if (offered) ({ resets++ }) else null, appVersion = "1.0.0")
            }
        }
        composeRule.onNodeWithText("Reset hints").performScrollTo().performClick()
        assertEquals(1, resets)
        offered = false
        composeRule.onNodeWithText("Reset hints").assertDoesNotExist()
    }

    @Test
    fun `without a host a hint shows nothing and breaks nothing`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                Box {
                    Text("Vaults")
                    HintPopup("About vaults") {}
                }
            }
        }
        composeRule.onNodeWithText("About vaults").assertDoesNotExist()
        composeRule.onNodeWithText("Vaults").assertExists()
    }
}
