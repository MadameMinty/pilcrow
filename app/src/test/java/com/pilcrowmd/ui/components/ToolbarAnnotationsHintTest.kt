// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The toolbar's annotations button with no annotations yet: disabled where nothing answers a tap,
 * live where something does, and the hints the toolbar is handed show under their buttons.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class ToolbarAnnotationsHintTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var opened = 0
    private var asked by mutableStateOf(false)

    private fun show(answersTaps: Boolean, annotations: Boolean = false, modeHint: Boolean = false) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                HintHost {
                    PilcrowToolbar(
                        currentMode = ViewMode.READER,
                        onAnnotations = { opened++ },
                        annotationsEnabled = annotations,
                        onAnnotationsUnavailable = if (answersTaps) ({ asked = true }) else null,
                        modeHint = if (modeHint) ({ HintPopup("Mode hint") {} }) else null,
                        annotationsHint = if (asked) ({ HintPopup("How to annotate") { asked = false } }) else null,
                    )
                }
            }
        }
    }

    private val button get() = composeRule.onNodeWithContentDescription("Annotations")

    @Test
    fun `with nothing to answer a tap the greyed button is disabled`() {
        show(answersTaps = false)
        button.assertIsNotEnabled()
    }

    @Test
    fun `a tap on the greyed button asks for the hint, and a tap on the hint closes it`() {
        show(answersTaps = true)
        button.assertIsEnabled().performClick()
        assertEquals("the panel does not open: there is nothing in it", 0, opened)
        composeRule.onNodeWithText("How to annotate").assertExists().performClick()
        composeRule.onNodeWithText("How to annotate").assertDoesNotExist()
    }

    @Test
    fun `with annotations the button opens the panel as before`() {
        show(answersTaps = true, annotations = true)
        button.performClick()
        assertEquals(1, opened)
        composeRule.onNodeWithText("How to annotate").assertDoesNotExist()
    }

    @Test
    fun `the mode hint shows when handed over`() {
        show(answersTaps = false, modeHint = true)
        composeRule.onNodeWithText("Mode hint").assertExists()
    }
}
