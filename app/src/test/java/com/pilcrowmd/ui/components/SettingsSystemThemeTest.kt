// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** The Theme dialog's two "System" choices: selected instead of the stored theme while one is on. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsSystemThemeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var follows by mutableStateOf(false)
    private var night by mutableStateOf(ThemeMode.DARK)
    private var picked: ThemeMode? = null

    /** The Theme row: its title and the current choice, one button. */
    private val row get() = composeRule.onNode(hasText("Theme") and !inDialog)

    private val inDialog = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    /** The dialog row whose whole label is [label]: "Dark" is not "System (Dark)". */
    private fun option(label: String) = composeRule.onNode(hasTextExactly(label) and inDialog)

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(
                    themeMode = ThemeMode.DARK,
                    onThemeSelected = { picked = it },
                    themeFollowsSystem = follows,
                    systemNightTheme = night,
                    onFollowSystemTheme = {
                        follows = true
                        night = it
                    },
                    appVersion = "1.0.0",
                )
            }
        }
    }

    @Test
    fun `System takes the selection from the stored theme`() {
        show()
        row.assertTextContains("Dark").performClick()
        option("Dark").assertIsSelected()
        option("System (Dark)").assertIsNotSelected().performClick()
        row.assertTextContains("System (Dark)").performClick()
        option("System (Dark)").assertIsSelected()
        option("Dark").assertIsNotSelected()
        option("System (AMOLED)").assertIsNotSelected().performClick()
        assertEquals(ThemeMode.AMOLED, night)
        row.assertTextContains("System (AMOLED)")
    }

    @Test
    fun `a theme picked while following the system is reported`() {
        follows = true
        show()
        row.performClick()
        option("Light").performClick()
        assertEquals(ThemeMode.LIGHT, picked)
    }
}
