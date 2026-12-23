// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What [ButtonNamesTest] leaves out of [ButtonName]: the mouse, and the mode button's own long press. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class TooltipsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var clicks = 0

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme, content = content)
        }
    }

    private fun showToolbar(mode: ViewMode, enabled: Boolean = true) {
        val editing = mode == ViewMode.EDITOR
        show {
            PilcrowToolbar(
                currentMode = mode,
                onSearch = { clicks++ },
                onUndo = if (editing) ({}) else null,
                onRedo = if (editing) ({}) else null,
                undoRedo = UndoRedoState(canUndo = enabled, canRedo = enabled),
            )
        }
    }

    private fun assertLongPressShows(label: String) {
        composeRule.onNodeWithContentDescription(label).performTouchInput { longClick() }
        composeRule.onNodeWithText(label).assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aMouseButtonHeldPastTheLongPressTimeoutStillClicks() {
        showToolbar(ViewMode.READER)
        composeRule.onNodeWithContentDescription("Search").performMouseInput {
            moveTo(center)
            press()
            advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
            release()
        }
        assertEquals(1, clicks)
    }

    /**
     * TalkBack meets the same nodes as without tooltips: the label stays on one node, shown or not,
     * and no node gains a long-press action.
     */
    @Test
    fun theWrapperAddsNothingForTalkBack() {
        showToolbar(ViewMode.READER)
        val unmerged = composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode().descendants()
        // Only the mode button has a long press, its own: it switches to the third mode.
        assertEquals(1, unmerged.count { it.config.contains(SemanticsActions.OnLongClick) })
        composeRule.onAllNodesWithContentDescription("Search").assertCountEquals(1)
        assertLongPressShows("Search")
        composeRule.onAllNodesWithContentDescription("Search").assertCountEquals(1)
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap { listOf(it) + it.descendants() }
}
