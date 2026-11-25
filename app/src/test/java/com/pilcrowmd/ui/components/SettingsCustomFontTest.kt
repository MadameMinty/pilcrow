// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pilcrowmd.ui.theme.CUSTOM_FONT_ID
import com.pilcrowmd.ui.theme.CustomFont
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontKind
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Each font choice ends in "Choose a font file…", which asks for a file for that kind of font, and
 * lists the user's own font by its name once there is one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsCustomFontTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val asked = mutableListOf<FontKind>()
    private val inDialog = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun show(codeFontId: String = "jetbrains_mono", customCodeFont: CustomFont? = null) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(
                    codeFontId = codeFontId,
                    customCodeFont = customCodeFont,
                    onChooseFontFile = { asked += it },
                    appVersion = "1.0.0",
                )
            }
        }
    }

    @Test
    fun `each font dialog asks for a file for its own kind`() {
        show()
        composeRule.onNodeWithText("Reading font").performScrollTo().performClick()
        composeRule.onNodeWithText("Choose a font file…").performClick()
        composeRule.onNodeWithText("Code font").performScrollTo().performClick()
        composeRule.onNodeWithText("Choose a font file…").performClick()
        assertEquals(listOf(FontKind.READING, FontKind.CODE), asked)
        composeRule.onNodeWithText("Choose a font file…").assertDoesNotExist()
    }

    @Test
    fun `the user's own font is listed by name and shown as the choice`() {
        // No such file: the name still shows, in the fallback font.
        show(codeFontId = CUSTOM_FONT_ID, customCodeFont = CustomFont("My Mono", "/no/such/file.font"))
        composeRule.onNode(hasText("Code font") and !inDialog).performScrollTo()
            .assertTextContains("My Mono").performClick()
        composeRule.onNode(hasText("My Mono") and inDialog).assertIsSelected()
        composeRule.onNode(hasText("Iosevka") and inDialog).assertExists()
    }

    @Test
    fun `without a file of the user's the custom id shows the default font`() {
        show(codeFontId = CUSTOM_FONT_ID)
        composeRule.onNodeWithText("Code font").performScrollTo().assertTextContains("JetBrains Mono")
    }
}
