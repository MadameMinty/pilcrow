// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.StartTab
import com.pilcrowmd.storage.PanelStart
import com.pilcrowmd.ui.theme.mdColors

/**
 * Hedera's slots in the file panel, kept in one parameter so upstream's [FilePanel] changes little:
 * [annotationsTab] draws the Annotations tab's content, [onTabIcon] what stands beside a tab's icon on
 * the bottom bar (the Vaults hint), [topBarAction] a button in the top bar before Settings for the tab
 * shown (the vault search).
 */
class FilePanelHedera(
    val annotationsTab: @Composable (Modifier) -> Unit = { AnnotationsTab(emptyList(), it) },
    val onTabIcon: @Composable (FilePanelTab) -> Unit = {},
    val topBarAction: @Composable (FilePanelTab) -> Unit = {},
)

/** F61: the tab the panel starts on. Last used is Recent until a tab has been selected. */
fun PanelStart.tab(): FilePanelTab = when (choice) {
    StartTab.RECENT -> FilePanelTab.RECENT
    StartTab.FAVORITES -> FilePanelTab.FAVORITES
    StartTab.ANNOTATIONS -> FilePanelTab.ANNOTATIONS
    StartTab.LAST_USED -> FilePanelTab.fromName(lastTab.orEmpty())
}

/** F60: the loupe that searches the vault open in the panel, as on the Vaults screen. */
@Composable
fun VaultSearchButton(onClick: () -> Unit) {
    val label = stringResource(R.string.files_search)
    Tooltip(label) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = label,
                tint = mdColors().secondaryText,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
