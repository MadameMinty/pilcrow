// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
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
import kotlin.math.abs

/**
 * The gap you SEE from "HederaMD" down to the ✦ equals the gap from the ✦ down to the tagline.
 * Layout boxes cannot show this: the wordmark's line box has room under its baseline, which is
 * what made two equal spacers look unequal. So it is read off the drawn pixels: rows with ink in a
 * band around the screen's center, from the wordmark's top to the tagline's bottom, form three runs
 * (wordmark, ✦ with its lines, tagline), and the two gaps between them are compared.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeBrandGapsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theGapsAboveAndBelowTheDividerLookEqual() = assertEqualGaps()

    /** A narrow phone: the wordmark is scaled down to fit, and the gaps must still match. */
    @Test
    @Config(qualifiers = "w320dp-h800dp-night-xxhdpi")
    fun theGapsLookEqualWhenTheWordmarkIsScaledDown() = assertEqualGaps()

    private fun assertEqualGaps() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                    WelcomeScreen()
                }
            }
        }
        composeRule.waitForIdle()
        val wordmark = composeRule.onNodeWithText("HederaMD", substring = true).fetchSemanticsNode()
        val tagline = composeRule.onNodeWithText("Beautiful Markdown Reading").fetchSemanticsNode()
        val image = drawContent()
        val density = composeRule.density.density
        val half = (BAND_HALF_WIDTH_DP * density).toInt()
        val left = image.width / 2 - half
        val top = wordmark.positionInRoot.y.toInt()
        val bottom = (tagline.positionInRoot.y + tagline.size.height).toInt()
        val bg = DarkColorScheme.primaryBackground.toArgb()
        val ink = (top until bottom).map { y ->
            (left until left + 2 * half).any { x -> isInk(image.getPixel(x, y), bg) }
        }
        val runs = runsOf(ink)
        assertEquals("ink runs (wordmark, divider, tagline): $runs", RUNS, runs.size)
        val above = (runs[1].first - runs[0].last) / density
        val below = (runs[2].first - runs[1].last) / density
        assertEquals("gap above the divider, dp, against the gap below ($below dp)", below, above, TOLERANCE_DP)
    }

    /** Index ranges of consecutive true values. */
    private fun runsOf(ink: List<Boolean>): List<IntRange> = buildList {
        var start = -1
        ink.forEachIndexed { i, on ->
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                add(start until i)
                start = -1
            }
        }
        if (start >= 0) add(start until ink.size)
    }

    /** Clearly drawn, not the 6% watermark behind the brand. */
    private fun isInk(pixel: Int, bg: Int): Boolean = (
        abs((pixel shr 16 and 0xFF) - (bg shr 16 and 0xFF)) +
            abs((pixel shr 8 and 0xFF) - (bg shr 8 and 0xFF)) +
            abs((pixel and 0xFF) - (bg and 0xFF))
        ) / 3 > INK_DISTANCE

    /** The content view drawn in software, as in WelcomeDisabledActionsTest. */
    private fun drawContent(): Bitmap {
        val content = composeRule.activity.findViewById<View>(android.R.id.content)
        val bitmap = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
        content.draw(Canvas(bitmap))
        return bitmap
    }

    private companion object {
        /** Wide enough to catch the ✦ and letters with ink at the baseline, narrow enough to skip the gear. */
        const val BAND_HALF_WIDTH_DP = 40

        const val RUNS = 3

        /** Per-channel mean distance from the background; the watermark stays far below it. */
        const val INK_DISTANCE = 60

        /** About one antialiased edge row on each side. */
        const val TOLERANCE_DP = 1f
    }
}
