// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.ui.screen.PANEL_PANE_WIDTH
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Hedera: the file panel's fourth tab, Annotations, leftmost on the bottom bar. Selecting it shows the
 * caller's slot and none of the labelled buttons; with no slot given it says how to make an annotation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class FilePanelAnnotationsTabTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val tabs = listOf("Annotations", "Favorites", "Recent", "Vaults")

    private fun show(
        start: FilePanelTab = FilePanelTab.RECENT,
        modifier: Modifier = Modifier,
        slot: (@Composable (Modifier) -> Unit)? = null,
    ) {
        composeRule.setContent {
            var selected by remember { mutableStateOf(start) }
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                if (slot == null) {
                    FilePanel(selected = selected, onSelect = { selected = it }, modifier = modifier)
                } else {
                    FilePanel(
                        selected = selected,
                        onSelect = { selected = it },
                        modifier = modifier,
                        hedera = FilePanelHedera(annotationsTab = slot),
                    )
                }
            }
        }
    }

    /** The bottom bar's tabs, left to right. */
    private fun tabOrder(): List<String> = tabs
        .map { label ->
            val node = composeRule.onNodeWithText(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                .fetchSemanticsNode()
            label to node.boundsInRoot.left
        }
        .sortedBy { it.second }
        .map { it.first }

    @Test
    fun annotationsIsTheLeftmostOfFourTabs() {
        show()
        assertEquals(tabs, tabOrder())
    }

    @Test
    fun selectingAnnotationsShowsTheSlotAndNoButtons() {
        show(slot = { Text("kept annotations") })
        composeRule.onNodeWithText("Annotations").performClick()
        composeRule.onNodeWithText("Annotations").assertIsSelected()
        composeRule.onNodeWithText("kept annotations").assertIsDisplayed()
        composeRule.onAllNodesWithText("Open file").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        composeRule.onAllNodesWithText("Add vault").fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test
    fun withNoSlotTheTabSaysHowToMakeOne() {
        show(start = FilePanelTab.ANNOTATIONS)
        composeRule.onNodeWithText("No annotations").assertIsDisplayed()
        composeRule.onNodeWithText("select text and tap Annotate", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun besideADocumentOnATabletTheFourTabsStillFit() {
        // S8-A144 T10: the panel's pane beside the document is PANEL_PANE_WIDTH wide.
        show(modifier = Modifier.width(PANEL_PANE_WIDTH))
        assertEquals(tabs, tabOrder())
        tabs.forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
    }
}
