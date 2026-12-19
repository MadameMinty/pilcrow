// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Theme card: Follow system takes the selection from the stored theme and shows the night choice. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsSystemThemeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var theme by mutableStateOf(ThemeMode.DARK)
    private var follows by mutableStateOf(false)
    private var night by mutableStateOf(ThemeMode.DARK)

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(
                    themeMode = theme,
                    onThemeSelected = {
                        theme = it
                        follows = false
                    },
                    followSystemTheme = follows,
                    onFollowSystemThemeSelected = { follows = true },
                    nightTheme = night,
                    onNightThemeSelected = { night = it },
                    appVersion = "1.0.0",
                )
            }
        }
    }

    @Test
    fun `Follow system takes the selection from the stored theme`() {
        show()
        composeRule.onNodeWithText("Dark").assertIsSelected()
        composeRule.onNodeWithText("Theme at night").assertDoesNotExist()
        composeRule.onNodeWithText("Follow system").assertIsNotSelected().performClick()
        composeRule.onNodeWithText("Follow system").assertIsSelected()
        // Dark shows twice now: in the fixed row, unselected, and in the night row, selected.
        val darks = composeRule.onAllNodesWithText("Dark")
        darks[0].assertIsNotSelected()
        darks[1].assertIsSelected()
    }

    @Test
    fun `the night row offers Dark and AMOLED and reports the pick`() {
        follows = true
        show()
        composeRule.onNodeWithText("Theme at night").assertExists()
        composeRule.onAllNodesWithText("Light").assertCountEquals(1)
        composeRule.onAllNodesWithText("AMOLED")[1].performClick()
        assertEquals(ThemeMode.AMOLED, night)
        composeRule.onAllNodesWithText("AMOLED")[1].assertIsSelected()
        composeRule.onAllNodesWithText("AMOLED")[0].assertIsNotSelected()
    }

    @Test
    fun `a theme picked while following the system ends it`() {
        follows = true
        show()
        composeRule.onNodeWithText("Light").performClick()
        assertEquals(ThemeMode.LIGHT, theme)
        composeRule.onNodeWithText("Light").assertIsSelected()
        composeRule.onNodeWithText("Follow system").assertIsNotSelected()
        composeRule.onNodeWithText("Theme at night").assertDoesNotExist()
    }
}
