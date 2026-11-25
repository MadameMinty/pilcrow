// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.pilcrowmd.ui.components.WelcomeScreen
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.RecentFileUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * M-196: the welcome block (wordmark and the four action squares) has one position for every
 * number of recent files, 0 included, so a tap aimed at Open does not land on something else as the
 * list grows. The lead gap is sized so that six recent rows end at the bottom of the viewport, with a
 * floor at the settings gear's bottom edge.
 *
 * The one-position checks alone would pass for any reserve, so [sixRecentsEndAtTheBottomOfTheViewport]
 * pins WHICH position where the six-row rule decides it, and the S24+ cases pin where the floor does.
 */
@RunWith(RobolectricTestRunner::class)
// NATIVE: real text metrics, the mode the goldens and the 307.6 dp measurement use.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeOpenButtonPositionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val recents = mutableStateOf(recents(0))

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun oneOpenButtonPositionForAnyNumberOfRecents() = assertOnePositionForZeroToEightRecents()

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi", fontScale = 2.0f)
    fun oneOpenButtonPositionForAnyNumberOfRecentsAtLargeText() = assertOnePositionForZeroToEightRecents()

    @Test
    @Config(qualifiers = "w384dp-h640dp-night-450dpi")
    fun oneOpenButtonPositionForAnyNumberOfRecentsOnAShortScreen() = assertOnePositionForZeroToEightRecents()

    /**
     * Where there is room for it, the six-row rule decides: six recents end at the viewport's bottom
     * edge. This viewport is tall enough that the gap lies between its floor and its 206 dp cap.
     */
    @Test
    @Config(qualifiers = "w384dp-h1040dp-night-450dpi")
    fun sixRecentsEndAtTheBottomOfTheViewport() {
        recents.value = recents(SIX)
        show()
        val density = composeRule.density.density
        val viewport = composeRule.onRoot().fetchSemanticsNode().size.height
        val gearBottom = composeRule.onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInRoot.bottom
        val wordmarkTop = composeRule.onNodeWithText("HederaMD", substring = true).fetchSemanticsNode().positionInRoot.y
        assertTrue("precondition: the gap is above its floor", wordmarkTop > gearBottom + density)
        assertTrue("precondition: the gap is below its cap", wordmarkTop < MAX_GAP_DP * density)
        val last = composeRule.onNodeWithText("file$SIX.md").fetchSemanticsNode()
        assertEquals(
            "the sixth recent row's bottom, dp, against the viewport's",
            viewport / density,
            (last.positionInRoot.y + last.size.height) / density,
            0.5f,
        )
    }

    /**
     * On the S24+'s portrait viewport six rows do not fit under the squares, so the gap is at its
     * floor: the wordmark starts at the gear's bottom edge for every count, and Open sits at 225.4 dp.
     */
    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi")
    fun onTheS24PlusTheWordmarkStartsBelowTheGear() = assertWordmarkBelowTheGear(S24_PLUS_OPEN_TOP_DP)

    /**
     * At OS font 2.0 the six-recents rule alone leaves no gap, which would start the wordmark at the
     * top of the screen, under the settings gear. The gap has a floor at the gear button's bottom
     * edge instead: the wordmark starts there for every count, and Open sits at 258.1 dp.
     */
    @Test
    @Config(qualifiers = "w384dp-h832dp-night-450dpi", fontScale = 2.0f)
    fun atLargeTextTheWordmarkStartsBelowTheGear() = assertWordmarkBelowTheGear(LARGE_TEXT_OPEN_TOP_DP)

    private fun assertWordmarkBelowTheGear(openTopDp: Float) {
        show()
        (0..MAX_RECENTS).forEach { count ->
            recents.value = recents(count)
            composeRule.waitForIdle()
            val gearBottom = composeRule.onNodeWithContentDescription("Settings")
                .fetchSemanticsNode().boundsInRoot.bottom
            val wordmarkTop = composeRule.onNodeWithText("HederaMD", substring = true)
                .fetchSemanticsNode().positionInRoot.y
            assertTrue(
                "wordmark top $wordmarkTop px must not be above the gear's bottom $gearBottom px ($count recents)",
                wordmarkTop >= gearBottom - HALF_DP_TOLERANCE_PX,
            )
        }
        val topDp = openButtonTop() / composeRule.density.density
        assertEquals("Open button top, dp", openTopDp, topDp, 0.5f)
    }

    private fun assertOnePositionForZeroToEightRecents() {
        show()
        val tops = (0..MAX_RECENTS).map { count ->
            recents.value = recents(count)
            composeRule.waitForIdle()
            count to openButtonTop()
        }
        val first = tops.first().second
        tops.forEach { (count, top) ->
            assertEquals("Open button top with $count recent files, against none", first, top, 0.5f)
        }
    }

    private fun show() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                    WelcomeScreen(recentFiles = recents.value)
                }
            }
        }
        composeRule.waitForIdle()
    }

    // positionInRoot, not boundsInRoot: the scroll container clips bounds (see WelcomeCtaReachableTest).
    private fun openButtonTop(): Float = composeRule.onNodeWithText("Open").fetchSemanticsNode().positionInRoot.y

    private fun recents(count: Int): List<RecentFileUi> = (1..count).map {
        RecentFileUi(Uri.parse("content://uat/file$it.md"), "file$it.md", 1_000L * it, available = true)
    }

    private companion object {
        const val S24_PLUS_OPEN_TOP_DP = 225.4f
        const val LARGE_TEXT_OPEN_TOP_DP = 258.1f

        /** The recent rows the lead gap is sized for (`RESERVED_RECENT_ROWS`). */
        const val SIX = 6

        /** The lead gap's cap. */
        const val MAX_GAP_DP = 206f

        // Half a dp at 450 dpi (2.8125 px per dp): rounding of the gap, not a real overlap.
        const val HALF_DP_TOLERANCE_PX = 1.5f

        // The storage cap (`LocalStorageManager.maxRecents`), the most the list can ever hold.
        const val MAX_RECENTS = 8
    }
}
