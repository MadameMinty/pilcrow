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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
 * Settings has two font choices, each a menu of fonts under their own names: the reading font and the
 * code font, with switches for the code font's ligatures and slashed zero. Each option selects its own
 * choice only, shows its name in that font, and the text-size samples follow the font they size.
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

    private val inMenu = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    /** The row titled [title]: its title and the chosen font's name, one button. */
    private fun row(title: String): SemanticsNodeInteraction = composeRule.onNodeWithText(title)

    /** The option [name] of the open menu. */
    private fun option(name: String): SemanticsNodeInteraction = composeRule.onNode(hasText(name) and inMenu)

    private fun pick(title: String, name: String) {
        row(title).performScrollTo().performClick()
        option(name).performClick()
        composeRule.waitForIdle()
    }

    private fun familyOf(text: String): FontFamily? = styleOf(text).fontFamily

    private fun styleOf(text: String): TextStyle {
        val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).onLast().fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style
    }

    @Test
    fun `each reading font selects the reading font only`() {
        show()
        mapOf(
            "Merriweather" to "book",
            "Atkinson Hyperlegible Next" to "modern",
            "Roboto" to "roboto",
            "Source Serif 4" to "source",
        ).forEach { (name, id) ->
            pick("Reading font", name)
            assertEquals(id, fontSetId)
            assertEquals("the code font stays", "jetbrains_mono", codeFontId)
            row("Reading font").assertTextContains(name)
        }
    }

    @Test
    fun `each code font selects the code font only`() {
        show()
        mapOf("IBM Plex Mono" to "ibm_plex_mono", "Iosevka" to "iosevka", "JetBrains Mono" to "jetbrains_mono")
            .forEach { (name, id) ->
                pick("Code font", name)
                assertEquals(id, codeFontId)
                assertEquals("the reading font stays", "source", fontSetId)
                row("Code font").assertTextContains(name)
            }
    }

    @Test
    fun `the open menu lists every font by its own name, in its own font, and marks the chosen one`() {
        show()
        row("Reading font").performScrollTo().performClick()
        FontSets.ALL.forEach { set ->
            val name = composeRule.activity.getString(set.displayNameRes)
            assertEquals(name, set.readingFamily, familyOf(name))
        }
        option("Source Serif 4").assertIsSelected()
        option("Merriweather").assertIsNotSelected().performClick()

        row("Code font").performScrollTo().performClick()
        CodeFonts.ALL.forEach { font ->
            val name = composeRule.activity.getString(font.displayNameRes)
            assertEquals(name, font.family, familyOf(name))
        }
        option("JetBrains Mono").assertIsSelected()
        option("Iosevka").assertIsNotSelected()
    }

    @Test
    fun `a closed row shows the chosen font's name in that font, with no nickname`() {
        fontSetId = "book"
        codeFontId = "iosevka"
        show()
        assertEquals(FontSets.BOOK.readingFamily, familyOf("Merriweather"))
        assertEquals(CodeFonts.IOSEVKA.family, familyOf("Iosevka"))
        listOf("Classic", "Book", "Modern").forEach { composeRule.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun `with Iosevka the slashed zero switch is on, disabled, and says why`() {
        codeFontId = "iosevka"
        show()
        composeRule.onNodeWithText("Iosevka always slashes its zero", substring = true)
            .performScrollTo().assertIsNotEnabled().assertIsOn()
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
        const val READING_SAMPLE = "Sphinx of black quartz, judge my vow!"
        const val EDIT_SAMPLE = "let answer = (42 + 0); // <- & question?"
    }
}
