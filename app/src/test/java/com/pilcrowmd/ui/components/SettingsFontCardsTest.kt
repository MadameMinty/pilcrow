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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The two font cards: each holds its font and its size, so the sliders carry no title of their own
 * and are named for TalkBack; the code card also holds ligatures and line numbers, and the ligatures
 * switch is off for a font that has none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsFontCardsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var codeFontId by mutableStateOf(CodeFonts.JETBRAINS_MONO.id)
    private var ligatureChanges = 0
    private var lineNumberChanges = 0
    private val isSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(
                    codeFontId = codeFontId,
                    onCodeFontSelected = { codeFontId = it },
                    codeLigatures = true,
                    onCodeLigaturesChanged = { ligatureChanges++ },
                    onLineNumbersChanged = { lineNumberChanges++ },
                    appVersion = "1.0.0",
                )
            }
        }
    }

    @Test
    fun `the size sliders have no title on screen and are named for TalkBack`() {
        show()
        composeRule.onNodeWithText("Reading text size").assertDoesNotExist()
        composeRule.onNodeWithText("Code text size").assertDoesNotExist()
        composeRule.onNode(hasContentDescription("Reading text size")).performScrollTo().assertExists()
        composeRule.onNode(hasContentDescription("Code text size")).performScrollTo().assertExists()
    }

    @Test
    fun `with JetBrains Mono the ligatures switch is on and can be turned`() {
        show()
        composeRule.onNode(hasText("Code ligatures", substring = true) and isSwitch)
            .performScrollTo().assertIsEnabled().assertIsOn().performClick()
        assertEquals(1, ligatureChanges)
    }

    @Test
    fun `with IBM Plex Mono the ligatures switch is off, disabled, and says why`() {
        show()
        composeRule.onNodeWithText("IBM Plex Mono").performScrollTo().performClick()
        composeRule.onNode(hasText("IBM Plex Mono has no ligatures", substring = true) and isSwitch)
            .performScrollTo().assertIsNotEnabled().assertIsOff().performClick()
        assertEquals("the stored choice is kept for the other font", 0, ligatureChanges)
    }

    @Test
    fun `line numbers sit in the code card and still switch`() {
        show()
        composeRule.onNode(hasText("Line numbers", substring = true) and isSwitch).performScrollTo().performClick()
        assertEquals(1, lineNumberChanges)
    }

    @Test
    fun `the slashed zero switch sits in the code card, off until turned`() {
        var turned: Boolean? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(onCodeSlashedZeroChanged = { turned = it }, appVersion = "1.0.0")
            }
        }
        composeRule.onNode(hasText("Slashed zero", substring = true) and isSwitch)
            .performScrollTo().assertIsOff().performClick()
        assertEquals(true, turned)
    }
}
