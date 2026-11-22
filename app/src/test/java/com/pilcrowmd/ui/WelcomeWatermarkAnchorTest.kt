// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import com.pilcrowmd.ui.components.WELCOME_WATERMARK_TEST_TAG
import com.pilcrowmd.ui.components.WelcomeScreen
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
import org.robolectric.annotation.GraphicsMode

/**
 * The hedera brand mark's placement is a RULE, and this is where the rule is checked: **the top edge
 * of the mark's ink sits on the bottom edge of the settings gear**, in both orientations.
 *
 * A GOLDEN CANNOT DEFEND THIS, which is why the assertion is geometric. The welcome goldens compare
 * at a 0.05 threshold over a mark drawn at 0.06 alpha, and that tolerance passes a 40dp shift of
 * this mark.
 *
 * Both edges are read UNCLIPPED, as `positionInRoot + size` rather than `boundsInRoot`: the mark
 * deliberately overruns the bottom of the screen in landscape, so a clipped height would be the
 * viewport's, not the glyph's.
 *
 * The gear is fetched from the UNMERGED tree on purpose. `IconButton` merges its descendants, so
 * the merged node is the 48dp touch target; the rule names the 22dp GLYPH, whose bottom edge is 13dp
 * higher.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeWatermarkAnchorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun markIsAnchoredToTheGearInPortrait() = assertMarkAnchoredToGear(DarkColorScheme)

    @Test
    @Config(qualifiers = "w832dp-h384dp-night-450dpi")
    fun markIsAnchoredToTheGearInLandscape() = assertMarkAnchoredToGear(DarkColorScheme)

    /**
     * The rule is a layout property, so the theme must not enter into it. If a colour ever did
     * change the placement, that would be the bug.
     */
    @Test
    @Config(qualifiers = "w384dp-h832dp-450dpi")
    fun markIsAnchoredToTheGearInLightTheme() = assertMarkAnchoredToGear(LightColorScheme)

    private fun assertMarkAnchoredToGear(colors: PilcrowColorScheme) {
        composeRule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.primaryBackground),
            ) {
                CompositionLocalProvider(LocalMDColors provides colors) {
                    WelcomeScreen(recentFiles = emptyList())
                }
            }
        }
        composeRule.waitForIdle()

        val gear = composeRule
            .onNodeWithContentDescription("Settings", useUnmergedTree = true)
            .fetchSemanticsNode()
        val mark = composeRule
            .onNodeWithTag(WELCOME_WATERMARK_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNode()

        val gearBottom = gear.positionInRoot.y + gear.size.height
        val markInkTop = mark.positionInRoot.y

        assertEquals(
            "The mark's ink must start at the gear's bottom edge: gear ends at ${gearBottom.toInt()}px, " +
                "the mark starts at ${markInkTop.toInt()}px.",
            gearBottom.toDouble(),
            markInkTop.toDouble(),
            1.0,
        )
        // The node must be the glyph's ink box: a box with any other shape has padding around the
        // ink, and the anchor would then be on empty space.
        assertEquals(
            "The mark's box must have the ink's proportions",
            INK_WIDTH_OVER_HEIGHT.toDouble(),
            mark.size.width.toDouble() / mark.size.height,
            0.01,
        )
    }

    private companion object {
        /** The hedera glyph's ink box, from `ic_hedera.xml`'s viewport: 82.77 wide, 100 tall. */
        const val INK_WIDTH_OVER_HEIGHT = 0.8277f
    }
}
