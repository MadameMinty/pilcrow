// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterNames
import com.pilcrowmd.domain.filter.FilterRow
import com.pilcrowmd.domain.filter.FilteredRow
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.ordered
import com.pilcrowmd.domain.folders.FolderEntry
import com.pilcrowmd.domain.folders.NoteMark
import com.pilcrowmd.domain.folders.placedNotes
import com.pilcrowmd.repository.FileCheck

/** The unfiltered lists of the panel's tabs outside the vaults. [checks] gives Recent rows their dates. */
data class PanelFiles(
    val recent: List<PanelRecentRow> = emptyList(),
    val checks: Map<Uri, FileCheck> = emptyMap(),
    val favorites: List<PanelFavoriteRow> = emptyList(),
    val annotations: List<DocumentAnnotations> = emptyList(),
)

/** The vault the panel is in, at [place]. [root] is null until it is listed, or when it cannot be. */
data class OpenVault(
    val place: PanelFolderPlace,
    val root: FolderEntry? = null,
    val marks: Map<String, NoteMark> = emptyMap(),
)

/** The vault at [place] with what [state] lists of it; null for no place. */
fun openVaultOf(place: PanelFolderPlace?, state: NotesFoldersUiState): OpenVault? {
    if (place == null) return null
    val ticked = state.folders.firstOrNull { it.selected }?.treeUri
    val listing = (state.listing as? ListingUi.Loaded)?.takeIf { ticked == place.treeUri } ?: return OpenVault(place)
    return OpenVault(place, listing.root, listing.marks)
}

/** A level of a vault by [sort], folders first. Folders have no date, so only Name orders them. */
fun List<PanelFolderRow>.sortedLevel(sort: FileSort?): List<PanelFolderRow> {
    val byName = sort?.takeIf { it.by == SortBy.NAME }
    return filterIsInstance<PanelFolderRow.Folder>().ordered(byName, { it.name }, { null }) +
        filterIsInstance<PanelFolderRow.Note>().ordered(sort, { it.name }, { it.lastModified })
}

/** One tab's files in its own order: each row, and its URI at the same index. A vault's have a [place]. */
internal class TabFiles(
    val rows: List<FilterRow>,
    val uris: List<Uri>,
    val place: PanelFolderPlace? = null,
    val marks: Map<String, NoteMark> = emptyMap(),
    val names: FilterNames = FilterNames(rows),
) {
    val total: Int by lazy { rows.distinctBy { it.id }.size }
    private val uriOf: Map<String, Uri> by lazy { rows.map { it.id }.zip(uris).toMap() }

    /** [found], some of a vault's files, as its rows; none outside a vault. */
    fun notesOf(found: List<FilteredRow>): List<PanelFolderRow.Note> =
        if (place == null) emptyList() else found.map { (row, _) -> row.asNote(uriOf.getValue(row.id)) }

    fun marked(marks: Map<String, NoteMark>) = TabFiles(rows, uris, place, marks, names)
}

/** The file as a row of its vault. */
internal fun FilterRow.asNote(uri: Uri) = PanelFolderRow.Note(id, name, uri, lastModified, marked = mark != null)

internal fun PanelFiles.recentFiles() = TabFiles(
    recent.map {
        val date = (checks[it.uri] as? FileCheck.Present)?.lastModified
        FilterRow(it.uri.toString(), it.name, listOfNotNull(it.folder), date, cantOpen = !it.available || it.missing)
    },
    recent.map { it.uri },
)

internal fun PanelFiles.favoriteFiles() = TabFiles(
    favorites.map {
        val cantOpen = !it.available || it.missing
        FilterRow(it.uri.toString(), it.name, listOfNotNull(it.folder), it.lastModified, cantOpen)
    },
    favorites.map { it.uri },
)

internal fun PanelFiles.annotatedFiles() = TabFiles(
    annotations.map { FilterRow(it.uri, it.name) },
    annotations.map { Uri.parse(it.uri) },
)

/**
 * Every note at [place] in the vault [root] and below it, with folder paths from there. A place that is
 * gone counts as the deepest folder on its path that still exists.
 */
internal fun vaultFiles(root: FolderEntry, place: PanelFolderPlace, noteUri: (Uri, String) -> Uri): TabFiles {
    var folder = root
    for (id in place.path) folder = folder.folders.firstOrNull { it.documentId == id } ?: break
    val notes = folder.placedNotes()
    return TabFiles(
        notes.map { (note, folders) -> FilterRow(note.documentId, note.name, folders, note.lastModified) },
        notes.map { noteUri(place.treeUri, it.note.documentId) },
        place,
    )
}
