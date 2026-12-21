// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.AnnotatedString
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The panel's title is Hedera's wordmark: "Hedera", its initial alone in the accent, as a heading. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class PanelWordmarkTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun titleIn(scheme: PilcrowColorScheme): AnnotatedString {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides scheme) {
                FilePanel(selected = FilePanelTab.RECENT, onSelect = {})
            }
        }
        val node = composeRule.onNodeWithText("Hedera")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNode()
        return node.config.getOrNull(SemanticsProperties.Text).orEmpty().single()
    }

    private fun assertInitialInAccent(title: AnnotatedString, scheme: PilcrowColorScheme) {
        assertEquals("Hedera", title.text)
        val accented = title.spanStyles.filter { it.item.color == scheme.accent }
        assertEquals(listOf(0 to 1), accented.map { it.start to it.end })
    }

    @Test
    fun theInitialIsInTheAccentOnDark() = assertInitialInAccent(titleIn(DarkColorScheme), DarkColorScheme)

    @Test
    fun theInitialIsInTheAccentOnLight() = assertInitialInAccent(titleIn(LightColorScheme), LightColorScheme)
}
