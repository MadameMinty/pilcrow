// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.FolderRowUi
import com.pilcrowmd.viewmodel.PanelFavoriteRow
import com.pilcrowmd.viewmodel.PanelRecentRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A list of the panel, not the pager around it: both scroll. */
internal fun hasVerticalScroll() = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

/** Hedera: a swipe left or right on the file panel changes its tab, and removes nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class FilePanelSwipeTabsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_800_000_000_000L
    private val uri = Uri.parse("content://p/trip")
    private var selected by mutableStateOf(FilePanelTab.RECENT)
    private val calls = mutableListOf<String>()

    private fun show(tab: FilePanelTab = FilePanelTab.RECENT) {
        selected = tab
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                FilePanel(
                    selected = selected,
                    onSelect = {
                        calls += it.name
                        selected = it
                    },
                    state = FilePanelState(
                        recentRows = listOf(PanelRecentRow(uri, "recent.md", "Notes", now, true, false)),
                        favoriteRows = listOf(PanelFavoriteRow(uri, "star.md", "Notes", now, now, true, false)),
                        folderRows = listOf(FolderRowUi(uri, "Work", null, true, false, storage = "Internal storage")),
                        nowMillis = now,
                    ),
                    actions = FilePanelActions(
                        onRemoveRecent = { calls += "remove" },
                        onRemoveFavorite = { calls += "remove" },
                        onRemoveFolder = { calls += "remove" },
                        onOpenRecent = { calls += "open" },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun swipeRowLeft(name: String) {
        composeRule.onNodeWithText(name).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
    }

    @Test
    fun aSwipeOnARowGoesToTheNextTabAndRemovesNothing() {
        show(FilePanelTab.FAVORITES)
        swipeRowLeft("star.md")
        composeRule.onNodeWithText("recent.md").assertIsDisplayed()
        composeRule.onNodeWithText("Recent").assertIsSelected()
        swipeRowLeft("recent.md")
        composeRule.onNodeWithText("Work").assertIsDisplayed()
        // The last tab: nothing further, and the row stays.
        swipeRowLeft("Work")
        composeRule.onNodeWithText("Work").assertIsDisplayed()
        assertEquals(listOf("RECENT", "MY_FOLDERS"), calls)
    }

    @Test
    fun aSwipeRightGoesBackATab() {
        show()
        composeRule.onNodeWithText("recent.md").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("star.md").assertIsDisplayed()
        assertEquals(listOf("FAVORITES"), calls)
    }

    @Test
    fun aTapAcrossTabsSelectsOnlyTheTappedOne() {
        show(FilePanelTab.ANNOTATIONS)
        composeRule.onNodeWithText("Vaults").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Work").assertIsDisplayed()
        assertEquals(listOf("MY_FOLDERS"), calls)
    }

    @Test
    fun aSecondTapDuringTheSlideWins() {
        show(FilePanelTab.ANNOTATIONS)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("Vaults").performClick()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNodeWithText("Favorites").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("star.md").assertIsDisplayed()
        assertEquals(listOf("MY_FOLDERS", "FAVORITES"), calls)
    }

    @Test
    fun aShortDragSpringsBack() {
        show()
        composeRule.onRoot().performTouchInput {
            down(center)
            repeat(5) {
                advanceEventTime(100)
                moveBy(Offset(-width / 40f, 0f))
            }
            advanceEventTime(500)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("recent.md").assertIsDisplayed()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun theTipComingInLateIsSeenAndLeavesTheFirstRowInPlace() {
        var pending by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                FilePanel(
                    selected = selected,
                    onSelect = { selected = it },
                    state = FilePanelState(
                        recentRows = (1..30).map {
                            PanelRecentRow(Uri.parse("content://p/$it"), "file$it.md", null, now, true, false)
                        },
                        swipeHintPending = pending,
                        nowMillis = now,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        pending = true
        composeRule.onNodeWithText("Swipe left or right", substring = true).assertIsDisplayed()
        pending = false
        composeRule.onNodeWithText("Vaults").performClick()
        composeRule.onNodeWithText("Recent").performClick()
        composeRule.onNodeWithText("file1.md").assertIsDisplayed()
    }
}
