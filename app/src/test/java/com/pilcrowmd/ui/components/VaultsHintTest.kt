// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * F24: the Vaults hint points at the file panel's Vaults tab. The tab is on the bottom bar, so the
 * bubble stands over it, wholly on screen, its arrow down at the tab; a tap on it closes it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class VaultsHintTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val text = "Add a folder of Markdown files as a vault to keep it one tap away"

    @Test
    fun theBubbleStandsOverTheVaultsTabUntilTapped() {
        var shown by mutableStateOf(true)
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                HintHost {
                    FilePanel(
                        selected = FilePanelTab.RECENT,
                        onSelect = {},
                        hedera = FilePanelHedera(
                            onTabIcon = { tab ->
                                if (shown && tab == FilePanelTab.MY_FOLDERS) HintPopupAbove(text) { shown = false }
                            },
                        ),
                    )
                }
            }
        }
        val bubble = composeRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        val tab = composeRule.onNodeWithText("Vaults").fetchSemanticsNode().boundsInRoot
        val screenHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height
        // The tab's node is the whole bar item; its icon starts INSET under the item's top, and the
        // bubble's arrow (under the bubble's box) reaches down to it.
        val inset = with(composeRule.density) { ICON_INSET.toPx() }
        assertTrue("over the tab's icon: $bubble vs $tab", bubble.top < tab.top && bubble.bottom <= tab.top + inset)
        assertTrue("on screen: $bubble", bubble.top >= 0f && bubble.bottom <= screenHeight)
        assertTrue("at the tab: $bubble vs $tab", bubble.left < tab.right && bubble.right > tab.left)

        composeRule.onNodeWithText(text).performClick()
        composeRule.onNodeWithText(text).assertDoesNotExist()
    }

    private companion object {
        val ICON_INSET = 16.dp
    }
}
