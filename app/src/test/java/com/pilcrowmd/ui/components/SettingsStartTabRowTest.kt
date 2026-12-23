// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pilcrowmd.domain.model.StartTab
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** F61: the Settings row "Tab selected at start" names the choice, lists the four, and reports the one tapped. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsStartTabRowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var startTab by mutableStateOf<StartTab?>(StartTab.RECENT)

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(startTab = startTab, onStartTabSelected = { startTab = it }, appVersion = "1.0.0")
            }
        }
    }

    private fun choice(label: String) = composeRule.onNode(
        hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
    )

    @Test
    fun eachChoiceIsReportedAndThenNamedOnTheRow() {
        show()
        val labels = listOf(
            "Favorites" to StartTab.FAVORITES,
            "Annotations" to StartTab.ANNOTATIONS,
            "Last used" to StartTab.LAST_USED,
            "Recent" to StartTab.RECENT,
        )
        labels.forEach { (label, tab) ->
            composeRule.onNodeWithText(TITLE).performScrollTo().performClick()
            composeRule.waitForIdle()
            choice(label).performClick()
            composeRule.waitForIdle()
            assertEquals(tab, startTab)
            composeRule.onNode(hasText(TITLE) and hasText(label)).assertExists()
        }
    }

    @Test
    fun theDialogMarksTheCurrentChoice() {
        startTab = StartTab.LAST_USED
        show()
        composeRule.onNodeWithText(TITLE).performScrollTo().performClick()
        composeRule.waitForIdle()
        choice("Last used").assertIsSelected()
    }

    @Test
    fun noRowWithoutThePanel() {
        startTab = null
        show()
        composeRule.onAllNodesWithText(TITLE).assertCountEquals(0)
    }

    private companion object {
        const val TITLE = "Tab selected at start"
    }
}
