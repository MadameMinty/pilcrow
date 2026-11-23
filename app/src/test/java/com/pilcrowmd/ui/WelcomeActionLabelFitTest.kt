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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each action square's label stays on one line inside its square, so a single long word (German
 * "Durchsuchen", French "Parcourir") never breaks mid-word at the largest OS font on a narrow phone.
 * Browse's label has no text semantics (TalkBack reads its spoken name), so a label is one line when
 * it is no taller than the shortest label, which is checked to be one line through its text layout.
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
        assertTrue("precondition: the labels with text semantics expose their layout", layouts.size >= ACTIONS - 1)
        layouts.forEach { assertEquals("'${it.layoutInput.text}' lines", 1, it.lineCount) }
        val oneLine = labels.filter { layoutOf(it) != null }.minOf { it.size.height }
        labels.forEach {
            assertTrue("a label is ${it.size.height}px tall, one line is $oneLine px", it.size.height <= oneLine + 1)
        }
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
