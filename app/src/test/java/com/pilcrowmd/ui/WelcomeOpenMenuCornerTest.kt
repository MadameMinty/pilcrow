// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.pilcrowmd.ui.components.HoldMorphProgress
import com.pilcrowmd.ui.components.WelcomeScreen
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Open's split-button corner: a ▾ over the square's top-end corner opens a menu with the tap's
 * picker ("Markdown & text") and the long press's ("Browse all"). A touch on the ▾ never reaches the
 * square. New has no corner while "From template" is off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w384dp-h832dp-night-450dpi")
class WelcomeOpenMenuCornerTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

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
    }

    private fun open() = composeRule.onNode(hasText("Open") and hasClickAction())
    private fun corner() = composeRule.onNode(hasContentDescription(OPEN_MORE) and hasClickAction())
    private fun markdownItem() = composeRule.onNodeWithText("Markdown & text")
    private fun anyFileItem() = composeRule.onNodeWithText("Browse all")

    private fun progress(): Float? = open().fetchSemanticsNode().config.getOrNull(HoldMorphProgress)

    @Test
    fun openHasACornerButtonWithA48dpTargetAtItsTopEnd() {
        show()
        corner()
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val square = open().fetchSemanticsNode().boundsInRoot
        val target = corner().fetchSemanticsNode().boundsInRoot
        assertEquals("top edge", square.top, target.top, PX)
        assertEquals("end edge", square.right, target.right, PX)
    }

    @Test
    // Arabic has no strings here: English text, right-to-left layout.
    @Config(qualifiers = "ar-ldrtl-w384dp-h832dp-night-450dpi")
    fun rightToLeftTheCornerIsAtTheTopStart() {
        show()
        val square = open().fetchSemanticsNode().boundsInRoot
        val target = corner().fetchSemanticsNode().boundsInRoot
        assertEquals("top edge", square.top, target.top, PX)
        assertEquals("left edge", square.left, target.left, PX)
    }

    @Test
    fun tappingTheCornerOpensTheMenuAndNothingElse() {
        show()
        markdownItem().assertDoesNotExist()
        corner().performClick()
        composeRule.waitForIdle()
        markdownItem().assertExists()
        anyFileItem().assertExists()
        assertTrue("the square's tap did not run", calls.isEmpty())
        assertEquals("no morph", 0f, progress())
    }

    @Test
    fun holdingTheCornerNeverMorphsOpenAndOpensTheMenuOnRelease() {
        show()
        composeRule.mainClock.autoAdvance = false
        corner().performTouchInput { down(center) }
        var most = 0f
        repeat(HOLD_FRAMES) {
            composeRule.mainClock.advanceTimeBy(FRAME_MS)
            most = maxOf(most, progress()!!)
        }
        corner().performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals("Open never morphed", 0f, most)
        assertTrue("neither Open nor Browse all ran", calls.isEmpty())
        markdownItem().assertExists()
    }

    @Test
    fun markdownAndTextRunsOpenAndClosesTheMenu() {
        show()
        corner().performClick()
        markdownItem().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("open"), calls)
        markdownItem().assertDoesNotExist()
    }

    @Test
    fun anyFileRunsTheLongPressActionAndClosesTheMenu() {
        show()
        corner().performClick()
        anyFileItem().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("any file"), calls)
        anyFileItem().assertDoesNotExist()
    }

    @Test
    fun newHasNoCornerWhileFromTemplateIsOff() {
        show()
        composeRule.onNode(hasContentDescription("More ways to create")).assertDoesNotExist()
        assertEquals(
            "Open's corner is the only one",
            1,
            composeRule.onAllNodesWithContentDescription("More ways", substring = true).fetchSemanticsNodes().size,
        )
    }

    @Test
    fun theCornerIsDisabledWhileLoading() {
        show(isLoading = true)
        corner().assertIsNotEnabled()
        corner().performClick()
        composeRule.waitForIdle()
        markdownItem().assertDoesNotExist()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun aLoadClosesTheMenuForGood() {
        var loading by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                WelcomeScreen(isLoading = loading)
            }
        }
        corner().performClick()
        markdownItem().assertExists()
        loading = true
        composeRule.waitForIdle()
        markdownItem().assertDoesNotExist()
        loading = false
        composeRule.waitForIdle()
        markdownItem().assertDoesNotExist()
    }

    /**
     * The order as TalkBack receives it: Compose's traversal links, read from the accessibility node
     * provider with an accessibility service reported as running (see JumpControlsTalkBackTest), not
     * the semantics tree's declaration order.
     */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Compose's on-screen check needs real Region arithmetic
    fun talkBackReadsTheCornerAsItsOwnButtonAfterOpen() {
        startTalkBack()
        show()
        val square = open().fetchSemanticsNode()
        assertEquals(listOf("Open"), square.config[SemanticsProperties.Text].map { it.text })
        assertEquals("Open any file", square.config[SemanticsActions.OnLongClick].label)
        assertFalse(
            "Open does not swallow the corner's name",
            square.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { OPEN_MORE in it },
        )
        val target = corner().fetchSemanticsNode()
        assertEquals("one traversal group: the square and its corner", target.parent?.id, square.parent?.id)
        assertEquals(true, target.parent?.config?.getOrNull(SemanticsProperties.IsTraversalGroup))
        assertEquals("the corner reads right after Open", target.id, nodeInfo(square.id).extras.getInt(BEFORE, NONE))
        assertEquals(OPEN_MORE, nodeInfo(target.id).contentDescription?.toString())
    }

    private fun startTalkBack() {
        val accessibility = composeRule.activity.getSystemService(AccessibilityManager::class.java)
        shadowOf(accessibility).setEnabled(true)
        shadowOf(accessibility).setTouchExplorationEnabled(true)
        shadowOf(accessibility).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    }

    /** The node TalkBack would get for the Compose node [id], from the Compose view's provider. */
    private fun nodeInfo(id: Int): AccessibilityNodeInfo {
        val composeView = checkNotNull(findComposeView(composeRule.activity.window.decorView))
        return checkNotNull(composeView.accessibilityNodeProvider?.createAccessibilityNodeInfo(id)) {
            "no accessibility node for semantics id $id"
        }
    }

    private fun findComposeView(view: View): View? {
        if (view.javaClass.simpleName == "AndroidComposeView") return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findComposeView(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private companion object {
        const val OPEN_MORE = "More ways to open"
        const val BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1

        /** Bounds are in px; rounding moves them by under one. */
        const val PX = 1f

        const val FRAME_MS = 16L

        /** About twice the long-press timeout. */
        const val HOLD_FRAMES = 64
    }
}
