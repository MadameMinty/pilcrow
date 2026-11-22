// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pilcrowmd.domain.model.DocumentStatistics
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Statistics dialog: its rows, each one TalkBack item, numbers grouped the language's way. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class StatisticsDialogTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(state: StatisticsState, onDismiss: () -> Unit = {}) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                StatisticsDialog(state = state, onDismiss = onDismiss)
            }
        }
        composeRule.waitForIdle()
    }

    private val isPoliteLiveRegion = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun counted(words: Int, headings: Int? = 3) =
        StatisticsState.Counted(DocumentStatistics(words, 5_678, 4_321, 12, 40, headings))

    private fun assertRow(spoken: String) =
        composeRule.onAllNodes(hasContentDescription(spoken), useUnmergedTree = true).assertCountEquals(1)

    @Test
    fun eachRowIsOneItemReadAsLabelThenValue() {
        show(counted(words = 1_234))
        composeRule.onNodeWithText("Statistics").assertExists()
        assertRow("Words, 1,234")
        assertRow("Characters, 5,678")
        assertRow("Characters without spaces, 4,321")
        assertRow("Paragraphs, 12")
        assertRow("Lines, 40")
        assertRow("Headings, 3")
        // 1,234 / 230 = 5.4, rounded up.
        assertRow("Reading time, 6 minutes")
        // The row's own texts are not separate TalkBack stops.
        composeRule.onAllNodesWithText("Words").assertCountEquals(0)
        composeRule.onNodeWithText(
            "Reading time at 230 words a minute, with every 5 characters of a formula as a word.",
            substring = true,
        ).assertExists()
    }

    @Test
    fun aLongReadingTimeIsInHoursAndMinutes() {
        show(counted(words = 230 * 125))
        assertRow("Reading time, 2 hours 5 minutes")
    }

    @Test
    fun aShortReadingTimeIsUnderAMinute() {
        show(counted(words = 229))
        assertRow("Reading time, Less than a minute")
    }

    @Test
    fun plainTextHasNoHeadingsRow() {
        show(counted(words = 10, headings = null))
        composeRule.onAllNodesWithContentDescription("Headings", substring = true).assertCountEquals(0)
        assertRow("Words, 10")
    }

    @Test
    fun plainTextFootnoteSaysItCountsTheTextAsWritten() {
        show(counted(words = 10, headings = null))
        composeRule.onNodeWithText(
            "Counted on the text as written. Lines are the file's lines. Reading time at 230 words a minute.",
        ).assertExists()
        composeRule.onAllNodesWithText("formula", substring = true).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "de-w411dp-h891dp-night-xxhdpi")
    fun numbersAreGroupedTheLanguagesWay() {
        show(counted(words = 1_234))
        assertRow("Wörter, 1.234")
        assertRow("Lesezeit, 6 Minuten")
    }

    @Test
    fun aQuickCountShowsNoProgressAndASlowOneDoes() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                StatisticsDialog(state = StatisticsState.Counting, onDismiss = {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithText("Counting…").assertCountEquals(0)
        composeRule.mainClock.advanceTimeBy(PAST_PROGRESS_DELAY_MS)
        composeRule.onNodeWithText("Counting…").assertExists()
    }

    @Test
    fun theProgressRowIsOneItem() {
        countThen(afterMs = PAST_PROGRESS_DELAY_MS) { }
        val progressOrText = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo) or
            hasText("Counting…")
        composeRule.onAllNodes(progressOrText).assertCountEquals(1)
        composeRule.onNode(hasText("Counting…") and hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertExists()
    }

    @Test
    fun aCountThatShowedProgressAnnouncesItsResult() {
        countThen(afterMs = PAST_PROGRESS_DELAY_MS) { it.value = counted(words = 1_234) }
        assertRow("Words, 1,234")
        composeRule.onAllNodes(isPoliteLiveRegion).assertCountEquals(1)
    }

    @Test
    fun aQuickCountIsNotAnnounced() {
        countThen(afterMs = 0) { it.value = counted(words = 1_234) }
        assertRow("Words, 1,234")
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertCountEquals(0)
    }

    /** Shows a running count, lets [afterMs] pass, runs [then] on the state, and lets a frame pass. */
    private fun countThen(afterMs: Long, then: (MutableState<StatisticsState>) -> Unit) {
        val state = mutableStateOf<StatisticsState>(StatisticsState.Counting)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                StatisticsDialog(state = state.value, onDismiss = {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(afterMs)
        then(state)
        composeRule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun outOfMemorySaysSo() {
        show(StatisticsState.OutOfMemory)
        composeRule.onNodeWithText("Not enough memory to count this document.").assertExists()
    }

    @Test
    fun closeDismisses() {
        var dismissed = 0
        show(counted(words = 1)) { dismissed++ }
        composeRule.onNodeWithText("Close").performClick()
        assertEquals(1, dismissed)
    }

    private companion object {
        const val PAST_PROGRESS_DELAY_MS = 200L
    }
}
