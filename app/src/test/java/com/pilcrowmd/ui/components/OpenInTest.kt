// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.PanelFavoriteRow
import com.pilcrowmd.viewmodel.PanelFolderRow
import com.pilcrowmd.viewmodel.PanelFolderUi
import com.pilcrowmd.viewmodel.PanelRecentRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** F65: where "Open in…" is offered (file rows that can open, the reader's ⋮), and the dialog it opens. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class OpenInTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_800_000_000_000L
    private val uri = Uri.parse("content://p/doc/a")
    private val calls = mutableListOf<String>()

    private fun showPanel(tab: FilePanelTab, state: FilePanelState) {
        val menu: FileRowMenu = { at, name -> listOf(PanelMenuAction(OPEN_IN) { calls += "$name $at" }) }
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme, LocalFileRowMenu provides menu) {
                FilePanel(
                    selected = tab,
                    onSelect = {},
                    state = state,
                    actions = FilePanelActions(onOpenNote = { calls += "open $it" }),
                )
            }
        }
    }

    private fun recent(available: Boolean = true, missing: Boolean = false) = showPanel(
        FilePanelTab.RECENT,
        FilePanelState(
            recentRows = listOf(PanelRecentRow(uri, "a.md", "Notes", now, available, missing)),
            nowMillis = now,
        ),
    )

    private fun favorite(available: Boolean = true, missing: Boolean = false) = showPanel(
        FilePanelTab.FAVORITES,
        FilePanelState(
            favoriteRows = listOf(PanelFavoriteRow(uri, "a.md", "Notes", now, null, available, missing)),
            nowMillis = now,
        ),
    )

    private fun note(loading: Boolean = false) = showPanel(
        FilePanelTab.MY_FOLDERS,
        FilePanelState(
            openFolder = PanelFolderUi.Shown(
                listOf("Notes"),
                emptyList(),
                listOf(
                    PanelFolderRow.Folder("w", "Work", noteCount = 1, marked = false),
                    PanelFolderRow.Note("a", "a.md", uri, now, marked = false),
                ),
            ),
            openFolderName = "Notes",
            isLoading = loading,
            nowMillis = now,
        ),
    )

    private fun talkBackActions(name: String = "a.md"): List<String> =
        composeRule.onNode(hasText(name) and hasClickAction()).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    private fun longPressAndTapOpenIn() {
        composeRule.onNodeWithText("a.md").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(OPEN_IN).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("a.md $uri"), calls)
        composeRule.onAllNodesWithText(OPEN_IN).assertCountEquals(0) // the menu closed
    }

    @Test
    fun aRecentRowOffersItBeforeRemove() {
        recent()
        assertEquals(listOf(OPEN_IN, "Remove from Recent"), talkBackActions())
        longPressAndTapOpenIn()
    }

    @Test
    fun aFavoriteOffersItBeforeRemove() {
        favorite()
        assertEquals(listOf(OPEN_IN, "Remove from Favorites"), talkBackActions())
        longPressAndTapOpenIn()
    }

    @Test
    fun aVaultNoteOffersItOnLongPressAndASubfolderHasNoMenu() {
        note()
        assertEquals(listOf(OPEN_IN), talkBackActions())
        assertEquals(emptyList<String>(), talkBackActions("Work"))
        longPressAndTapOpenIn()
    }

    @Test
    fun aRecentRowThatLostAccessDoesNotOfferIt() {
        recent(available = false)
        assertEquals(listOf("Remove from Recent"), talkBackActions())
    }

    @Test
    fun aMissingRecentFileDoesNotOfferIt() {
        recent(missing = true)
        assertEquals(listOf("Remove from Recent"), talkBackActions())
    }

    @Test
    fun aFavoriteThatLostAccessDoesNotOfferIt() {
        favorite(available = false)
        assertEquals(listOf("Remove from Favorites"), talkBackActions())
    }

    @Test
    fun aMissingFavoriteDoesNotOfferIt() {
        favorite(missing = true)
        assertEquals(listOf("Remove from Favorites"), talkBackActions())
    }

    @Test
    fun aNoteTappedWhileAnotherFileLoadsStillDoesNothing() {
        note(loading = true)
        composeRule.onNodeWithText("a.md").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(OPEN_IN).assertCountEquals(0)
        assertEquals(emptyList<String>(), calls)
    }

    private fun showToolbar(onOpenIn: (() -> Unit)?) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                PilcrowToolbar(onShowStatistics = {}, onOpenIn = onOpenIn, onOpenSettings = {})
            }
        }
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun theReaderMenuHasItBetweenStatisticsAndSettings() {
        showToolbar { calls += "asked" }
        val tops = listOf("Statistics", OPEN_IN, "Settings")
            .map { composeRule.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)

        composeRule.onNodeWithText(OPEN_IN).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("asked"), calls)
        composeRule.onAllNodesWithText("Statistics").assertCountEquals(0)
    }

    @Test
    fun theReaderMenuLeavesItOutWithoutAFile() {
        showToolbar(null)
        composeRule.onNodeWithText("Statistics").assertExists()
        composeRule.onAllNodesWithText(OPEN_IN).assertCountEquals(0)
    }

    private val chosen = mutableListOf<ViewMode?>()
    private var dismissed = 0

    private fun showDialog(mode: ViewMode?, openingMode: ViewMode = ViewMode.HYBRID) = composeRule.setContent {
        CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
            OpenInChoices(mode, openingMode, onSelected = { chosen += it }, onDismiss = { dismissed++ })
        }
    }

    private fun choice(label: String) = composeRule.onNode(
        hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
    )

    @Test
    fun defaultNamesTheModeOfTheSettingAndIsMarkedWithoutAnOwnMode() {
        showDialog(mode = null, openingMode = ViewMode.EDITOR)
        choice("Default (Edit)").assertIsSelected().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun eachRowReportsItsModeAndCloses() {
        showDialog(mode = ViewMode.READER)
        choice("Read").assertIsSelected()
        listOf("Default (Hybrid)", "Read", "Edit", "Hybrid").forEach { choice(it).performClick() }
        composeRule.waitForIdle()
        assertEquals(listOf(null, ViewMode.READER, ViewMode.EDITOR, ViewMode.HYBRID), chosen)
        assertEquals(4, dismissed)
    }

    private companion object {
        const val OPEN_IN = "Open in…"
    }
}
