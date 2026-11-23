// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The opening mode and theme choices are each at least 42 dp tall, the opening modes in one row. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w384dp-h832dp-night-xxxhdpi")
class SettingsChoiceHeightTest {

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

    /** The selectable choice that holds the text [label]; the last when several texts read [label]. */
    private fun choice(label: String): SemanticsNode {
        val texts = composeRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes()
        return texts.mapNotNull { text ->
            var node: SemanticsNode? = text
            while (node != null && node.config.getOrNull(SemanticsProperties.Selected) == null) node = node.parent
            node
        }.last()
    }

    @Test
    fun openingModeAndThemeChoicesAreAtLeast42DpTall() {
        show()
        val density = composeRule.activity.resources.displayMetrics.density
        // Below the fold on a long Settings screen; bounds are clipped to what the scroller shows.
        composeRule.onNodeWithText("Hybrid").performScrollTo()
        val modes = listOf("Read", "Edit", "Hybrid").map { choice(it).boundsInRoot }
        assertEquals("the opening modes in one row", 1, modes.map { it.top }.distinct().size)
        composeRule.onNodeWithText("AMOLED").performScrollTo()
        val themes = listOf("Dark", "AMOLED", "Light").map { choice(it).boundsInRoot }
        (modes + themes).forEach { assertTrue("$it at least 42 dp tall", it.height >= 42 * density - 1) }
    }
}
