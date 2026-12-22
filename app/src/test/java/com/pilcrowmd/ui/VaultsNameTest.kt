// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.screenshot.FilesSample
import com.pilcrowmd.ui.components.FilePanel
import com.pilcrowmd.ui.components.FilePanelTab
import com.pilcrowmd.ui.components.FilesScreen
import com.pilcrowmd.ui.components.PilcrowToolbar
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The screen of added folders is called "Vaults" (Obsidian's term) everywhere the user meets its name:
 * the file panel's tab, the reader menu item that opens the Vaults screen, and that screen's title. The
 * old names ("My folders", "Browse folders", "Files") must be gone from all three, or two names for one
 * place is back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class VaultsNameTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun assertNamedVaults() {
        composeRule.onNodeWithText("Vaults").assertExists()
        composeRule.onAllNodesWithText("My folders").assertCountEquals(0)
        composeRule.onAllNodesWithText("Browse folders").assertCountEquals(0)
        composeRule.onAllNodesWithText("Files").assertCountEquals(0)
    }

    @Test
    fun theFilePanelTabIsVaults() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                FilePanel(selected = FilePanelTab.RECENT, onSelect = {})
            }
        }
        assertNamedVaults()
    }

    @Test
    fun theReaderMenuItemIsVaults() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) { PilcrowToolbar(onOpenFiles = {}) }
        }
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.waitForIdle()
        assertNamedVaults()
    }

    @Test
    fun theScreenTitleIsVaults() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) { FilesScreen(state = FilesSample.loaded) }
        }
        assertNamedVaults()
    }
}
