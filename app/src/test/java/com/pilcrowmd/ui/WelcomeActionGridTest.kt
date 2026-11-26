// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

/**
 * The Welcome screen's four actions are equal squares, two by two in reading order (Annotations, Open /
 * Annotations, Vaults), and each runs its own action. In portrait the grid sits under the brand and fills
 * the content width; on a wide, short viewport (landscape) it sits beside the brand, below the gear;
 * on a tablet it stops growing and is centered. Geometry is read off the semantics tree, in px,
 * within a pixel of rounding.
 */
@RunWith(RobolectricTestRunner::class)
class WelcomeActionGridTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                WelcomeScreen(
                    onOpenFile = { calls += "open" },
                    onCreateFile = { calls += "new" },
                    onOpenAnyFile = { calls += "any file" },
                    onOpenAnnotations = { calls += "annotations" },
                    onOpenFiles = { calls += "vaults" },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun open() = composeRule.onNodeWithText("Open")
    private fun new() = composeRule.onNodeWithText("New")
    private fun annotations() = composeRule.onNodeWithText("Annotations")
    private fun vaults() = composeRule.onNodeWithText("Vaults")
    private fun wordmark() = composeRule.onNodeWithText("HederaMD", substring = true).fetchSemanticsNode()

    /** The squares in reading order: Annotations, Open, then Vaults, New. */
    private fun squares(): List<SemanticsNode> = listOf(annotations(), open(), vaults(), new()).map {
        it.fetchSemanticsNode()
    }

    private fun assertNear(message: String, expected: Float, actual: Float) =
        assertEquals(message, expected, actual, PX_TOLERANCE)

    private val screenWidth get() = composeRule.activity.window.decorView.width.toFloat()

    /** Four equal squares, two by two in reading order, as far apart across as down; returns the gap. */
    private fun assertEqualSquaresTwoByTwo(squares: List<SemanticsNode>): Float {
        val side = squares.first().size.width.toFloat()
        squares.forEach {
            assertNear("every square as wide as the first", side, it.size.width.toFloat())
            assertNear("every square as tall as it is wide", side, it.size.height.toFloat())
        }
        val o = squares[0]
        val n = squares[1]
        val b = squares[2]
        val v = squares[3]
        // o, n, b, v: the first row's two squares (Annotations, Open), then the second row's (Vaults, New).
        assertNear("Open beside Annotations", o.positionInRoot.y, n.positionInRoot.y)
        assertNear("New beside Vaults", b.positionInRoot.y, v.positionInRoot.y)
        assertNear("Vaults under Annotations", o.positionInRoot.x, b.positionInRoot.x)
        assertNear("New under Open", n.positionInRoot.x, v.positionInRoot.x)
        assertTrue("Open right of Annotations", n.positionInRoot.x > o.positionInRoot.x)
        assertTrue("Vaults below Annotations", b.positionInRoot.y > o.positionInRoot.y)
        val gap = n.positionInRoot.x - (o.positionInRoot.x + o.size.width)
        assertNear("rows as far apart as columns", gap, b.positionInRoot.y - (o.positionInRoot.y + o.size.height))
        return gap
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun inPortraitTheGridSitsUnderTheBrandAcrossTheContentWidth() {
        show()
        val all = squares()
        val gap = assertEqualSquaresTwoByTwo(all)
        val o = all[0]
        val w = wordmark()
        assertTrue("the grid under the wordmark", o.positionInRoot.y > w.positionInRoot.y + w.size.height)
        // The grid spans the content: the screen width less the 32 dp side padding on each side.
        val content = screenWidth - 2 * SIDE_PADDING_DP * composeRule.density.density
        assertNear("the grid fills the content width", content, 2 * o.size.width + gap)
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-night-450dpi")
    fun onAWideShortViewportTheGridSitsBesideTheBrandBelowTheGear() {
        show()
        val all = squares()
        assertEqualSquaresTwoByTwo(all)
        val w = wordmark()
        assertTrue("the grid right of the wordmark", w.positionInRoot.x + w.size.width < all[0].positionInRoot.x)
        assertTrue(
            "a square is at least ${MIN_LANDSCAPE_SQUARE_DP}dp",
            all[0].size.width >= MIN_LANDSCAPE_SQUARE_DP * composeRule.density.density,
        )
        val gearBottom = composeRule.onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("the top row starts below the gear", all[0].positionInRoot.y >= gearBottom - PX_TOLERANCE)
        assertTrue("the wordmark starts below the gear", w.positionInRoot.y >= gearBottom - PX_TOLERANCE)
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-night-mdpi")
    fun onATabletTheSquaresStopGrowingAndTheGridIsCentered() {
        show()
        val all = squares()
        assertEqualSquaresTwoByTwo(all)
        val density = composeRule.density.density
        assertTrue(
            "a square is at most ${MAX_SQUARE_DP}dp",
            all[0].size.width <= MAX_SQUARE_DP * density + PX_TOLERANCE,
        )
        val right = all[1].positionInRoot.x + all[1].size.width
        assertNear("the grid is centered", screenWidth - right, all[0].positionInRoot.x)
        val w = wordmark()
        assertTrue("the grid under the wordmark", all[0].positionInRoot.y > w.positionInRoot.y + w.size.height)
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun eachSquareRunsItsOwnAction() {
        show()
        open().performClick()
        new().performClick()
        annotations().performClick()
        vaults().performClick()
        // The long press on Open is the picker with every file, the square that used to stand here.
        open().performTouchInput { longClick() }
        assertEquals(listOf("open", "new", "annotations", "vaults", "any file"), calls)
    }

    private companion object {
        /** Rounding of dp to px, and of a centered grid's left edge. */
        const val PX_TOLERANCE = 1.5f

        /** WelcomeScreen's horizontal content padding. */
        const val SIDE_PADDING_DP = 32

        /** WelcomeScreen's MAX_SQUARE. */
        const val MAX_SQUARE_DP = 180

        /** Landscape squares stay large. */
        const val MIN_LANDSCAPE_SQUARE_DP = 140
    }
}
