// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterControl
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.FilteredRow
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.ui.theme.accentText
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.viewmodel.FilterResult
import com.pilcrowmd.viewmodel.FolderRowUi
import com.pilcrowmd.viewmodel.PanelFolderPlace
import com.pilcrowmd.viewmodel.PanelFolderRow
import com.pilcrowmd.viewmodel.TabFilterUi
import com.pilcrowmd.viewmodel.sortedLevel
import java.time.LocalDate

/** F63, F64: every tab's filters and sort, as the panel reads and changes them. */
@Suppress("LongParameterList") // What the bar reads and does, one value each.
class PanelFilters(
    /** A tab's filter, sort and result. */
    val ui: (FilterTab) -> TabFilterUi,
    /** A tab's filter as set last, which [ui] may follow a moment later. */
    val filter: (FilterTab) -> FileFilter = { ui(it).filter },
    val onFilter: (FilterTab, (FileFilter) -> FileFilter) -> Unit = { _, _ -> },
    val onSort: (FilterTab, SortBy) -> Unit = { _, _ -> },
    /** Where the panel is in a vault; null: in none. */
    val place: PanelFolderPlace? = null,
    /** The URI of the note with a document ID in the vault with a tree URI. */
    val noteUri: (Uri, String) -> Uri = { tree, _ -> tree },
    val today: () -> LocalDate = LocalDate::now,
)

/** The filters of this tab's list. */
internal val FilePanelTab.filterTab: FilterTab
    get() = when (this) {
        FilePanelTab.ANNOTATIONS -> FilterTab.ANNOTATIONS
        FilePanelTab.FAVORITES -> FilterTab.FAVORITES
        FilePanelTab.RECENT -> FilterTab.RECENT
        FilePanelTab.MY_FOLDERS -> FilterTab.VAULTS
    }

/** What a tab's list draws while a filter or a sort is on: the rows of [result], by its filter and sort. */
internal class FilteredList(
    private val result: FilterResult,
    private val tab: FilePanelTab,
    private val noteUri: (Uri, String) -> Uri,
    val onClear: () -> Unit,
) {
    val filter: FileFilter get() = result.filter
    val sort: FileSort? get() = result.sort
    private val byId: Map<String, FilteredRow> by lazy { result.rows.associateBy { it.row.id } }

    /** The part of the name of the file [id] that the search matched. */
    fun matchOf(id: String): IntRange? = byId[id]?.match

    /** Those of [rows] that pass, in order. Without a filter, ones not sorted in yet come last. */
    fun <T> pick(rows: List<T>, id: (T) -> String): List<T> {
        val given = rows.associateBy(id)
        val picked = result.rows.mapNotNull { given[it.row.id] }
        return if (filter.isOn) picked else picked + rows.filter { id(it) !in byId }
    }

    /** The rows of a vault: every note that passes, or without a filter the level [rows] sorted. */
    fun level(rows: List<PanelFolderRow>): List<PanelFolderRow> {
        val tree = result.place?.treeUri
        if (!filter.isOn || tree == null) return rows.sortedLevel(sort)
        return result.rows.map { (row, _) ->
            PanelFolderRow.Note(row.id, row.name, noteUri(tree, row.id), row.lastModified, row.mark != null)
        }
    }

    /** The folders above the note [id], from where the panel is, while the list is flat. */
    fun pathOf(id: String): String? =
        byId[id]?.row?.folders?.takeIf { filter.isOn && it.isNotEmpty() }?.joinToString(" › ")

    /** The name of the one of [vaults] whose favorites alone are asked for, if they are. */
    fun favoritesOf(vaults: List<FolderRowUi>): String? {
        val picked = filter.vault as? VaultFilter.In
        if (tab != FilePanelTab.FAVORITES || picked == null || filter.on != setOf(FilterControl.VAULT)) return null
        return vaults.firstOrNull { it.treeUri.toString() == picked.treeUri }?.name
    }
}

/** The [FilteredList] of the tab around; null: its list is drawn as it is. */
internal val LocalFilteredList: ProvidableCompositionLocal<FilteredList?> = compositionLocalOf { null }

