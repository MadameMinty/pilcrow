// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.viewmodel.OpenInViewModel
import com.pilcrowmd.viewmodel.PanelFavoriteRow
import com.pilcrowmd.viewmodel.PanelFolderRow
import com.pilcrowmd.viewmodel.PanelRecentRow
import com.pilcrowmd.viewmodel.ReadingViewModel

/** Menu items for the file at a URI, by its name. */
typealias FileRowMenu = (uri: Uri, name: String) -> List<PanelMenuAction>

/** Hedera's items in the long-press menu of the panel's file rows, before Remove. None unless provided. */
val LocalFileRowMenu: ProvidableCompositionLocal<FileRowMenu> = compositionLocalOf { { _, _ -> emptyList() } }

/** [LocalFileRowMenu]'s items for a Recent row; none for one a tap cannot open. */
@Composable
internal fun fileRowMenu(row: PanelRecentRow, state: FilePanelState): List<PanelMenuAction> =
    fileRowMenu(row.uri, row.name, canOpen = row.available && !row.missing && !state.isLoading)

/** The same for a Favorites row. */
@Composable
internal fun fileRowMenu(row: PanelFavoriteRow, state: FilePanelState): List<PanelMenuAction> =
    fileRowMenu(row.uri, row.name, canOpen = row.available && !row.missing && !state.isLoading)

/** The same for a note in a vault. */
@Composable
internal fun fileRowMenu(row: PanelFolderRow.Note, state: FilePanelState): List<PanelMenuAction> =
    fileRowMenu(row.uri, row.name, canOpen = !state.isLoading)

@Composable
private fun fileRowMenu(uri: Uri, name: String, canOpen: Boolean): List<PanelMenuAction> =
    if (canOpen) LocalFileRowMenu.current(uri, name) else emptyList()

/** "Open in…" (F65) and "Mark as…" (F66) as [LocalFileRowMenu]; each only with its ViewModel. */
@Composable
internal fun rememberFileRowMenu(openIn: OpenInViewModel?, reading: ReadingViewModel? = null): FileRowMenu {
    val openInLabel = stringResource(R.string.file_open_in)
    val markAsLabel = stringResource(R.string.file_mark_as)
    return remember(openIn, reading, openInLabel, markAsLabel) {
        { uri, _ ->
            listOfNotNull(
                openIn?.let { PanelMenuAction(openInLabel) { it.ask(uri) } },
                reading?.let { PanelMenuAction(markAsLabel) { it.ask(uri) } },
            )
        }
    }
}

/** F65: the dialog of [openIn] while a file is asked about; [openingMode] is what the setting gives. */
@Composable
internal fun OpenInDialog(openIn: OpenInViewModel, openingMode: ViewMode) {
    val asked by openIn.asked.collectAsStateWithLifecycle()
    asked?.let { OpenInChoices(it.mode, openingMode, openIn::choose, openIn::dismiss) }
}

/** Default, which names [openingMode], then the three modes. */
@Composable
internal fun OpenInChoices(
    mode: ViewMode?,
    openingMode: ViewMode,
    onSelected: (ViewMode?) -> Unit,
    onDismiss: () -> Unit,
) {
    val default = stringResource(R.string.file_open_in_default, stringResource(openingMode.labelRes()))
    ChoiceDialog(
        title = stringResource(R.string.file_open_in),
        choices = listOf(DialogChoice<ViewMode?>(null, default)) +
            OPEN_IN_MODES.map { DialogChoice<ViewMode?>(it, stringResource(it.labelRes())) },
        selected = mode,
        onSelected = onSelected,
        onDismiss = onDismiss,
    )
}

private val OPEN_IN_MODES = listOf(ViewMode.READER, ViewMode.EDITOR, ViewMode.HYBRID)
