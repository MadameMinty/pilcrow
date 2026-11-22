// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.screen

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.pilcrowmd.domain.model.ViewMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Full-screen reading after a switch from Edit to Read: the bars stay for the reveal time, then hide.
 * A document that opens straight into Read never shows them.
 *
 * The clock is the compose test clock, so the waits are exact.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class ReadingBarsSwitchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var bars: ReadingBars
    private var place by mutableStateOf(ReadingPlace(ViewMode.EDITOR, DOCUMENT))

    /** Full-screen reading is on: the bars are wanted hidden whenever the place is Read. */
    private fun show(start: ReadingPlace) {
        place = start
        composeRule.setContent {
            bars = rememberReadingBars(wanted = place.mode == ViewMode.READER, place = place)
        }
        composeRule.waitForIdle()
    }

    /** Idle waits do not move the test clock; only this does. Wait first so the timer has started. */
    private fun passTime(millis: Long) {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(millis)
    }

    @Test
    fun aSwitchFromEditToReadShowsTheBarsThenHidesThem() {
        show(ReadingPlace(ViewMode.EDITOR, DOCUMENT))
        composeRule.runOnIdle { assertFalse("control: Edit reveals nothing", bars.revealed) }

        place = ReadingPlace(ViewMode.READER, DOCUMENT)
        passTime(1_000)
        composeRule.runOnIdle { assertTrue("the bars left with the switch", bars.revealed) }

        passTime(3_000)
        composeRule.runOnIdle { assertFalse("the bars never hid", bars.revealed) }
    }

    @Test
    fun aDocumentThatOpensInReadShowsNoBars() {
        show(ReadingPlace(ViewMode.READER, DOCUMENT))

        composeRule.runOnIdle { assertFalse(bars.revealed) }
    }

    @Test
    fun anotherDocumentOpeningInReadShowsNoBars() {
        show(ReadingPlace(ViewMode.EDITOR, DOCUMENT))

        place = ReadingPlace(ViewMode.READER, "another")
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertFalse(bars.revealed) }
    }

    private companion object {
        const val DOCUMENT = "document"
    }
}
