// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * M-392: the "Report an issue on GitHub" row in the FEEDBACK section, and the About card's "Based on
 * PilcrowMD by pleree" line. Each is present, is announced as a button, and a tap calls its own
 * callback and no other. Hedera hides the "Email us" row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsContactRowsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var emailTaps = 0
    private var issueTaps = 0
    private var upstreamTaps = 0
    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private val basedOn = "Based on PilcrowMD by pleree"

    private fun setSettings() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(
                    appVersion = "1.0.0",
                    onEmailUs = { emailTaps++ },
                    onReportIssue = { issueTaps++ },
                    onOpenUpstream = { upstreamTaps++ },
                )
            }
        }
    }

    @Test
    fun `the report row shows its title and subtitle`() {
        setSettings()
        composeRule.onNodeWithText("Report an issue on GitHub").performScrollTo().assertExists()
        composeRule.onNodeWithText("Opens in your browser").performScrollTo().assertExists()
    }

    @Test
    fun `there is no Email us row`() {
        setSettings()
        composeRule.onAllNodesWithText("Email us").assertCountEquals(0)
        composeRule.onAllNodesWithText("Tell us what to build").assertCountEquals(0)
    }

    @Test
    fun `tapping Report an issue calls only onReportIssue`() {
        setSettings()
        composeRule.onNodeWithText("Report an issue on GitHub").performScrollTo().performClick()
        assertEquals(0, emailTaps)
        assertEquals(1, issueTaps)
        assertEquals(0, upstreamTaps)
    }

    @Test
    fun `report issue row is a button`() {
        setSettings()
        composeRule.onNode(
            hasClickAction() and isButton and hasText("Report an issue on GitHub", substring = true),
        ).assertExists()
    }

    @Test
    fun `the About card credits upstream, and tapping the line calls only onOpenUpstream`() {
        setSettings()
        composeRule.onNode(hasClickAction() and isButton and hasText(basedOn)).performScrollTo().performClick()
        assertEquals(1, upstreamTaps)
        assertEquals(0, issueTaps)
        assertEquals(0, emailTaps)
    }
}
