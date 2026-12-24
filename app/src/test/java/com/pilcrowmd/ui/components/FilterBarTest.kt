// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileMark
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterRow
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.ModifiedRange
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.Toggle
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.FolderRowUi
import com.pilcrowmd.viewmodel.PanelFavoriteRow
import com.pilcrowmd.viewmodel.PanelFolderPlace
import com.pilcrowmd.viewmodel.PanelFolderRow
import com.pilcrowmd.viewmodel.PanelFolderUi
import com.pilcrowmd.viewmodel.PanelRecentRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import android.net.Uri as AndroidUri

/** F63, F64: the filter bar under the panel's lists, its open list, and the lists it filters. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class FilterBarTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_800_000_000_000L
    private val work = AndroidUri.parse("content://p/tree/work")
    private val vaults = listOf(FolderRowUi(work, "Work", null, available = true, selected = false))
    private val calls = mutableListOf<String>()

    private fun uri(name: String) = AndroidUri.parse("content://p/$name")

    private fun recent(vararg names: String) =
        names.mapIndexed { i, name -> PanelRecentRow(uri(name), name, null, now - (i + 1) * HOUR, true) }

    private fun favorites(vararg names: String) =
        names.map { PanelFavoriteRow(uri(it), it, null, now, null, available = true, missing = false) }

    private fun files(vararg names: String) = names.map { FilterRow(uri(it).toString(), it) }

    private fun show(
        tab: FilePanelTab,
        state: FilePanelState,
        filters: TestFilters,
        documents: List<String> = emptyList(),
    ) {
        val annotated = documents.map { DocumentAnnotations(uri(it).toString(), it, listOf(ANNOTATION)) }
        compose.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                BackHandler { calls += "back" }
                Column {
                    BasicTextField("reader", {}, Modifier.testTag("reader"))
                    FilePanel(
                        selected = tab,
                        onSelect = {},
                        state = state.copy(nowMillis = now),
                        actions = FilePanelActions(
                            onRemoveRecent = { calls += "removed ${it.lastPathSegment}" },
                            onOpenNote = { calls += "open $it" },
                            onOpenSubfolder = { calls += "into $it" },
                        ),
                        hedera = FilePanelHedera(
                            annotationsTab = {
                                val actions = KeptAnnotationsActions(
                                    onDiscard = { uris ->
                                        calls += "discard " + uris.map { it.substringAfterLast('/') }
                                    },
                                )
                                AnnotationsTab(annotated, it, actions = actions)
                            },
                            filters = { filters.panel() },
                        ),
                    )
                }
            }
        }
    }

    private fun showRecent(vararg names: String, today: LocalDate = TestFilters.TODAY): TestFilters {
        val filters = TestFilters(mapOf(FilterTab.RECENT to files(*names)), today = today)
        show(FilePanelTab.RECENT, FilePanelState(recentRows = recent(*names), folderRows = vaults), filters)
        return filters
    }

    private fun button(name: String) = compose.onNode(hasContentDescription(name))
    private fun openList() = button("Filter and sort").performClick()
    private fun row(name: String) = compose.onNodeWithText(name)
    private fun field() = button("Search names")
    private fun state(text: String) = hasStateDescription(text)
    private fun topOf(name: String) = row(name).fetchSemanticsNode().boundsInRoot.top

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** The keyboard [height] px high, or down for 0, as the system reports it. */
    private fun keyboard(height: Int) {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), height > 0)
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        compose.waitForIdle()
    }

    // ---- the bar --------------------------------------------------------------------------------

    @Test
    fun theBarIsUnderRecentAndNotUnderTheListOfVaults() {
        showRecent("a.md")
        field().assertIsDisplayed()
        val bar = field().fetchSemanticsNode().boundsInRoot
        assertTrue(bar.bottom <= compose.onNodeWithText("Vaults").fetchSemanticsNode().boundsInRoot.top)
        assertTrue(bar.top >= row("a.md").fetchSemanticsNode().boundsInRoot.bottom)
    }

    @Test
    fun theListOfVaultsHasNoBarAndAVaultHasOne() {
        show(FilePanelTab.MY_FOLDERS, FilePanelState(folderRows = vaults), TestFilters(emptyMap()))
        row("Work").assertExists()
        field().assertDoesNotExist()
    }

    @Test
    fun aPanelWithoutFiltersHasNoBar() {
        compose.setContent { FilePanel(FilePanelTab.RECENT, {}, state = FilePanelState(recentRows = recent("a.md"))) }
        field().assertDoesNotExist()
    }

    @Test
    fun typingShowsTheMatchesBestFirstAndTheXBringsAllBack() {
        val filters = showRecent("more.md", "retro.md", "trip.md")
        field().performTextInput("re")
        assertEquals("re", filters.filters[FilterTab.RECENT]?.text)
        row("trip.md").assertDoesNotExist()
        assertTrue("a name that starts with it comes first", topOf("retro.md") < topOf("more.md"))

        button("Clear search").performClick()
        row("trip.md").assertExists()
        assertTrue(topOf("more.md") < topOf("retro.md"))
    }

    @Test
    fun theFilterButtonSaysWhichFiltersAreOn() {
        val filters = showRecent("a.md")
        button("Filter and sort").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        filters.filters[FilterTab.RECENT] =
            FileFilter(mark = FileMark.CANT_OPEN, starred = Toggle.NOT, reading = ReadingStatus.DONE)
        button("Filter and sort").assert(state("Can't open, Starred: Not, Done"))
    }

    // ---- the keyboard ---------------------------------------------------------------------------

    @Test
    fun theTabsGoWhileTheKeyboardIsUpForTheBarAndTheBarRidesOnIt() {
        showRecent("a.md")
        field().performClick()
        val before = field().fetchSemanticsNode().boundsInRoot.bottom
        keyboard(KEYBOARD)
        compose.onNodeWithText("Vaults").assertDoesNotExist()
        val root = compose.activity.window.decorView.height
        val after = field().fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("bar at $after, was $before, keyboard from ${root - KEYBOARD}", after <= root - KEYBOARD)

        keyboard(0)
        compose.onNodeWithText("Vaults").assertExists()
    }

    @Test
    fun theKeyboardPutAwayEndsTheTypingAndBringsTheButtonsBack() {
        showRecent("a.md")
        field().performClick().assertIsFocused()
        row("Open file").assertDoesNotExist()
        keyboard(KEYBOARD)
        keyboard(0)
        field().assertIsNotFocused()
        row("Open file").assertExists()
        back()
        assertEquals(listOf("back"), calls)
    }

    @Test
    fun theKeyboardOfAnotherFieldLeavesThePanelAlone() {
        showRecent("a.md")
        compose.onNodeWithTag("reader").performClick()
        val before = field().fetchSemanticsNode().boundsInRoot
        keyboard(KEYBOARD)
        compose.onNodeWithText("Vaults").assertExists()
        assertEquals(before, field().fetchSemanticsNode().boundsInRoot)
    }

    // ---- the open list --------------------------------------------------------------------------

    @Test
    fun theOpenListCountsAndClears() {
        val filters = showRecent("agenda.md", "trip.md")
        openList()
        row("2 files").assertIsDisplayed()
        row("Clear").assertDoesNotExist()

        field().performTextInput("trip")
        row("1 of 2").assertIsDisplayed()
        row("Clear").performClick()
        row("2 files").assertIsDisplayed()
        assertEquals(FileFilter(), filters.filters[FilterTab.RECENT])

        button("Close filters").performClick()
        row("2 files").assertDoesNotExist()
        button("Filter and sort").assertExists()
    }

    @Test
    fun theOpenListTakesNoRoomAboveTheFilesAndPutsTheButtonsAway() {
        showRecent("a.md")
        val top = topOf("a.md")
        row("Open file").assertExists()
        openList()
        assertEquals(top, topOf("a.md"))
        row("Open file").assertDoesNotExist()
        button("Close filters").performClick()
        row("Open file").assertExists()
    }

    private fun SemanticsNodeInteraction.pull(dp: Int) = performTouchInput {
        swipe(center, center + Offset(0f, dp.dp.toPx()), durationMillis = 300)
    }

    @Test
    fun aPullUpOnTheBarOpensTheListAndAPullDownClosesIt() {
        showRecent("a.md")
        field().pull(-20)
        button("Close filters").assertDoesNotExist()
        field().pull(20 + 60)
        button("Close filters").assertDoesNotExist()
        field().pull(-80)
        button("Close filters").assertIsDisplayed()

        button("Vault").pull(-80)
        button("Close filters").assertIsDisplayed()
        button("Vault").pull(80)
        button("Close filters").assertDoesNotExist()

        button("Filter and sort").pull(-80)
        row("1 file").pull(80)
        button("Close filters").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun aListThatScrollsClosesOnlyFromItsTop() {
        showRecent("a.md")
        openList()
        button("Done").performScrollTo()
        button("Done").pull(40)
        button("Close filters").assertIsDisplayed()
        button("Sort by name").performScrollTo()
        button("Sort by name").pull(100)
        button("Close filters").assertDoesNotExist()
    }

    @Test
    fun aSortArrowGoesOnThenAroundThenOff() {
        val filters = showRecent("b.md", "a.md")
        openList()
        button("Sort by name").assert(state("Off")).performClick()
        assertTrue(topOf("a.md") < topOf("b.md"))
        button("Sort by name").assert(state("Ascending")).performClick()
        assertTrue(topOf("b.md") < topOf("a.md"))
        button("Sort by name").assert(state("Descending"))

        button("Sort by date modified").performClick().assert(state("Descending"))
        button("Sort by name").assert(state("Off"))
        repeat(2) { button("Sort by date modified").performClick() }
        assertEquals(null, filters.sorts[FilterTab.RECENT])
    }

    @Test
    fun aToggleGoesFromAnyToOnlyToNotAndBack() {
        val filters = showRecent("a.md")
        openList()
        for (next in listOf("Any" to Toggle.ONLY, "Only" to Toggle.NOT, "Not" to Toggle.ANY)) {
            button("Starred").assert(state(next.first)).performClick()
            assertEquals(next.second, filters.filters[FilterTab.RECENT]?.starred)
        }
    }

    @Test
    fun thePartsOfAGroupTurnEachOtherOff() {
        val filters = showRecent("a.md")
        openList()
        button("Started").assertIsOff().performClick().assertIsOn()
        button("Done").performClick().assertIsOn()
        button("Started").assertIsOff()
        button("Done").performClick().assertIsOff()
        assertEquals(null, filters.filters[FilterTab.RECENT]?.reading)
    }

    @Test
    fun theTogglesStandInTheirOrder() {
        showRecent("a.md")
        openList()
        val lefts = TOGGLES.map { button(it).fetchSemanticsNode().boundsInRoot.left }
        assertEquals(lefts.sorted(), lefts)
    }

    @Test
    fun whatCannotChangeTheListIsGreyed() {
        val state = FilePanelState(favoriteRows = favorites("a.md"), folderRows = vaults)
        show(FilePanelTab.FAVORITES, state, TestFilters(mapOf(FilterTab.FAVORITES to files("a.md"))))
        openList()
        listOf("Starred", "Updated", "New").forEach { button(it).assertIsNotEnabled() }
        listOf("Annotated", "Can't open", "Started", "Vault", "Modified").forEach { button(it).assertIsEnabled() }
    }

    @Test
    fun annotationsHaveNoDates() {
        val filters = TestFilters(mapOf(FilterTab.ANNOTATIONS to files("a.md")))
        show(FilePanelTab.ANNOTATIONS, FilePanelState(), filters, documents = listOf("a.md"))
        openList()
        listOf("Modified", "Sort by date modified", "Annotated").forEach { button(it).assertIsNotEnabled() }
        button("Sort by name").assertIsEnabled()
    }

    @Test
    fun aVaultOrNoneIsPicked() {
        val filters = showRecent("a.md")
        openList()
        button("Vault").assert(state("Any vault")).performClick()
        row("Work").performClick()
        assertEquals(VaultFilter.In("$work"), filters.filters[FilterTab.RECENT]?.vault)
        button("Vault").assert(state("Work")).performClick()
        row("Not in a vault").performClick()
        assertEquals(VaultFilter.NotInVault, filters.filters[FilterTab.RECENT]?.vault)
    }

    @Test
    fun theControlsAreButtonsWithRoomForAFinger() {
        showRecent("a.md")
        openList()
        val names = TOGGLES + listOf("Sort by name", "Sort by date modified", "Modified", "Vault", "Close filters")
        for (name in names) {
            val node = button(name).fetchSemanticsNode()
            assertTrue("$name has a role", node.config.getOrNull(SemanticsProperties.Role) in ROLES)
            val touch = node.touchBoundsInRoot
            val least = with(compose.density) { 48.dp.toPx() } - 1
            assertTrue("$name is ${touch.size}", touch.width >= least && touch.height >= least)
        }
    }

    @Test
    fun aLongPressShowsATogglesName() {
        val filters = showRecent("a.md")
        openList()
        button("New").performTouchInput { longClick() }
        row("New").assertExists()
        assertEquals(null, filters.filters[FilterTab.RECENT]?.mark)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-night-xxhdpi")
    fun inLandscapeTheOpenListScrollsToItsToggles() {
        showRecent("a.md")
        openList()
        row("a.md").assertIsDisplayed()
        button("Done").performScrollTo().assertIsDisplayed().performClick().assertIsOn()
        button("Close filters").assertIsDisplayed()
    }

    // ---- dates ----------------------------------------------------------------------------------

    private fun modified(filters: TestFilters) = filters.filters[FilterTab.RECENT]?.modified ?: ModifiedRange()

    /** The day [text] in the calendar: Material names it by its full date. */
    private fun day(text: String): SemanticsNodeInteraction = compose.onNode(hasText(text, substring = true))

    @Test
    fun theDatesStartAtTheLastSevenDaysAndApplyWithOkOnly() {
        val filters = showRecent("a.md")
        openList()
        button("Modified").assert(state("Any time")).performClick()
        row("Last 7 days").assertIsSelected()
        button("From").assert(state("Dec 16, 2026")).assertIsSelected()
        button("To").assert(state("No end")).assertIsNotSelected()
        row("Cancel").performClick()
        assertEquals(ModifiedRange(), modified(filters))

        button("Modified").performClick()
        assertEquals(ModifiedRange(), modified(filters))
        row("OK").performClick()
        assertEquals(ModifiedRange(from = LocalDate.of(2026, 12, 16)), modified(filters))
        button("Modified").assert(state("Last 7 days"))
    }

    @Test
    fun aShortcutSetsTheFirstDayAndEmptiesTheLast() {
        val filters = showRecent("a.md")
        filters.filters[FilterTab.RECENT] =
            FileFilter(modified = ModifiedRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5)))
        openList()
        button("Modified").assert(state("Dec 1, 2026 to Dec 5, 2026")).performClick()
        row("This year").performClick().assertIsSelected()
        button("To").assert(state("No end"))
        row("OK").performClick()
        assertEquals(ModifiedRange(from = LocalDate.of(2026, 1, 1)), modified(filters))
    }

    @Test
    fun theShortcutTappedIsTheOneNamedWhenAnotherGivesTheSameDay() {
        showRecent("a.md", today = LocalDate.of(2026, 1, 8))
        openList()
        button("Modified").performClick()
        row("This year").performClick().assertIsSelected()
        row("Last 7 days").assertIsNotSelected()
        row("OK").performClick()
        button("Modified").assert(state("This year"))
    }

    @Test
    fun aDayFromTheCalendarFillsTheFieldChosen() {
        val filters = showRecent("a.md")
        openList()
        button("Modified").performClick()
        button("To").performClick()
        day("December 15, 2026").assertIsNotEnabled() // before From
        day("December 24, 2026").assertIsNotEnabled() // after today
        day("December 20, 2026").performClick()
        button("To").assert(state("Dec 20, 2026"))

        button("From").performClick()
        day("December 21, 2026").assertIsNotEnabled() // after To
        day("December 2, 2026").performClick()
        row("OK").performClick()
        assertEquals(ModifiedRange(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 20)), modified(filters))
    }

    @Test
    fun aDayPickedMovesOnToTheOtherField() {
        val filters = showRecent("a.md")
        openList()
        button("Modified").performClick()
        button("From").assertIsSelected()
        day("December 10, 2026").performClick()
        button("From").assert(state("Dec 10, 2026")).assertIsNotSelected()
        button("To").assertIsSelected()
        day("December 12, 2026").performClick()
        button("To").assert(state("Dec 12, 2026")).assertIsNotSelected()
        button("From").assertIsSelected()
        row("OK").performClick()
        assertEquals(ModifiedRange(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 12)), modified(filters))
    }

    @Test
    fun theDayAlreadyChosenMovesOnTooWhenTapped() {
        showRecent("a.md")
        openList()
        button("Modified").performClick()
        day("December 16, 2026").performClick()
        button("From").assert(state("Dec 16, 2026"))
        button("To").assert(state("No end")).assertIsSelected()
    }

    @Test
    fun theLastDayIsPickedFromTheMonthOfTheFirst() {
        showRecent("a.md")
        openList()
        button("Modified").performClick()
        button("Change to previous month").performClick()
        day("November 5, 2026").performClick()
        button("To").assertIsSelected()
        day("November 9, 2026").performClick()
        button("To").assert(state("Nov 9, 2026"))
    }

    @Test
    fun aDateIsRemovedByItsX() {
        val filters = showRecent("a.md")
        openList()
        button("Modified").performClick()
        button("Remove date").performClick()
        button("From").assert(state("No start"))
        row("OK").performClick()
        assertEquals(ModifiedRange(), modified(filters))
    }

    // ---- Back -----------------------------------------------------------------------------------

    @Test
    fun backClosesTheListThenTheSearchThenLeaves() {
        val filters = showRecent("agenda.md", "trip.md")
        openList()
        field().performTextInput("trip")
        back()
        button("Close filters").assertDoesNotExist()
        row("agenda.md").assertDoesNotExist()
        back()
        row("agenda.md").assertExists()
        assertEquals("", filters.filters[FilterTab.RECENT]?.text)
        assertTrue(calls.isEmpty())
        back()
        assertEquals(listOf("back"), calls)
    }

    @Test
    fun backLeavesTheSearchWhileSomethingOverTheDocumentTakesIt() {
        val filters = showRecent("agenda.md", "trip.md")
        field().performTextInput("trip")
        filters.backIsTaken = true
        compose.waitForIdle()
        back()
        assertEquals(listOf("back"), calls)
        assertEquals("trip", filters.filters[FilterTab.RECENT]?.text)
        filters.backIsTaken = false
        compose.waitForIdle()
        back()
        assertEquals("", filters.filters[FilterTab.RECENT]?.text)
    }

    // ---- a file opened beside the panel ---------------------------------------------------------

    @Test
    fun aFileOpenedClosesTheListAndEndsTheTypingButKeepsTheSearch() {
        val filters = showRecent("agenda.md", "trip.md")
        openList()
        field().performTextInput("trip")
        filters.openFile = uri("trip.md")
        button("Close filters").assertDoesNotExist()
        field().assertIsNotFocused()
        row("agenda.md").assertDoesNotExist()

        field().performClick()
        filters.openFile = null // closed again
        field().assertIsFocused()
        filters.openFile = uri("agenda.md")
        field().assertIsNotFocused()
    }

    // ---- the lists ------------------------------------------------------------------------------

    @Test
    fun theRowsStayUntilTheNewResultIsThere() {
        val filters = showRecent("agenda.md", "trip.md")
        filters.filters[FilterTab.RECENT] = FileFilter(text = "trip")
        compose.waitForIdle()
        filters.pending = true
        filters.filters[FilterTab.RECENT] = FileFilter(text = "none")
        row("trip.md").assertExists()
        row("No matching files").assertDoesNotExist()
        filters.pending = false
        row("trip.md").assertDoesNotExist()
        row("No matching files").assertIsDisplayed()
    }

    @Test
    fun aFavoritesListWithNothingFromAVaultSaysSoAndClears() {
        val state = FilePanelState(favoriteRows = favorites("a.md"), folderRows = vaults)
        val filters = TestFilters(mapOf(FilterTab.FAVORITES to files("a.md")))
        filters.filters[FilterTab.FAVORITES] = FileFilter(vault = VaultFilter.In("$work"))
        show(FilePanelTab.FAVORITES, state, filters)
        row("No favorites in Work").assertIsDisplayed()
        row("Star a file to keep it here.").assertDoesNotExist()
        row("Clear filters").performClick()
        row("a.md").assertIsDisplayed()
    }

    @Test
    fun filteringEverythingAwayLeavesARemovalToItsUndo() {
        val filters = showRecent("agenda.md", "trip.md")
        row("trip.md").performTouchInput { longClick() }
        row("Remove from Recent").performClick()
        row("trip.md").assertDoesNotExist()

        filters.filters[FilterTab.RECENT] = FileFilter(text = "none")
        row("No matching files").assertIsDisplayed()
        filters.filters[FilterTab.RECENT] = FileFilter(text = "agenda")
        assertTrue("not removed for good: $calls", calls.isEmpty())
        row("Undo").performClick()
        filters.filters[FilterTab.RECENT] = FileFilter()
        row("trip.md").assertExists()
        assertTrue("$calls", calls.isEmpty())
    }

    @Test
    fun aFavoriteSaysWhenItWasOpenedAlsoWhileRecentHidesIt() {
        val filters = TestFilters(mapOf(FilterTab.FAVORITES to files("a.md"), FilterTab.RECENT to files("a.md")))
        filters.filters[FilterTab.RECENT] = FileFilter(text = "none")
        show(FilePanelTab.FAVORITES, FilePanelState(recent("a.md"), favoriteRows = favorites("a.md")), filters)
        row("Opened 1 hr. ago").assertExists()
    }

    @Test
    fun allFilesOfAnnotationsAreThoseShown() {
        val names = arrayOf("agenda.md", "trip.md", "trip-2.md")
        val filters = TestFilters(mapOf(FilterTab.ANNOTATIONS to files(*names)))
        filters.filters[FilterTab.ANNOTATIONS] = FileFilter(text = "trip")
        show(FilePanelTab.ANNOTATIONS, FilePanelState(), filters, documents = names.toList())
        row("agenda.md").assertDoesNotExist()
        button("Discard annotations: All files").performClick()
        assertEquals(setOf("discard [trip.md, trip-2.md]"), calls.toSet())
    }

    @Test
    fun annotationsFilteredAwayAreNotTheEmptyTab() {
        val filters = TestFilters(mapOf(FilterTab.ANNOTATIONS to files("a.md")))
        filters.filters[FilterTab.ANNOTATIONS] = FileFilter(text = "none")
        show(FilePanelTab.ANNOTATIONS, FilePanelState(), filters, documents = listOf("a.md"))
        row("No matching files").assertIsDisplayed()
        row("No annotations").assertDoesNotExist()
    }

    private fun many() = Array(40) { "note%02d.md".format(it) }

    private fun list() = compose.onNode(hasScrollToIndexAction() and hasVerticalScroll())

    @Test
    fun aFilterTakenOffAtTheTopStaysAtTheTop() {
        val filters = showRecent(*many())
        filters.filters[FilterTab.RECENT] = FileFilter(text = "note3")
        row("note30.md").assertIsDisplayed()
        filters.filters[FilterTab.RECENT] = FileFilter()
        row("note00.md").assertIsDisplayed()
    }

    @Test
    fun anotherFilterKeepsTheRowOnScreen() {
        val filters = showRecent(*many())
        list().performScrollToIndex(20)
        filters.filters[FilterTab.RECENT] = FileFilter(starred = Toggle.NOT)
        row("note20.md").assertIsDisplayed()
        row("note00.md").assertDoesNotExist()
    }

    @Test
    fun aNewSortOrSearchScrollsToTheTop() {
        val filters = showRecent(*many())
        list().performScrollToIndex(20)
        filters.sorts[FilterTab.RECENT] = FileSort(SortBy.NAME, descending = true)
        row("note39.md").assertIsDisplayed()

        list().performScrollToIndex(20)
        filters.filters[FilterTab.RECENT] = FileFilter(text = "note")
        row("note39.md").assertIsDisplayed()
    }

    // ---- a vault --------------------------------------------------------------------------------

    private fun showVault(): TestFilters {
        val place = PanelFolderPlace(work)
        val level = listOf(
            PanelFolderRow.Folder("deep", "Finance", noteCount = 1, marked = false),
            PanelFolderRow.Note("agenda", "agenda.md", uri("agenda.md"), now - HOUR, marked = false),
        )
        val rows = listOf(
            FilterRow("agenda", "agenda.md", lastModified = now - HOUR),
            FilterRow("budget", "budget.md", listOf("Finance", "2026"), now - 2 * HOUR),
        )
        val filters = TestFilters(mapOf(FilterTab.VAULTS to rows), place)
        val state = FilePanelState(
            folderRows = vaults,
            openFolder = PanelFolderUi.Shown(listOf("Work"), emptyList(), level),
            openFolderWritable = true,
        )
        show(FilePanelTab.MY_FOLDERS, state, filters)
        return filters
    }

    @Test
    fun aVaultShowsItsFoldersUntilItIsFilteredThenFlatRowsWithTheirPath() {
        val filters = showVault()
        row("Finance").assertExists()
        field().performTextInput("budget")
        row("Finance").assertDoesNotExist()
        row("agenda.md").assertDoesNotExist()
        row("Finance › 2026 · edited 2 hr. ago").assertExists()
        row("budget.md").performClick()
        assertEquals(listOf("open $work/budget"), calls)

        filters.filters[FilterTab.VAULTS] = FileFilter(text = "none")
        row("No matching files").assertIsDisplayed()
        row("Clear filters").performClick()
        row("Finance").assertExists()
    }

    @Test
    fun aSortOnlyKeepsTheFoldersOfAVault() {
        showVault()
        openList()
        button("Sort by name").performClick()
        row("Finance").assertExists()
        row("agenda.md").assertExists()
        row("budget.md").assertDoesNotExist()
        button("Vault").assertIsNotEnabled()
        button("Updated").assertIsEnabled()
        button("Can't open").assertIsNotEnabled()
    }

    @Test
    fun theNameKeepsItsWholeTextWhileMarked() {
        val filters = showRecent("trip.md")
        filters.filters[FilterTab.RECENT] = FileFilter(text = "ri")
        row("trip.md").assertExists()
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val KEYBOARD = 900
        val TOGGLES =
            listOf("Can't open", "Updated", "New", "Annotated", "Starred", "Not started", "Started", "Done")
        val ROLES = setOf(Role.Button, Role.Checkbox, Role.DropdownList)
        val ANNOTATION = Annotation("1", TextPoint(0, 0), TextPoint(0, 1), "a", "note")
    }
}