/** [rows] as the tab's filter and sort leave them. */
@Composable
internal fun <T> filtered(rows: List<T>, id: (T) -> String): List<T> {
    val list = LocalFilteredList.current ?: return rows
    return remember(list, rows) { list.pick(rows, id) }
}

/** One tab's page, its list by [filters]. What was drawn stays until a new result is worked out. */
@Composable
internal fun FilteredPage(
    tab: FilePanelTab,
    filters: PanelFilters?,
    bar: FilterBarState,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFilteredList provides filters?.let { filteredListOf(tab, it) },
        LocalFiltering provides (bar.open || bar.typing),
        content = content,
    )
}

@Composable
private fun filteredListOf(tab: FilePanelTab, filters: PanelFilters): FilteredList? {
    val drawn = remember { arrayOfNulls<FilterResult>(1) }
    val ui = filters.ui(tab.filterTab)
    val vault = filters.place?.treeUri.takeIf { tab == FilePanelTab.MY_FOLDERS }
    val result = (ui.result ?: drawn[0])?.takeIf { it.place?.treeUri == vault }
    SideEffect { drawn[0] = result }
    val shown = when {
        !ui.filter.isOn && ui.sort == null -> null
        // Without a filter a vault draws its folders, which need no result to be sorted.
        tab == FilePanelTab.MY_FOLDERS && !ui.filter.isOn ->
            remember(ui.sort) { FilterResult(emptyList(), 0, FileFilter(), ui.sort) }
        else -> result
    }
    return remember(shown) {
        shown?.let { FilteredList(it, tab, filters.noteUri) { filters.onFilter(tab.filterTab) { FileFilter() } } }
    }
}

/**
 * Shows [list] from its top after a new search or sort. After another filter, only a list that was at
 * its top stays there; a scrolled one keeps the row it shows.
 */
@Composable
internal fun TopOnNewFilter(list: LazyListState) = OnNewFilter { moved ->
    val atTop = list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0
    if (moved || atTop) list.requestScrollToItem(0)
}

/** Runs [onNew] when the tab's drawn filter or sort changes; it is told whether that moves the best row. */
@Composable
internal fun OnNewFilter(onNew: (moved: Boolean) -> Unit) {
    val list = LocalFilteredList.current
    val now = (list?.filter ?: FileFilter()) to list?.sort
    val drawn = remember { arrayOf(now) }
    SideEffect {
        val (filter, sort) = drawn[0]
        if (drawn[0] != now) {
            drawn[0] = now
            onNew(filter.text != now.first.text || sort != now.second)
        }
    }
}

/** In place of a tab's rows when none passes the filters of [list]: that, and Clear filters. */
@Composable
internal fun FilteredEmpty(list: FilteredList, vaults: List<FolderRowUi>, modifier: Modifier = Modifier) {
    val c = mdColors()
    val vault = list.favoritesOf(vaults)
    Column(
        modifier = modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 48.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (vault != null) {
                stringResource(R.string.filter_no_favorites_in, vault)
            } else {
                stringResource(R.string.files_search_no_matches)
            },
            color = c.secondaryText,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = list.onClear) {
            Text(stringResource(R.string.filter_clear_all), color = c.accentText())
        }
    }
}

/** [text] with [match], if any, marked in [color]. */
internal fun marked(text: String, match: IntRange?, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    if (match != null && match.first in text.indices && match.last in text.indices) {
        addStyle(SpanStyle(background = color), match.first, match.last + 1)
    }
}

/**
 * Where [match], a part of [name], lies in [shown], which is [name] or its start, an ellipsis and its
 * end. What was cut out counts as the ellipsis.
 */
internal fun matchIn(name: String, shown: String, match: IntRange?): IntRange? {
    if (match == null || shown == name) return match
    val start = name.commonPrefixWith(shown).length.coerceAtMost(shown.length - 1)
    val cut = name.length - shown.length
    fun place(i: Int) = when {
        i < start -> i
        i - cut > start -> i - cut
        else -> start
    }
    return place(match.first)..place(match.last)
}
