// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The document toolbar's ⋮ menu has a Statistics item when it is given somewhere to go. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class OverflowMenuStatisticsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(onShowStatistics: (() -> Unit)?) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                PilcrowToolbar(onShowStatistics = onShowStatistics)
            }
        }
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun tappingStatisticsOpensThemAndClosesTheMenu() {
        var opened = 0
        show { opened++ }
        composeRule.onNodeWithText("Statistics").performClick()
        composeRule.waitForIdle()
        assertEquals(1, opened)
        composeRule.onAllNodesWithText("Save a copy").assertCountEquals(0)
    }

    @Test
    fun noCallbackNoItem() {
        show(null)
        composeRule.onNodeWithText("Save a copy").assertExists()
        composeRule.onAllNodesWithText("Statistics").assertCountEquals(0)
    }
}
