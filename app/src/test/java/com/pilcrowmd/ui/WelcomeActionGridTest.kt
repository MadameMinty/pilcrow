// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.ui.components.WelcomeScreen
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * The Welcome screen's four actions are equal squares, in reading order Open, New, Browse, Vaults:
 * two by two in portrait, one row of four where the viewport is wide and short (landscape), and each
 * runs its own action. Geometry is read off the semantics tree, in px, within a pixel of rounding.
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
                    onOpenAnyFile = { calls += "browse" },
                    onOpenFiles = { calls += "vaults" },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun open() = composeRule.onNodeWithText("Open")
    private fun new() = composeRule.onNodeWithText("New")
    private fun browse() = composeRule.onNodeWithContentDescription("Browse all files")
    private fun vaults() = composeRule.onNodeWithText("Vaults")

    private fun squares(): List<SemanticsNode> = listOf(open(), new(), browse(), vaults()).map {
        it.fetchSemanticsNode()
    }

    private fun assertNear(message: String, expected: Float, actual: Float) =
        assertEquals(message, expected, actual, PX_TOLERANCE)

    private fun assertEqualSquares(squares: List<SemanticsNode>) {
        val side = squares.first().size.width.toFloat()
        squares.forEach {
            assertNear("every square as wide as Open", side, it.size.width.toFloat())
            assertNear("every square as tall as it is wide", side, it.size.height.toFloat())
        }
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun inPortraitTheFourSquaresFormATwoByTwoGridAcrossTheContentWidth() {
        show()
        val all = squares()
        assertEqualSquares(all)
        val o = all[0]
        val n = all[1]
        val b = all[2]
        val v = all[3]
        assertNear("New beside Open", o.positionInRoot.y, n.positionInRoot.y)
        assertNear("Vaults beside Browse", b.positionInRoot.y, v.positionInRoot.y)
        assertNear("Browse under Open", o.positionInRoot.x, b.positionInRoot.x)
        assertNear("Vaults under New", n.positionInRoot.x, v.positionInRoot.x)
        val gap = n.positionInRoot.x - (o.positionInRoot.x + o.size.width)
        assertNear("rows as far apart as columns", gap, b.positionInRoot.y - (o.positionInRoot.y + o.size.height))
        // The grid spans the content: the screen width less the 32 dp side padding on each side.
        val content = composeRule.activity.window.decorView.width - 2 * SIDE_PADDING_DP * composeRule.density.density
        assertNear("the grid fills the content width", content, 2 * o.size.width + gap)
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-night-450dpi")
    fun onAWideShortViewportTheFourSquaresFormOneRow() {
        show()
        val all = squares()
        assertEqualSquares(all)
        all.forEach { assertNear("one row", all.first().positionInRoot.y, it.positionInRoot.y) }
        all.zipWithNext().forEach { (left, right) ->
            assertEquals("reading order left to right", true, left.positionInRoot.x < right.positionInRoot.x)
        }
        val gaps = all.zipWithNext { left, right -> right.positionInRoot.x - (left.positionInRoot.x + left.size.width) }
        gaps.forEach { assertNear("equal gaps", gaps.first(), it) }
        assertEquals("the row is centered", true, abs(all.first().positionInRoot.x - centerMirror(all.last())) <= 1f)
    }

    /** The left edge [last] would have if the row were mirrored about the screen's center. */
    private fun centerMirror(last: SemanticsNode): Float =
        composeRule.activity.window.decorView.width - (last.positionInRoot.x + last.size.width)

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun eachSquareRunsItsOwnAction() {
        show()
        open().performClick()
        new().performClick()
        browse().performClick()
        vaults().performClick()
        assertEquals(listOf("open", "new", "browse", "vaults"), calls)
    }

    private companion object {
        /** Rounding of dp to px, and of a centered grid's left edge. */
        const val PX_TOLERANCE = 1.5f

        /** WelcomeScreen's horizontal content padding. */
        const val SIDE_PADDING_DP = 32
    }
}
