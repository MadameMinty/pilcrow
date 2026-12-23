// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import com.pilcrowmd.domain.folders.Mark
import com.pilcrowmd.domain.folders.MatchTier
import com.pilcrowmd.domain.folders.NameSearch
import com.pilcrowmd.domain.folders.SearchedName
import com.pilcrowmd.domain.reading.ReadingStatus
import java.time.ZoneId

/**
 * What filtering and sorting need of a file, whichever tab lists it. [id] is the file's own in its tab:
 * the document ID inside a vault, the URI elsewhere. [folders]: the folder names shown with it,
 * outermost first. [vaults]: the tree URIs of the vaults that hold it.
 */
data class FilterRow(
    val id: String,
    val name: String,
    val folders: List<String> = emptyList(),
    val lastModified: Long? = null,
    val cantOpen: Boolean = false,
    val mark: Mark? = null,
    val annotated: Boolean = false,
    val starred: Boolean = false,
    val reading: ReadingStatus = ReadingStatus.NOT_STARTED,
    val vaults: Set<String> = emptySet(),
)

/** A row that passed, and the part of its name that holds the whole search text, if one does. */
data class FilteredRow(val row: FilterRow, val match: IntRange?)

/** The names of [rows], folded at the first search only. */
class FilterNames(rows: List<FilterRow>) {
    internal val search: NameSearch by lazy { NameSearch(rows.map { SearchedName(it.name, it.folders) }) }
}

/** Whether [row] passes every filter that is on but the text. Days are those of [zone]. */
fun FileFilter.accepts(row: FilterRow, zone: ZoneId): Boolean {
    val marked = when (mark) {
        null -> true
        FileMark.CANT_OPEN -> row.cantOpen
        FileMark.UPDATED -> row.mark == Mark.UPDATED
        FileMark.NEW -> row.mark == Mark.NEW
    }
    return marked &&
        annotated.accepts(row.annotated) &&
        starred.accepts(row.starred) &&
        vault.accepts(row.vaults) &&
        reading in setOf(null, row.reading) &&
        (!modified.isOn || modified.holds(row.lastModified, zone))
}

/**
 * The [rows] that pass [filter], each file once, by [sort]. [rows] come in the tab's own order, [names]
 * are theirs. A search puts the best match first and orders equally good ones by [sort]; sorting by
 * Modified wins over the match.
 */
fun filterFiles(
    rows: List<FilterRow>,
    names: FilterNames,
    filter: FileFilter,
    sort: FileSort?,
    zone: ZoneId,
): List<FilteredRow> {
    class Found(val shown: FilteredRow, val tier: MatchTier)

    val found = if (filter.text.isBlank()) {
        rows.map { Found(FilteredRow(it, null), MatchTier.NAME_START) }
    } else {
        names.search.find(filter.text).map { Found(FilteredRow(rows[it.index], it.match), it.tier) }
    }
    val sorted = found.filter { filter.accepts(it.shown.row, zone) }
        .distinctBy { it.shown.row.id }
        .ordered(sort, name = { it.shown.row.name }, lastModified = { it.shown.row.lastModified })
    return (if (sort?.by == SortBy.MODIFIED) sorted else sorted.sortedBy { it.tier }).map { it.shown }
}
