// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.TextLayoutResult
import com.pilcrowmd.ui.components.WELCOME_ACTION_LABEL_TEST_TAG
import com.pilcrowmd.ui.components.WelcomeScreen
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each action square's label stays on one line inside its square, so a single long word (German
 * "Anmerkungen", Polish "Adnotacje") never breaks mid-word at the largest OS font on a narrow phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeActionLabelFitTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "de-w360dp-h800dp-night-xxhdpi", fontScale = 2.0f)
    fun germanLabelsStayOnOneLineAtTheLargestFontOnANarrowPhone() = assertOneLineEach()

    @Test
    @Config(qualifiers = "fr-w360dp-h800dp-night-xxhdpi", fontScale = 2.0f)
    fun frenchLabelsStayOnOneLineAtTheLargestFontOnANarrowPhone() = assertOneLineEach()

    @Test
    @Config(qualifiers = "pl-w360dp-h800dp-night-xxhdpi", fontScale = 2.0f)
    fun polishLabelsStayOnOneLineAtTheLargestFontOnANarrowPhone() = assertOneLineEach()

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun englishLabelsStayOnOneLine() = assertOneLineEach()

    private fun assertOneLineEach() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                WelcomeScreen()
            }
        }
        composeRule.waitForIdle()
        val labels = composeRule.onAllNodesWithTag(WELCOME_ACTION_LABEL_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("four labels", ACTIONS, labels.size)
        val layouts = labels.mapNotNull { layoutOf(it) }
        assertEquals("every label exposes its text layout", ACTIONS, layouts.size)
        // A long word is shrunk to the square's width, so heights differ; the line count is the test.
        layouts.forEach { assertEquals("'${it.layoutInput.text}' lines", 1, it.lineCount) }
    }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult? {
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return null
        val out = mutableListOf<TextLayoutResult>()
        return if (action(out)) out.firstOrNull() else null
    }

    private companion object {
        const val ACTIONS = 4
    }
}
