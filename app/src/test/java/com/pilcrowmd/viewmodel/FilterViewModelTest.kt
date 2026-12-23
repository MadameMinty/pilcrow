// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModelStore
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileMark
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.ModifiedRange
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.Toggle
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.domain.folders.FolderEntry
import com.pilcrowmd.domain.folders.Mark
import com.pilcrowmd.domain.folders.NoteEntry
import com.pilcrowmd.domain.folders.NoteMark
import com.pilcrowmd.domain.folders.SeenRecord
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.repository.FileCheck
import com.pilcrowmd.repository.NoteFolderContext
import com.pilcrowmd.repository.NotesFolder
import com.pilcrowmd.repository.VaultMembership
import com.pilcrowmd.storage.CachedAliases
import com.pilcrowmd.storage.FileAliases
import com.pilcrowmd.storage.NoteMarksStore
import com.pilcrowmd.storage.PanelSortStore
import com.pilcrowmd.storage.ReadingStatuses
import com.pilcrowmd.storage.fileKey
import com.pilcrowmd.testing.MainDispatcherSuite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

/** F63, F64: each tab's filter, sort and result, from the panel's lists and the app's stores. */
// Dispatchers.setMain: its own JVM, away from the Compose tests (the split rule in app/build.gradle.kts).
@Category(MainDispatcherSuite::class)
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FilterViewModelTest {

    private val storage = "com.android.externalstorage.documents"
    private val notes: Uri = DocumentsContract.buildTreeDocumentUri(storage, "primary:Notes")
    private val drive: Uri = DocumentsContract.buildTreeDocumentUri("cloud", "root")

    private fun file(name: String, authority: String = storage): Uri =
        DocumentsContract.buildDocumentUri(authority, if (authority == storage) "primary:$name" else name)

    private val agenda = file("Notes/agenda.md")
    private val trip = file("Notes/trip.md")
    private val loose = file("loose.md")

    private class MemorySorts(var kept: Map<FilterTab, FileSort> = emptyMap()) : PanelSortStore {
        override suspend fun sorts() = kept
        override suspend fun setSort(tab: FilterTab, sort: FileSort?) {
            kept = if (sort == null) kept - tab else kept + (tab to sort)
        }
    }

    private object NoMarks : NoteMarksStore {
        override suspend fun get(treeUri: Uri): Map<String, SeenRecord>? = null
        override suspend fun put(treeUri: Uri, records: Map<String, SeenRecord>) = Unit
        override suspend fun drop(treeUri: Uri) = Unit
    }

    private val main = StandardTestDispatcher()
    private val vmStore = ViewModelStore()
    private val sorts = MemorySorts()
    private val vaults = MutableStateFlow(listOf(notes, drive).map { NotesFolder(it, "$it", null, available = true) })
    private val readings = MutableStateFlow(ReadingStatuses())
    private var aliases: Map<Uri, Set<String>> = emptyMap()
    private var folderFor: suspend (Uri) -> NoteFolderContext? = { null }
    private var zone: ZoneId = ZoneId.of("UTC")

    private fun vm(): FilterViewModel {
        val cached = CachedAliases(FileAliases { aliases[it].orEmpty() })
        return FilterViewModel(
            FilterSources(
                vaults,
                readings,
                cached,
                VaultMembership(cached, NoMarks, { folderFor(it) }, main),
                DocumentsContract::buildDocumentUriUsingTree,
            ),
            sorts,
            { zone },
            main,
            main,
        ).also { vmStore.put("vm-${vmStore.keys().size}", it) }
    }

    @Before fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() {
        vmStore.clear()
        Dispatchers.resetMain()
    }

    private fun nameOf(uri: Uri) = uri.lastPathSegment!!.substringAfterLast('/').substringAfter(':')

    private fun recent(uri: Uri, available: Boolean = true) = PanelRecentRow(uri, nameOf(uri), null, 1L, available)

    private fun favorite(uri: Uri) = PanelFavoriteRow(uri, nameOf(uri), null, 1L, null, true, missing = false)

    private fun FilterViewModel.result(tab: FilterTab) = tab(tab).value.result

    private fun FilterViewModel.names(tab: FilterTab) = result(tab)?.rows?.map { it.row.name }

    private fun test(block: suspend TestScope.() -> Unit) = runTest(main, testBody = block)

    @Test
    fun theVaultsThatHoldAFavoriteAreFoundWhileAskedFor() = test {
        val vm = vm()
        vm.onFiles(PanelFiles(favorites = listOf(favorite(agenda), favorite(loose))))
        advanceUntilIdle()
        assertEquals("looked up for nobody", emptySet<String>(), vm.vaultsWithFavorites.value)

        val asking = launch { vm.vaultsWithFavorites.collect {} }
        advanceUntilIdle()
        assertEquals(setOf("$notes"), vm.vaultsWithFavorites.value)

        vm.onFiles(PanelFiles(favorites = listOf(favorite(loose))))
        advanceUntilIdle()
        assertEquals(emptySet<String>(), vm.vaultsWithFavorites.value)
        asking.cancel()
    }

    @Test
    fun aTabWithoutFiltersShowsEverythingInItsOwnOrder() = test {
        val vm = vm()
        advanceUntilIdle()
        assertNull("nothing before the panel hands in its lists", vm.result(FilterTab.RECENT))

        vm.onFiles(PanelFiles(recent = listOf(recent(trip), recent(agenda))))
        advanceUntilIdle()

        assertEquals(listOf("trip.md", "agenda.md"), vm.names(FilterTab.RECENT))
        assertEquals(2, vm.result(FilterTab.RECENT)?.total)
        assertEquals(emptyList<String>(), vm.names(FilterTab.FAVORITES))
    }

    @Test
    fun aResultIsNeverShownForAnotherFilterOrSort() = test {
        val vm = vm()
        vm.onFiles(PanelFiles(recent = listOf(recent(trip), recent(agenda))))
        advanceUntilIdle()

        val shown = mutableListOf<TabFilterUi>()
        val watching = launch { vm.tab(FilterTab.RECENT).collect { shown += it } }
        testScheduler.runCurrent()
        for (text in listOf("t", "tr", "tri")) {
            vm.update(FilterTab.RECENT) { it.copy(text = text) }
            testScheduler.runCurrent()
        }
        vm.tapSort(FilterTab.RECENT, SortBy.NAME)
        advanceUntilIdle()
        watching.cancel()
        assertEquals(listOf("", "t", "tr", "tri"), shown.map { it.filter.text }.distinct())
        for (ui in shown) {
            ui.result?.let { assertEquals(ui.filter to ui.sort, it.filter to it.sort) }
        }

        assertEquals(listOf("trip.md"), vm.names(FilterTab.RECENT))
        assertEquals(0..2, vm.result(FilterTab.RECENT)?.rows?.single()?.match)
        assertEquals(2, vm.result(FilterTab.RECENT)?.total)
        assertEquals("other tabs keep their own", FileFilter(), vm.tab(FilterTab.FAVORITES).value.filter)
    }

    @Test
    fun aSlowVaultLookUpShowsNoResultUntilItAnswersAndANewerFilterDropsIt() = test {
        val answer = CompletableDeferred<NoteFolderContext?>()
        folderFor = { answer.await() }
        val inDrive = file("plan.md", "cloud")
        val vm = vm()
        vm.onFiles(PanelFiles(recent = listOf(recent(inDrive), recent(agenda))))
        vm.update(FilterTab.RECENT) { it.copy(vault = VaultFilter.In("$drive")) }
        advanceUntilIdle()
        assertEquals(VaultFilter.In("$drive"), vm.tab(FilterTab.RECENT).value.filter.vault)
        assertNull(vm.result(FilterTab.RECENT))

        vm.clear(FilterTab.RECENT)
        advanceUntilIdle()
        assertEquals(listOf("plan.md", "agenda.md"), vm.names(FilterTab.RECENT))

        vm.update(FilterTab.RECENT) { it.copy(vault = VaultFilter.In("$drive")) }
        answer.complete(NoteFolderContext(drive, "root", listOf("root")))
        advanceUntilIdle()
        assertEquals(listOf("plan.md"), vm.names(FilterTab.RECENT))
    }

    @Test
    fun aVaultFilterCountsAFavoriteStarredFromThePicker() = test {
        val media = file("document:112", "com.android.providers.media.documents")
        aliases = mapOf(media to setOf(fileKey(agenda)))
        val vm = vm()
        vm.onFiles(PanelFiles(favorites = listOf(favorite(media), favorite(loose), favorite(trip))))
        vm.update(FilterTab.FAVORITES) { it.copy(vault = VaultFilter.In("$notes")) }
        advanceUntilIdle()
        assertEquals(listOf("$media", "$trip"), vm.result(FilterTab.FAVORITES)?.rows?.map { it.row.id })

        vm.update(FilterTab.FAVORITES) { it.copy(vault = VaultFilter.NotInVault) }
        advanceUntilIdle()
        assertEquals(listOf("loose.md"), vm.names(FilterTab.FAVORITES))
    }

    @Test
    fun aRemovedVaultDoesNotStayPicked() = test {
        val vm = vm()
        vm.update(FilterTab.RECENT) { it.copy(vault = VaultFilter.In("$notes"), text = "a") }
        vm.update(FilterTab.FAVORITES) { it.copy(vault = VaultFilter.In("$drive")) }
        advanceUntilIdle()
        vaults.value = vaults.value.filter { it.treeUri == drive }
        advanceUntilIdle()
        assertEquals(FileFilter(text = "a"), vm.tab(FilterTab.RECENT).value.filter)
        assertEquals(VaultFilter.In("$drive"), vm.tab(FilterTab.FAVORITES).value.filter.vault)
    }

    @Test
    fun starredAnnotatedAndReadingAreMatchedByFile() = test {
        val media = file("document:112", "com.android.providers.media.documents")
        aliases = mapOf(media to setOf(fileKey(agenda)))
        readings.value = ReadingStatuses(mapOf(fileKey(trip) to ReadingStatus.DONE))
        val vm = vm()
        vm.onFiles(
            PanelFiles(
                recent = listOf(recent(agenda), recent(trip), recent(loose)),
                favorites = listOf(favorite(media)),
                annotations = listOf(
                    DocumentAnnotations(
                        "${DocumentsContract.buildDocumentUriUsingTree(notes, "primary:Notes/trip.md")}",
                        "trip.md",
                        emptyList(),
                    ),
                ),
            ),
        )
        suspend fun by(filter: FileFilter): List<String>? {
            vm.update(FilterTab.RECENT) { filter }
            advanceUntilIdle()
            return vm.names(FilterTab.RECENT)
        }
        assertEquals(listOf("agenda.md"), by(FileFilter(starred = Toggle.ONLY)))
        assertEquals(listOf("trip.md"), by(FileFilter(annotated = Toggle.ONLY)))
        assertEquals(listOf("trip.md"), by(FileFilter(reading = ReadingStatus.DONE)))
        assertEquals(listOf("loose.md"), by(FileFilter(starred = Toggle.NOT, annotated = Toggle.NOT)))

        by(FileFilter(reading = ReadingStatus.DONE))
        readings.value = ReadingStatuses(mapOf(fileKey(loose) to ReadingStatus.DONE))
        advanceUntilIdle()
        assertEquals("follows the store", listOf("loose.md"), vm.names(FilterTab.RECENT))
    }

    @Test
    fun anAliasThatComesWithAGrantIsTakenInOnRefresh() = test {
        val media = file("document:112", "com.android.providers.media.documents")
        val vm = vm()
        vm.onFiles(PanelFiles(recent = listOf(recent(agenda)), favorites = listOf(favorite(media))))
        vm.update(FilterTab.RECENT) { it.copy(starred = Toggle.ONLY) }
        vm.update(FilterTab.FAVORITES) { it.copy(vault = VaultFilter.In("$notes")) }
        advanceUntilIdle()
        assertEquals(emptyList<String>(), vm.names(FilterTab.RECENT))
        assertEquals(0, vm.result(FilterTab.FAVORITES)?.rows?.size)

        aliases = mapOf(media to setOf(fileKey(agenda)))
        vm.refresh()
        advanceUntilIdle()
        assertEquals(listOf("agenda.md"), vm.names(FilterTab.RECENT))
        assertEquals(1, vm.result(FilterTab.FAVORITES)?.rows?.size)
    }

    @Test
    fun daysAreThoseOfThePhonesZone() = test {
        zone = ZoneId.of("Asia/Tokyo")
        val day = LocalDate.of(2026, 12, 16)
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val vm = vm()
        vm.onFiles(
            PanelFiles(
                recent = listOf(recent(agenda), recent(trip), recent(loose)),
                checks = mapOf(agenda to FileCheck.Present(start), trip to FileCheck.Present(start - 1)),
            ),
        )
        vm.update(FilterTab.RECENT) { it.copy(modified = ModifiedRange(from = day)) }
        advanceUntilIdle()
        assertEquals(listOf("agenda.md"), vm.names(FilterTab.RECENT))
    }

    @Test
    fun aSortIsRememberedAndAFilterIsNot() = test {
        val vm = vm()
        vm.tapSort(FilterTab.RECENT, SortBy.NAME)
        assertNull("the stored sorts are not read yet", vm.tab(FilterTab.RECENT).value.sort)
        advanceUntilIdle()
        vm.onFiles(PanelFiles(recent = listOf(recent(trip), recent(agenda))))
        vm.update(FilterTab.RECENT) { it.copy(text = "a") }
        vm.tapSort(FilterTab.RECENT, SortBy.NAME)
        vm.tapSort(FilterTab.RECENT, SortBy.NAME)
        vm.clear(FilterTab.RECENT)
        vm.update(FilterTab.RECENT) { it.copy(text = ".") }
        vm.tapSort(FilterTab.ANNOTATIONS, SortBy.MODIFIED)
        advanceUntilIdle()
        val down = FileSort(SortBy.NAME, descending = true)
        assertEquals(mapOf(FilterTab.RECENT to down), sorts.kept)

        val next = vm()
        next.onFiles(PanelFiles(recent = listOf(recent(agenda), recent(trip))))
        advanceUntilIdle()
        assertEquals(FileFilter(), next.tab(FilterTab.RECENT).value.filter)
        assertEquals(down, next.tab(FilterTab.RECENT).value.sort)
        assertEquals(listOf("trip.md", "agenda.md"), next.names(FilterTab.RECENT))

        next.tapSort(FilterTab.RECENT, SortBy.NAME)
        advanceUntilIdle()
        assertEquals(emptyMap<FilterTab, FileSort>(), sorts.kept)
        assertEquals(listOf("agenda.md", "trip.md"), next.names(FilterTab.RECENT))
    }

    @Test
    fun aTabIgnoresFiltersItHasNoControlFor() = test {
        val vm = vm()
        vm.update(FilterTab.FAVORITES) { it.copy(starred = Toggle.NOT, mark = FileMark.NEW) }
        vm.update(FilterTab.VAULTS) { it.copy(vault = VaultFilter.NotInVault, mark = FileMark.CANT_OPEN) }
        advanceUntilIdle()
        assertEquals(FileFilter(), vm.tab(FilterTab.FAVORITES).value.filter)
        assertEquals(FileFilter(), vm.tab(FilterTab.VAULTS).value.filter)
    }

    private fun note(name: String) = NoteEntry("primary:Notes/$name", name, lastModified = 1L, size = null)

    private val work = FolderEntry("work", "Work", emptyList(), listOf(note("plan.md"), note("b.md")))
    private val root = FolderEntry("primary:Notes", "Notes", listOf(work), listOf(note("agenda.md")))

    @Test
    fun aVaultIsFilteredFromTheFolderShownDown() = test {
        val vm = vm()
        val top = PanelFolderPlace(notes)
        vm.onFiles(PanelFiles(favorites = listOf(favorite(agenda))))
        vm.onVault(OpenVault(top))
        advanceUntilIdle()
        assertNull("not listed yet", vm.result(FilterTab.VAULTS))

        vm.onVault(OpenVault(top, root, mapOf("primary:Notes/plan.md" to NoteMark(Mark.NEW, 1L))))
        advanceUntilIdle()
        assertEquals(listOf("agenda.md", "b.md", "plan.md"), vm.names(FilterTab.VAULTS))

        vm.update(FilterTab.VAULTS) { it.copy(mark = FileMark.NEW) }
        advanceUntilIdle()
        assertEquals(listOf("plan.md"), vm.names(FilterTab.VAULTS))
        val plan = "primary:Notes/plan.md"
        val row = PanelFolderRow.Note(
            plan,
            "plan.md",
            DocumentsContract.buildDocumentUriUsingTree(notes, plan),
            lastModified = 1L,
            marked = true,
        )
        assertEquals(listOf(row), vm.result(FilterTab.VAULTS)?.notes)
        vm.onVault(OpenVault(top, root))
        advanceUntilIdle()
        assertEquals("the mark went", emptyList<String>(), vm.names(FilterTab.VAULTS))

        vm.update(FilterTab.VAULTS) { FileFilter(starred = Toggle.NOT) }
        val below = PanelFolderPlace(notes, listOf("work"))
        advanceUntilIdle()
        assertEquals(3, vm.result(FilterTab.VAULTS)?.total)
        vm.onVault(OpenVault(below, root))
        testScheduler.runCurrent()
        vm.result(FilterTab.VAULTS)?.let { assertEquals(below, it.place) }
        advanceUntilIdle()
        val result = vm.result(FilterTab.VAULTS)
        assertEquals(2, result?.total)
        assertEquals(listOf(emptyList<String>(), emptyList()), result?.rows?.map { it.row.folders })
    }

    @Test
    fun anotherVaultStartsWithoutFiltersAndTheSameOneKeepsThem() = test {
        val vm = vm()
        vm.onVault(OpenVault(PanelFolderPlace(notes), root))
        vm.update(FilterTab.VAULTS) { it.copy(text = "plan") }
        vm.onVault(OpenVault(PanelFolderPlace(notes, listOf("work")), root))
        vm.onVault(null)
        vm.onVault(OpenVault(PanelFolderPlace(notes), root))
        advanceUntilIdle()
        assertEquals("plan", vm.filterOf(FilterTab.VAULTS).value.text)

        vm.onVault(OpenVault(PanelFolderPlace(drive)))
        advanceUntilIdle()
        assertEquals(FileFilter(), vm.tab(FilterTab.VAULTS).value.filter)
    }
}
