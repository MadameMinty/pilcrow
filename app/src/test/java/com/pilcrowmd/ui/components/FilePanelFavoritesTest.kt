// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.PanelFavoriteRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** S8-A142 T6: the Favorites tab. Clicks call back directly, so `waitForIdle` is a real barrier. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class FilePanelFavoritesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_800_000_000_000L
    private val trip = Uri.parse("content://p/trip")
    private val calls = mutableListOf<String>()
    private val actions = FilePanelActions(
        onOpenRecent = { calls += "open $it" },
        onRemoveFavorite = { calls += "unstar $it" },
    )

    private fun show(rows: List<PanelFavoriteRow>) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                FilePanel(
                    selected = FilePanelTab.FAVORITES,
                    onSelect = {},
                    state = FilePanelState(favoriteRows = rows, nowMillis = now),
                    actions = actions,
                )
            }
        }
    }

    private fun row(
        folder: String? = "Notes",
        lastModified: Long? = now - HOUR,
        available: Boolean = true,
        missing: Boolean = false,
    ) = PanelFavoriteRow(trip, "trip.md", folder, now - 3 * HOUR, lastModified, available, missing)

    @Test
    fun aRowShowsItsFolderAndWhenItWasEdited() {
        show(listOf(row()))
        composeRule.onNodeWithText("Notes · edited 1 hr. ago").assertExists()
    }

    @Test
    fun withoutAnEditedTimeTheFolderAlone() {
        show(listOf(row(lastModified = null)))
        composeRule.onNodeWithText("Notes").assertExists()
    }

    @Test
    fun withoutAnEditedTimeOrAFolderWhenItWasAdded() {
        show(listOf(row(folder = null, lastModified = null)))
        composeRule.onNodeWithText("Added 3 hr. ago").assertExists()
    }

    @Test
    fun tappingARowOpensIt() {
        show(listOf(row()))
        composeRule.onNodeWithText("trip.md").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("open $trip"), calls)
    }

    @Test
    fun theFilledStarRemovesFromFavoritesAtOnceWithoutAsking() {
        show(listOf(row()))
        composeRule.onNodeWithContentDescription("More options for trip.md").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Add to Favorites").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Remove from Favorites").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("unstar $trip"), calls)
        composeRule.onNodeWithText("This only removes it from the list. The file stays on your device.")
            .assertDoesNotExist()
    }

    /** Long-press > Remove from Favorites, with the clock driven by hand. */
    private fun removeByMenu() {
        composeRule.onNodeWithText("trip.md").performTouchInput { longClick() }
        composeRule.mainClock.advanceTimeBy(SETTLE_MS)
        composeRule.onNodeWithText("Remove from Favorites").performClick()
        composeRule.mainClock.advanceTimeBy(SETTLE_MS)
    }

    // The clock is driven by hand so the test decides when the snackbar's time has passed.
    @Test
    fun removeHidesTheFavoriteWithUndoAndRemovesItOnlyWhenTheSnackbarEnds() {
        composeRule.mainClock.autoAdvance = false
        show(listOf(row()))
        removeByMenu()
        composeRule.onNodeWithText("trip.md").assertDoesNotExist()
        composeRule.onNodeWithText("Removed from Favorites").assertExists()
        assertEquals(emptyList<String>(), calls)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_MS)
        assertEquals(listOf("unstar $trip"), calls)
    }

    @Test
    fun undoBringsTheFavoriteBackAndNeverRemovesIt() {
        composeRule.mainClock.autoAdvance = false
        show(listOf(row()))
        removeByMenu()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_MS)
        composeRule.onNodeWithText("trip.md").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aMissingFavoriteSaysSoAndATapOffersRemove() {
        show(listOf(row(missing = true)))
        composeRule.onNodeWithText("Can't find this file").assertExists()
        composeRule.onNodeWithText("trip.md").performClick()
        composeRule.onNode(hasText("Remove from Favorites")).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("unstar $trip"), calls)
    }

    @Test
    fun aFavoriteThatLostItsGrantOffersRemoveOnATap() {
        show(listOf(row(available = false)))
        composeRule.onNodeWithText("trip.md").performClick()
        composeRule.onNodeWithText("Remove trip.md from Favorites?").assertExists()
        assertEquals(emptyList<String>(), calls)
        composeRule.onNode(hasText("Remove from Favorites")).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("unstar $trip"), calls)
    }

    @Test
    fun aFavoriteThatLostItsGrantNeedsReopening() {
        show(listOf(row(available = false)))
        composeRule.onNodeWithText("Notes · edited 1 hr. ago · needs reopening").assertExists()
    }

    @Test
    fun theEmptyTabTeachesTheStarAndHasNoButtons() {
        show(emptyList())
        composeRule.onNodeWithText("Star a file to keep it here.").assertExists()
        composeRule.onNodeWithText("Tap the star or long-press to remove.").assertExists()
        // S8-A157: Recent's buttons and its Browse all files line are only measured or laid out here
        // for their room; TalkBack (which reads the merged tree) must find none of them.
        listOf("Open file", "New file", "Can't see your file? Browse all files").forEach {
            composeRule.onNodeWithText(it).assertDoesNotExist()
        }
    }

    private companion object {
        const val HOUR = 3_600_000L

        /** Long enough for the menu to open or close. */
        const val SETTLE_MS = 1_000L

        /** Longer than a short snackbar (4 s). */
        const val SNACKBAR_MS = 5_000L
    }
}
