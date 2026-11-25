// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** The Theme card's "System" choice: one of four, selected instead of the stored theme while it is on. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsSystemThemeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var follows by mutableStateOf(false)
    private var picked: ThemeMode? = null

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(
                    themeMode = ThemeMode.DARK,
                    onThemeSelected = { picked = it },
                    themeFollowsSystem = follows,
                    onFollowSystemTheme = { follows = true },
                    appVersion = "1.0.0",
                )
            }
        }
    }

    @Test
    fun `System takes the selection from the stored theme`() {
        show()
        composeRule.onNodeWithText("Dark").assertIsSelected()
        composeRule.onNodeWithText("System").assertIsNotSelected().performClick()
        composeRule.onNodeWithText("System").assertIsSelected()
        composeRule.onNodeWithText("Dark").assertIsNotSelected()
    }

    @Test
    fun `a theme picked while following the system is reported`() {
        follows = true
        show()
        composeRule.onNodeWithText("Light").performClick()
        assertEquals(ThemeMode.LIGHT, picked)
    }
}
