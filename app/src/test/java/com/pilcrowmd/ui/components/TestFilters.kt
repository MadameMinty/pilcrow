// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterNames
import com.pilcrowmd.domain.filter.FilterRow
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.filterFiles
import com.pilcrowmd.domain.filter.tapped
import com.pilcrowmd.viewmodel.FilterResult
import com.pilcrowmd.viewmodel.PanelFolderPlace
import com.pilcrowmd.viewmodel.TabFilterUi
import com.pilcrowmd.viewmodel.asNote
import java.time.LocalDate
import java.time.ZoneOffset

/** The panel's filters without their ViewModel: [rows] are each tab's files, their results worked out at once. */
class TestFilters(
    private val rows: Map<FilterTab, List<FilterRow>>,
    private val place: PanelFolderPlace? = null,
    private val today: LocalDate = TODAY,
) {
    val filters = mutableStateMapOf<FilterTab, FileFilter>()
    val sorts = mutableStateMapOf<FilterTab, FileSort>()

    /** While true, no new result comes. */
    var pending by mutableStateOf(false)

    var openFile by mutableStateOf<Uri?>(null)
    var backIsTaken by mutableStateOf(false)

    fun panel() = PanelFilters(
        ui = { tab ->
            val filter = filters[tab] ?: FileFilter()
            val files = rows[tab].orEmpty()
            val found = filterFiles(files, FilterNames(files), filter, sorts[tab], ZoneOffset.UTC)
            val inVault = place.takeIf { tab == FilterTab.VAULTS }
            val notes = inVault?.let { found.map { (row, _) -> row.asNote(Uri.parse("${it.treeUri}/${row.id}")) } }
            val result = FilterResult(found, files.size, filter, sorts[tab], inVault, notes.orEmpty())
            TabFilterUi(tab, filter, sorts[tab], result.takeUnless { pending })
        },
        onFilter = { tab, change -> filters[tab] = change(filters[tab] ?: FileFilter()).only(tab.controls) },
        onSort = { tab, by ->
            val sort = sorts[tab].tapped(by)
            if (sort == null) sorts.remove(tab) else sorts[tab] = sort
        },
        place = place,
        today = { today },
        openFile = { openFile },
        backIsTaken = { backIsTaken },
    )

    companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 23)
    }
}
