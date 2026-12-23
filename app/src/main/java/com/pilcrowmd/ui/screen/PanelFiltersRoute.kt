// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.ui.components.PanelFilters
import com.pilcrowmd.viewmodel.FilterViewModel
import com.pilcrowmd.viewmodel.OpenVault
import com.pilcrowmd.viewmodel.PanelFiles
import kotlinx.coroutines.Dispatchers

/**
 * Hands the panel's unfiltered lists and its [vault] to [viewModel], and gives the panel the filters.
 * Null without a [viewModel]: the panel then has no filter bar. The rest is as in [PanelFilters].
 */
@Composable
internal fun rememberPanelFilters(
    viewModel: FilterViewModel?,
    files: PanelFiles,
    vault: OpenVault?,
    openFile: () -> Uri?,
    backIsTaken: () -> Boolean,
): PanelFilters? {
    if (viewModel == null) return null
    LaunchedEffect(viewModel, files) { viewModel.onFiles(files) }
    LaunchedEffect(viewModel, vault) { viewModel.onVault(vault) }
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val tabs = FilterTab.entries.associateWith { viewModel.tab(it).collectAsStateWithLifecycle() }
    // Immediate: the search field must read back each keystroke before the next frame.
    val filters = FilterTab.entries.associateWith {
        viewModel.filterOf(it).collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)
    }
    return remember(viewModel, vault?.place) {
        PanelFilters(
            ui = { tabs.getValue(it).value },
            filter = { filters.getValue(it).value },
            onFilter = viewModel::update,
            onSort = viewModel::tapSort,
            place = vault?.place,
            openFile = openFile,
            backIsTaken = backIsTaken,
        )
    }
}
