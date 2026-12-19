// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import android.animation.ValueAnimator
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import com.pilcrowmd.ui.components.HoldMorphProgress
import com.pilcrowmd.ui.components.WELCOME_HOLD_LABEL_TEST_TAG
import com.pilcrowmd.ui.components.WelcomeScreen
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Holding Open turns its label into "Browse all" between the tap timeout and the long press, so the
 * gesture shows what it will do. A quick tap never shows it; letting go or the long press firing
 * puts "Open" back. New's "From template" is switched off: no long press, no morph.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w384dp-h832dp-night-450dpi")
class WelcomeHoldMorphTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private val tapTimeout = ViewConfiguration.getTapTimeout().toLong()
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

    @After
    fun restoreAnimations() = setAnimatorDurationScale(1f)

    private fun show(isLoading: Boolean = false) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                WelcomeScreen(
                    isLoading = isLoading,
                    onOpenFile = { calls += "open" },
                    onOpenAnyFile = { calls += "any file" },
                    onCreateFile = { calls += "new" },
                    onCreateFromTemplate = { calls += "template" },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
    }

    private fun open() = composeRule.onNode(hasText("Open") and hasClickAction())
    private fun new() = composeRule.onNode(hasText("New") and hasClickAction())

    private fun progress(node: SemanticsNodeInteraction = open()): Float? =
        node.fetchSemanticsNode().config.getOrNull(HoldMorphProgress)

    private fun advance(millis: Long) = composeRule.mainClock.advanceTimeBy(millis)

    private fun press(node: SemanticsNodeInteraction = open()) = node.performTouchInput { down(center) }
    private fun release(node: SemanticsNodeInteraction = open()) = node.performTouchInput { up() }

    private fun setAnimatorDurationScale(scale: Float) {
        ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }

    @Test
    fun aQuickTapOpensAndNeverShowsBrowseAll() {
        show()
        press()
        var most = 0f
        repeat((tapTimeout / FRAME_MS).toInt() - 1) {
            advance(FRAME_MS)
            most = maxOf(most, progress()!!)
        }
        release()
        repeat(SETTLE_FRAMES) {
            advance(FRAME_MS)
            most = maxOf(most, progress()!!)
        }
        assertEquals("never morphed", 0f, most)
        assertEquals(listOf("open"), calls)
    }

    @Test
    fun holdingPastTheTapTimeoutTurnsOpenIntoBrowseAllAndTheLongPressBrowses() {
        show()
        val rest = open().fetchSemanticsNode().size
        press()
        advance(tapTimeout + (longPressTimeout - tapTimeout) / 2)
        val midway = progress()!!
        // Starts at the tap timeout, not at the touch: halfway between the two timeouts reads about half.
        assertTrue("about half at mid-hold, was $midway", midway in MIDWAY_LOW..MIDWAY_HIGH)
        assertEquals("the square keeps its size", rest, open().fetchSemanticsNode().size)
        assertTrue("nothing run yet", calls.isEmpty())

        advance(longPressTimeout - tapTimeout)
        assertEquals("Browse all when the long press fires", 1f, progress())
        assertEquals(listOf("any file"), calls)
        assertEquals("the square keeps its size", rest, open().fetchSemanticsNode().size)

        release()
        advance(FRAME_MS)
        assertEquals("Open again once let go", 0f, progress())
        assertEquals("the long press does not also open", listOf("any file"), calls)
    }

    @Test
    fun theLabelStaysBrowseAllFromTheLongPressToTheRelease() {
        show()
        press()
        advance(tapTimeout)
        // Frame by frame up to the long press: the rise's next write must not lower the forced 1.
        repeat(longPressTimeout.toInt()) { if (calls.isEmpty()) advance(1) }
        assertEquals(listOf("any file"), calls)
        var least = 1f
        repeat(SETTLE_FRAMES) {
            least = minOf(least, progress()!!)
            advance(FRAME_MS)
        }
        assertEquals("Browse all from the long press on", 1f, least)
        release()
    }

    @Test
    fun lettingGoBeforeTheLongPressOpensAndRestoresOpen() {
        show()
        press()
        advance(tapTimeout + (longPressTimeout - tapTimeout) / 2)
        assertTrue("morphing", progress()!! > 0f)
        release()
        advance(FRAME_MS)
        assertEquals(0f, progress())
        repeat(SETTLE_FRAMES) { advance(FRAME_MS) }
        assertEquals(0f, progress())
        assertEquals(listOf("open"), calls)
    }

    @Test
    fun slidingOffCancelsAndRestoresOpen() {
        show()
        press()
        advance(tapTimeout + (longPressTimeout - tapTimeout) / 2)
        assertTrue("morphing", progress()!! > 0f)
        open().performTouchInput { cancel() }
        advance(FRAME_MS)
        assertEquals(0f, progress())
        assertTrue(calls.isEmpty())
    }

    @Test
    fun withAnimationsOffAnEarlyReleaseNeverShowsBrowseAll() {
        setAnimatorDurationScale(0f)
        show()
        press()
        advance(tapTimeout + (longPressTimeout - tapTimeout) / 2)
        assertEquals("still Open while a release would open", 0f, progress())
        release()
        advance(FRAME_MS)
        assertEquals(0f, progress())
        assertEquals(listOf("open"), calls)
    }

    @Test
    fun withAnimationsOffTheLabelSwitchesAtTheLongPress() {
        setAnimatorDurationScale(0f)
        show()
        press()
        advance(longPressTimeout + FRAME_MS)
        assertEquals("Browse all when the long press fires", 1f, progress())
        assertEquals(listOf("any file"), calls)
        release()
        advance(FRAME_MS)
        assertEquals(0f, progress())
    }

    @Test
    fun aDisabledSquareNeverMorphs() {
        show(isLoading = true)
        press()
        advance(longPressTimeout * 2)
        assertEquals(0f, progress())
        release()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun talkBackReadsOnlyOpenAndOffersAnyFileByName() {
        show()
        val node = open().fetchSemanticsNode()
        assertEquals(listOf("Open"), node.config[SemanticsProperties.Text].map { it.text })
        assertEquals("Open any file", node.config[SemanticsActions.OnLongClick].label)
        assertEquals(
            "one hold label, Open's",
            1,
            composeRule.onAllNodesWithTag(WELCOME_HOLD_LABEL_TEST_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun newHasNoLongPressWhileFromTemplateIsOff() {
        show()
        val node = new().fetchSemanticsNode()
        assertFalse("no long-press action", node.config.contains(SemanticsActions.OnLongClick))
        assertNull("no morph", progress(new()))
        val rest: IntSize = node.size
        press(new())
        advance(longPressTimeout * 2)
        assertEquals(rest, new().fetchSemanticsNode().size)
        release(new())
        advance(FRAME_MS)
        assertFalse("From template never runs", "template" in calls)
    }

    private companion object {
        const val FRAME_MS = 16L
        const val SETTLE_FRAMES = 10

        /** Half, give or take a couple of frames of the morph's span. */
        const val MIDWAY_LOW = 0.3f
        const val MIDWAY_HIGH = 0.7f
    }
}
