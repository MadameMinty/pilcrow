// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The document toolbar's ⋮ menu has a Statistics item, right after My folders, when it is given somewhere to go. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class OverflowMenuStatisticsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(
        onShowStatistics: (() -> Unit)?,
        onShowFolderPictures: (() -> Unit)? = null,
        onOpenFiles: (() -> Unit)? = null,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                PilcrowToolbar(
                    onShowStatistics = onShowStatistics,
                    onShowFolderPictures = onShowFolderPictures,
                    onOpenFiles = onOpenFiles,
                )
            }
        }
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun tappingStatisticsOpensThemAndClosesTheMenu() {
        var opened = 0
        show(onShowStatistics = { opened++ })
        composeRule.onNodeWithText("Statistics").performClick()
        composeRule.waitForIdle()
        assertEquals(1, opened)
        composeRule.onAllNodesWithText("Save a copy").assertCountEquals(0)
    }

    @Test
    fun statisticsComesRightAfterMyFolders() {
        show(onShowStatistics = {}, onShowFolderPictures = {}, onOpenFiles = {})
        // Labels by resource, so renaming an item does not break the order check.
        val items = listOf(
            R.string.toolbar_save_a_copy,
            R.string.toolbar_show_folder_pictures,
            R.string.files_title,
            R.string.toolbar_statistics,
        ).map { composeRule.onNodeWithText(composeRule.activity.getString(it)).getUnclippedBoundsInRoot() }
        val tops = items.map { it.top }
        assertEquals(tops.sorted(), tops)
        // Nothing sits between the two: Statistics starts where the folders item ends.
        assertEquals(items[2].bottom.value, items[3].top.value, 0.5f)
    }

    @Test
    fun noCallbackNoItem() {
        show(null)
        composeRule.onNodeWithText("Save a copy").assertExists()
        composeRule.onAllNodesWithText("Statistics").assertCountEquals(0)
    }
}
