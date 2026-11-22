// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The theme choices sit in one row like the font choices, also with a larger system font, and every
 * choice is at least 42 dp tall.
 */
@RunWith(RobolectricTestRunner::class)
class SettingsChoiceRowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                    SettingsScreen(appVersion = "1.0.0")
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** The selectable choice that holds the text [label]. */
    private fun choice(label: String): SemanticsNode {
        val text = composeRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().first()
        var node: SemanticsNode? = text
        while (node != null && node.config.getOrNull(SemanticsProperties.Selected) == null) node = node.parent
        return checkNotNull(node) { "no selectable around $label" }
    }

    private fun assertOneRowOfTallChoices() {
        show()
        val density = composeRule.activity.resources.displayMetrics.density
        val themes = listOf("Dark", "AMOLED", "Light").map { choice(it).boundsInRoot }
        assertEquals("one row", 1, themes.map { it.top }.distinct().size)
        val fonts = listOf("Classic", "Book", "Modern").map { choice(it).boundsInRoot }
        (themes + fonts).forEach { assertTrue("$it at least 42 dp tall", it.height >= 42 * density - 1) }
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = 1.0f)
    fun atTheDefaultSystemFont() = assertOneRowOfTallChoices()

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi", fontScale = 1.3f)
    fun withALargerSystemFontOnANarrowScreen() = assertOneRowOfTallChoices()

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = 2.0f)
    fun atTheLargestSystemFontNoThemeLabelBreaks() {
        assertOneRowOfTallChoices()
        listOf("Dark", "AMOLED", "Light").forEach { label ->
            val node = composeRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().first()
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertEquals("$label on one line", 1, results.single().lineCount)
        }
    }
}
