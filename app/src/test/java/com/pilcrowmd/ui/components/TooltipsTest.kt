// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.screen.TransientBanner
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

/**
 * A control that draws only a glyph shows its word on a long press. The guards fail for a button
 * added to the toolbar, the formatting bar or the search bar without [Tooltip].
 */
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

    private fun showFormattingBar() = show { FormattingBar(onAction = {}, onUndo = {}, onRedo = {}) }

    private fun showSearchBar() = show { SearchBar(query = "word", matchCount = 3) }

    private fun assertLongPressShows(label: String) {
        composeRule.onNodeWithContentDescription(label).performTouchInput { longClick() }
        composeRule.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    fun readModeToolbarButtonsShowTheirWords() {
        showToolbar(ViewMode.READER)
        listOf(
            "Search",
            "Contents",
            "Export as PDF",
            "More actions",
            "Close file",
        ).forEach(::assertLongPressShows)
    }

    @Test
    fun editModeToolbarButtonsShowTheirWords() {
        showToolbar(ViewMode.EDITOR)
        listOf("Save", "Undo", "Redo").forEach(::assertLongPressShows)
    }

    @Test
    fun aDisabledToolbarButtonStillShowsItsWord() {
        showToolbar(ViewMode.EDITOR, enabled = false)
        assertLongPressShows("Undo")
    }

    @Test
    fun formattingBarButtonsShowTheirWords() {
        showFormattingBar()
        composeRule.onNodeWithContentDescription("More formatting").performClick()
        (FIRST_ROW + SECOND_ROW).forEach(::assertLongPressShows)
    }

    @Test
    fun searchBarButtonsShowTheirWords() {
        showSearchBar()
        listOf("Previous match", "Next match", "Close search").forEach(::assertLongPressShows)
    }

    @Test
    fun settingsCloseAndTextSizeStepsShowTheirWords() {
        show { SettingsScreen(appVersion = "1.0.0") }
        assertLongPressShows("Close Settings")
        // One pair of steps per text size setting; the first pair stands for both.
        listOf("Smaller text", "Larger text").forEach { label ->
            composeRule.onAllNodesWithContentDescription(label)[0].performTouchInput { longClick() }
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
    }

    @Test
    fun fontSetButtonsShowTheirFontNames() {
        show { SettingsScreen(appVersion = "1.0.0") }
        FONT_NAMES.forEach { (label, font) ->
            composeRule.onNodeWithText(label).performTouchInput { longClick() }
            composeRule.onNodeWithText(font).assertIsDisplayed()
        }
    }

    /** Each font set button stays one radio button that TalkBack reads by its own label, shown or not. */
    @Test
    fun fontSetButtonsKeepTheirTalkBackLabels() {
        show { SettingsScreen(appVersion = "1.0.0") }
        val unmerged = composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode().descendants()
        assertTrue(unmerged.none { it.config.contains(SemanticsActions.OnLongClick) })
        FONT_NAMES.forEach { (label, font) ->
            composeRule.onNodeWithText(font).assertDoesNotExist()
            assertSpokenAs(label)
            composeRule.onNodeWithText(label).performTouchInput { longClick() }
            assertSpokenAs(label)
        }
    }

    @Test
    fun aLongPressOnAFontSetKeepsTheSelection() {
        val chosen = mutableListOf<String>()
        show {
            var fontSetId by remember { mutableStateOf("source") }
            SettingsScreen(
                appVersion = "1.0.0",
                fontSetId = fontSetId,
                onFontSetSelected = {
                    chosen += it
                    fontSetId = it
                },
            )
        }
        FONT_NAMES.forEach { (label, font) ->
            composeRule.onNodeWithText(label).performTouchInput { longClick() }
            composeRule.onNodeWithText(font).assertIsDisplayed()
        }
        assertEquals(emptyList<String>(), chosen)
        composeRule.onNodeWithText("Classic").assertIsSelected()
        composeRule.onNodeWithText("Book").assertIsNotSelected()
        composeRule.onNodeWithText("Modern").assertIsNotSelected()
    }

    private fun assertSpokenAs(label: String) {
        composeRule.onAllNodesWithText(label).assertCountEquals(1)
        val node = composeRule.onNodeWithText(label).fetchSemanticsNode()
        assertEquals(Role.RadioButton, node.config.getOrNull(SemanticsProperties.Role))
        assertEquals(listOf(label), node.config[SemanticsProperties.Text].map { it.text })
        assertEquals(null, node.config.getOrNull(SemanticsProperties.ContentDescription))
    }

    @Test
    fun licensesCloseAndBackShowTheirWords() {
        show { LicensesScreen(onClose = {}) }
        assertLongPressShows("Close")
        composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).onFirst()
            .performClick()
        assertLongPressShows("Back")
    }

    @Test
    fun removingARecentFileShowsItsWord() {
        show {
            RecentRow(RecentFileUi(Uri.parse("content://files/notes.md"), "notes.md", 0L, available = true), {}, {})
        }
        assertLongPressShows("Remove from Recent")
    }

    @Test
    fun aBannerCloseShowsItsWord() {
        show { TransientBanner(onClick = {}, onClose = {}) }
        assertLongPressShows("Close notice")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aMouseRestingOnAButtonShowsItsWord() {
        showToolbar(ViewMode.READER)
        composeRule.onNodeWithContentDescription("Search").performMouseInput { enter(center) }
        composeRule.onNodeWithText("Search").assertIsDisplayed()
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

    @Test
    fun aLongPressDoesNotClick() {
        showToolbar(ViewMode.READER)
        assertLongPressShows("Search")
        assertEquals(0, clicks)
    }

    @Test
    fun aDragAfterALongPressStillScrollsTheRow() {
        val scroll = ScrollState(0)
        show {
            Row(Modifier.width(200.dp).horizontalScroll(scroll)) {
                repeat(20) { i ->
                    Tooltip("Step $i") {
                        IconButton(
                            onClick = { clicks++ },
                            modifier = Modifier.semantics { contentDescription = "Step $i" },
                        ) {}
                    }
                }
            }
        }
        composeRule.onNodeWithContentDescription("Step 0").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(20) { moveBy(Offset(-10f, 0f)) }
            up()
        }
        composeRule.waitForIdle()
        assertTrue("scrolled ${scroll.value}px", scroll.value > 0)
        assertEquals(0, clicks)
    }

    @Test
    fun aTapStillClicksAndShowsNoTooltip() {
        showToolbar(ViewMode.READER)
        composeRule.onNodeWithContentDescription("Search").performClick()
        assertEquals(1, clicks)
        composeRule.onNodeWithText("Search").assertDoesNotExist()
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

    @Test
    fun everyReadModeToolbarButtonHasATooltip() {
        showToolbar(ViewMode.READER)
        assertEveryGlyphButtonHasATooltip(expected = 5)
    }

    @Test
    fun everyEditModeToolbarButtonHasATooltip() {
        showToolbar(ViewMode.EDITOR)
        assertEveryGlyphButtonHasATooltip(expected = 7)
    }

    @Test
    fun everyFormattingBarButtonHasATooltip() {
        showFormattingBar()
        composeRule.onNodeWithContentDescription("More formatting").performClick()
        assertEveryGlyphButtonHasATooltip(expected = FIRST_ROW.size + SECOND_ROW.size)
    }

    @Test
    fun everySearchBarButtonHasATooltip() {
        showSearchBar()
        assertEveryGlyphButtonHasATooltip(expected = 3)
    }

    /**
     * Long-presses every node that clicks, has a label, draws no text and has no long press of its own,
     * and expects its label.
     */
    private fun assertEveryGlyphButtonHasATooltip(expected: Int) {
        val labels = composeRule.onRoot().fetchSemanticsNode().descendants().filter {
            it.config.contains(SemanticsActions.OnClick) &&
                it.config.contains(SemanticsProperties.ContentDescription) &&
                it.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() &&
                !it.config.contains(SemanticsActions.SetText) &&
                !it.config.contains(SemanticsActions.OnLongClick)
        }.map { it.config[SemanticsProperties.ContentDescription].joinToString() }
        assertEquals("glyph-only buttons found: $labels", expected, labels.size)
        labels.forEach(::assertLongPressShows)
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap { listOf(it) + it.descendants() }

    private companion object {
        val FIRST_ROW =
            listOf("Bold", "Italic", "Heading", "Bulleted list", "Checkbox", "Link", "Undo", "Redo", "More formatting")
        val SECOND_ROW = listOf("Inline code", "Quote", "Table", "Strikethrough", "Divider", "Outdent", "Indent")
        val FONT_NAMES =
            listOf("Classic" to "Source Serif 4", "Book" to "Merriweather", "Modern" to "Atkinson Hyperlegible Next")
    }
}
