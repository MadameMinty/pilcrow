// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.pilcrowmd.ui.theme.CODE_LIGATURES_OFF
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings has two font choices: the reading font (Classic, Book, Modern) and the code font (JetBrains
 * Mono, IBM Plex Mono), with a switch for the code font's ligatures. Each option selects its own choice
 * only, shows its name in that font, and the text-size samples follow the font they size.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsFontPickersTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var fontSetId by mutableStateOf("source")
    private var codeFontId by mutableStateOf("jetbrains_mono")
    private var codeLigatures by mutableStateOf(true)

    private fun show() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                    SettingsScreen(
                        fontSetId = fontSetId,
                        onFontSetSelected = { fontSetId = it },
                        codeFontId = codeFontId,
                        onCodeFontSelected = { codeFontId = it },
                        codeLigatures = codeLigatures,
                        onCodeLigaturesChanged = { codeLigatures = it },
                        appVersion = "1.0.0",
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun pill(name: String): SemanticsNodeInteraction = composeRule.onNodeWithText(name)

    private fun familyOf(text: String): FontFamily? = styleOf(text).fontFamily

    private fun styleOf(text: String): TextStyle {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style
    }

    @Test
    fun `each reading font selects the reading font only`() {
        show()
        mapOf("Book" to "book", "Modern" to "modern", "Classic" to "source").forEach { (name, id) ->
            pill(name).performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(id, fontSetId)
            assertEquals("the code font stays", "jetbrains_mono", codeFontId)
            pill(name).assertIsSelected()
        }
    }

    @Test
    fun `each code font selects the code font only`() {
        show()
        pill("IBM Plex Mono").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("ibm_plex_mono", codeFontId)
        assertEquals("the reading font stays", "source", fontSetId)
        pill("IBM Plex Mono").assertIsSelected()
        pill("JetBrains Mono").assertIsNotSelected()
        pill("Classic").assertIsSelected()

        pill("JetBrains Mono").performClick()
        composeRule.waitForIdle()
        assertEquals("jetbrains_mono", codeFontId)
        pill("JetBrains Mono").assertIsSelected()
    }

    @Test
    fun `each option shows its name in its own font`() {
        show()
        FontSets.ALL.forEach { set ->
            val name = composeRule.activity.getString(set.displayNameRes)
            assertEquals(name, set.readingFamily, familyOf(name))
        }
        CodeFonts.ALL.forEach { font ->
            val name = composeRule.activity.getString(font.displayNameRes)
            assertEquals(name, font.family, familyOf(name))
        }
    }

    @Test
    fun `every font option is 42 dp tall`() {
        show()
        val names = FontSets.ALL.map { it.displayNameRes } + CodeFonts.ALL.map { it.displayNameRes }
        names.map { composeRule.activity.getString(it) }.forEach { name ->
            pill(name).performScrollTo().assertHeightIsEqualTo(42.dp)
        }
    }

    @Test
    fun `the size samples follow a mixed choice`() {
        fontSetId = "book"
        codeFontId = "jetbrains_mono"
        show()
        assertEquals(FontSets.BOOK.readingFamily, familyOf(READING_SAMPLE))
        assertEquals(CodeFonts.JETBRAINS_MONO.family, familyOf(EDIT_SAMPLE))

        fontSetId = "source"
        codeFontId = "ibm_plex_mono"
        composeRule.waitForIdle()
        assertEquals(FontSets.CLASSIC.readingFamily, familyOf(READING_SAMPLE))
        assertEquals(CodeFonts.IBM_PLEX_MONO.family, familyOf(EDIT_SAMPLE))
    }

    @Test
    fun `the code ligatures switch sets ligatures only, and the edit sample follows it`() {
        show()
        assertNull("on: the font's own features", styleOf(EDIT_SAMPLE).fontFeatureSettings)

        composeRule.onNodeWithText("Code ligatures").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(false, codeLigatures)
        assertEquals("the code font stays", "jetbrains_mono", codeFontId)
        assertEquals("the reading font stays", "source", fontSetId)
        assertEquals(CODE_LIGATURES_OFF, styleOf(EDIT_SAMPLE).fontFeatureSettings)
        assertNull("the reading sample keeps its features", styleOf(READING_SAMPLE).fontFeatureSettings)

        composeRule.onNodeWithText("Code ligatures").performClick()
        composeRule.waitForIdle()
        assertEquals(true, codeLigatures)
        assertNull(styleOf(EDIT_SAMPLE).fontFeatureSettings)
    }

    private companion object {
        const val READING_SAMPLE = "The quick brown fox jumps over the lazy dog."
        const val EDIT_SAMPLE = "val sample = 42  // editor preview"
    }
}
