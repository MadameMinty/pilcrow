// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.folders.FolderEntry
import com.pilcrowmd.domain.folders.Mark
import com.pilcrowmd.domain.folders.NoteEntry
import com.pilcrowmd.domain.folders.NoteMark
import com.pilcrowmd.repository.FileCheck
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** F63, F64: the panel's lists as the rows the filters work on. */
@RunWith(RobolectricTestRunner::class)
class PanelFilesTest {

    private val a = Uri.parse("content://p/a")
    private val b = Uri.parse("content://p/b")
    private val vault = Uri.parse("content://p/tree/V")

    private fun note(id: String) = NoteEntry(id, "$id.md", lastModified = 5L, size = null)

    private val deep = FolderEntry("deep", "Deep", emptyList(), listOf(note("d")))
    private val sub = FolderEntry("sub", "Sub", listOf(deep), listOf(note("s"), note("twice")))
    private val other = FolderEntry("other", "Other", emptyList(), listOf(note("twice")))
    private val root = FolderEntry("root", "Vault", listOf(other, sub), listOf(note("top")))

    private fun at(vararg path: String) =
        vaultFiles(root, PanelFolderPlace(vault, path.toList())) { tree, id -> Uri.parse("$tree/document/$id") }

    @Test
    fun aVaultIsFlatByNameWithFolderPathsAndEachFileCountsOnce() {
        val files = at()
        assertEquals(listOf("d", "s", "top", "twice", "twice"), files.rows.map { it.id })
        assertEquals(
            listOf(listOf("Sub", "Deep"), listOf("Sub"), emptyList(), listOf("Other"), listOf("Sub")),
            files.rows.map { it.folders },
        )
        assertEquals(4, files.total)
        assertEquals(Uri.parse("$vault/document/d"), files.uris.first())
        assertEquals(5L, files.rows.first().lastModified)
    }

    @Test
    fun aSubfolderHoldsOnlyWhatIsBelowItAndPathsStartThere() {
        val files = at("sub")
        assertEquals(listOf("d", "s", "twice"), files.rows.map { it.id })
        assertEquals(listOf("Deep"), files.rows.first().folders)
        assertEquals("a folder gone meanwhile", files.rows, at("sub", "gone").rows)
    }

    @Test
    fun recentRowsTakeTheirDateFromTheFileCheck() {
        val recent = listOf(
            PanelRecentRow(a, "a.md", "Work", 1L, available = true),
            PanelRecentRow(b, "b.md", null, 1L, available = false),
            PanelRecentRow(vault, "c.md", null, 1L, available = true, missing = true),
        )
        val checks = mapOf(a to FileCheck.Present(7L), b to FileCheck.Unknown)
        val rows = PanelFiles(recent = recent, checks = checks).recentFiles().rows
        assertEquals(listOf(7L, null, null), rows.map { it.lastModified })
        assertEquals(listOf(false, true, true), rows.map { it.cantOpen })
        assertEquals(listOf(listOf("Work"), emptyList(), emptyList()), rows.map { it.folders })
    }

    @Test
    fun favoritesAndAnnotationsKeepTheirOrder() {
        val files = PanelFiles(
            favorites = listOf(
                PanelFavoriteRow(b, "b.md", null, 2L, lastModified = 3L, available = true, missing = false),
                PanelFavoriteRow(a, "a.md", null, 1L, lastModified = null, available = false, missing = false),
            ),
            annotations = listOf(DocumentAnnotations("$b", "b.md", emptyList())),
        )
        assertEquals(listOf("$b", "$a"), files.favoriteFiles().rows.map { it.id })
        assertEquals(listOf(3L, null), files.favoriteFiles().rows.map { it.lastModified })
        assertEquals(listOf(false, true), files.favoriteFiles().rows.map { it.cantOpen })
        assertEquals(listOf(b), files.annotatedFiles().uris)
    }

    @Test
    fun aLevelIsSortedWithItsFoldersFirst() {
        fun folder(name: String) = PanelFolderRow.Folder(name, name, 1, marked = false)
        fun note(name: String, date: Long?) = PanelFolderRow.Note(name, name, a, date, marked = false)
        val level = listOf(folder("A"), folder("B"), note("a", 1), note("b", null), note("c", 2))
        fun names(sort: FileSort?) = level.sortedLevel(sort).map { it.name }

        assertEquals(listOf("A", "B", "a", "b", "c"), names(null))
        assertEquals(listOf("B", "A", "c", "b", "a"), names(FileSort(SortBy.NAME, descending = true)))
        assertEquals(listOf("A", "B", "c", "a", "b"), names(FileSort(SortBy.MODIFIED)))
    }

    @Test
    fun theOpenVaultHasNotesOnlyWhenTheListingIsItsOwn() {
        val place = PanelFolderPlace(vault, listOf("sub"))
        val marks = mapOf("s" to NoteMark(Mark.NEW, 1L))
        fun state(ticked: Uri, listing: ListingUi) = NotesFoldersUiState(
            listOf(FolderRowUi(ticked, "V", null, available = true, selected = true)),
            listing,
            message = null,
        )
        val loaded = ListingUi.Loaded(root, emptySet(), marks)
        assertEquals(OpenVault(place, root, marks), openVaultOf(place, state(vault, loaded)))
        assertEquals(OpenVault(place), openVaultOf(place, state(a, loaded)))
        assertEquals(OpenVault(place), openVaultOf(place, state(vault, ListingUi.Loading)))
        assertEquals(null, openVaultOf(null, state(vault, loaded)))
    }
}
