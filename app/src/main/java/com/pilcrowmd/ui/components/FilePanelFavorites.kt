// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.viewmodel.PanelFavoriteRow

/**
 * S8-A142 T6: the Favorites tab's list, newest added first, no limit. S8-A152: the row of every list:
 * a file icon, "<folder> · opened <time>" (when the file is in Recent; otherwise "<folder> · edited
 * <time>" as before), and the filled star at the end, which removes it from Favorites in one tap. A
 * missing file reads "Can't find this file" and a tap offers Remove, in the shared sheet that says the
 * file stays; a lost grant reads "needs reopening", as on Recent. Long-press removes it,
 * with Undo, as on Recent.
 */
@Composable
internal fun FavoritesList(state: FilePanelState, actions: FilePanelActions, modifier: Modifier = Modifier) {
    var removing by remember { mutableStateOf<PanelFavoriteRow?>(null) }
    val c = mdColors()
    val removal = rememberRowRemoval(
        rows = state.favoriteRows.map { it.uri },
        removedText = R.string.file_panel_removed_favorite,
        onRemove = actions.onRemoveFavorite,
    )
    PanelList(
        rows = state.favoriteRows,
        key = { it.uri },
        removal = removal,
        state = state,
        actions = actions,
        // No buttons on Favorites: nothing to keep the last row or the snackbar clear of.
        bottomClearance = 0.dp,
        modifier = modifier,
    ) { row ->
        PanelRow(
            icon = if (row.missing) Icons.Outlined.ErrorOutline else Icons.Outlined.Description,
            iconTint = if (row.missing) c.error else c.secondaryText,
            name = row.name,
            match = LocalFilteredList.current?.matchOf(row.uri.toString()),
            secondLine = if (row.missing) {
                stringResource(R.string.file_panel_file_missing)
            } else {
                favoriteSecondLine(row, state.lastOpenedOf(row.uri), state.nowMillis)
            },
            onClick = when {
                row.missing -> ({ removing = row })
                row.available && !state.isLoading -> ({ actions.onOpenRecent(row.uri) })
                // A favorite that lost its grant cannot open: a tap offers Remove, as before the star.
                !row.available -> ({ removing = row })
                else -> null
            },
            dimmed = !row.available || row.missing,
            // On long-press and in TalkBack's actions; the star has the ⋮'s place, so no ⋮.
            menu = fileRowMenu(row, state) +
                PanelMenuAction(stringResource(R.string.file_panel_remove_favorite)) { removal.remove(row.uri) },
            star = PanelStar(starred = true) { actions.onRemoveFavorite(row.uri) },
            modifier = Modifier.background(c.primaryBackground),
        )
    }
    removing?.let { row ->
        RemoveSheet(
            title = stringResource(R.string.file_panel_remove_favorite_title, row.name),
            action = stringResource(R.string.file_panel_remove_favorite),
            onRemove = {
                removing = null
                actions.onRemoveFavorite(row.uri)
            },
            onDismiss = { removing = null },
        )
    }
}

/**
 * "<folder> · opened 1 hr. ago" when the file is in Recent ([lastOpened]); else "<folder> · edited 1 hr.
 * ago"; without the edited time, the folder alone; without both, when it was added.
 */
@Composable
private fun favoriteSecondLine(row: PanelFavoriteRow, lastOpened: Long?, nowMillis: Long): String {
    val edited = row.lastModified?.let { panelAgo(it, nowMillis) }
    val opened = lastOpened?.let { panelAgo(it, nowMillis) }
    val line = when {
        opened != null && row.folder != null -> stringResource(
            R.string.file_panel_recent_line_folder,
            row.folder,
            opened,
        )
        opened != null -> stringResource(R.string.file_panel_recent_line, opened)
        edited != null && row.folder != null -> stringResource(
            R.string.file_panel_favorite_line_folder,
            row.folder,
            edited,
        )
        edited != null -> stringResource(R.string.file_panel_favorite_line, edited)
        row.folder != null -> row.folder
        else -> stringResource(R.string.file_panel_favorite_added, panelAgo(row.addedAt, nowMillis))
    }
    return if (row.available) line else stringResource(R.string.welcome_recent_unavailable, line)
}
