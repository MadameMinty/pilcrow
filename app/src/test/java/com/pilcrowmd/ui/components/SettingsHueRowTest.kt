// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import com.pilcrowmd.ui.theme.withAccentHue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings > Theme > Hue: a slider named "Hue" that speaks its degrees, shown while it moves and stored
 * when let go, and a "Default" button, there only off 0, that stores 0.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsHueRowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val hue = mutableStateOf<Int?>(0)
    private val moved = mutableListOf<Int>()
    private val stored = mutableListOf<Int>()

    private fun show(initial: Int?, scheme: PilcrowColorScheme = DarkColorScheme) {
        hue.value = initial
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides scheme) {
                    SettingsScreen(
                        appVersion = "1.0.0",
                        accentHue = hue.value,
                        onAccentHueChange = {
                            moved += it
                            hue.value = it
                        },
                        onAccentHueSelected = {
                            stored += it
                            hue.value = it
                        },
                    )
                }
            }
        }
    }

    private val slider = hasContentDescription("Hue")
    private val reset = hasText("Default") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun `no hue given, no row`() {
        show(null)
        composeRule.onAllNodes(slider).assertCountEquals(0)
    }

    @Test
    fun `at 0 the slider speaks 0 degrees and there is no Default`() {
        show(0)
        composeRule.onNode(slider).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "0°"))
        composeRule.onAllNodes(reset).assertCountEquals(0)
    }

    @Test
    fun `moving the slider shows the hue and stores it once let go`() {
        show(0)
        composeRule.onNode(slider).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(200f) }
        composeRule.waitForIdle()

        assertEquals(listOf(200), moved)
        assertEquals(listOf(200), stored)
        composeRule.onNode(slider).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "200°"))
    }

    @Test
    fun `off 0, Default stores 0 and goes away, handing focus to the slider`() {
        show(120)
        composeRule.onNode(reset).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(0), stored)
        composeRule.onAllNodes(reset).assertCountEquals(0)
        composeRule.onNode(slider).assertIsFocused()
    }

    @Test
    fun `Default is named with its setting`() {
        show(120)
        composeRule.onNode(reset).performScrollTo().assert(hasContentDescription("Reset hue to default"))
    }

    @Test
    @Config(qualifiers = "zh-rCN-w411dp-h891dp-night-xxhdpi")
    fun `a short Default is still a full touch target`() {
        show(120)
        composeRule.onNode(hasText("默认") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `a turned scheme no theme matches still draws its track`() {
        show(120, DarkColorScheme.withAccentHue(120).copy(primaryText = Color.Red))
        composeRule.onNode(slider).performScrollTo().assertExists()
    }
}
