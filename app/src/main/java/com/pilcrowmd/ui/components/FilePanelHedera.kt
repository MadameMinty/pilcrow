// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pilcrowmd.domain.model.StartTab

/**
 * Hedera's slots in the file panel, kept in one parameter so upstream's [FilePanel] changes little:
 * [annotationsTab] draws the Annotations tab's content, [onTabIcon] what stands beside a tab's icon on
 * the bottom bar (the Vaults hint), [filters] gives the filters of each tab's list, from the panel's
 * state; null: no filter bar.
 */
class FilePanelHedera(
    val annotationsTab: @Composable (Modifier) -> Unit = { AnnotationsTab(emptyList(), it) },
    val onTabIcon: @Composable (FilePanelTab) -> Unit = {},
    val filters: @Composable (FilePanelState) -> PanelFilters? = { null },
)

/**
 * F61: the tab the panel starts on. Last used needs [lastTab], the name stored last: null while that is
 * not read yet, and then so is the answer; Recent if no tab was ever selected.
 */
fun StartTab.tab(lastTab: String?): FilePanelTab? = when (this) {
    StartTab.RECENT -> FilePanelTab.RECENT
    StartTab.FAVORITES -> FilePanelTab.FAVORITES
    StartTab.MY_FOLDERS -> FilePanelTab.MY_FOLDERS
    StartTab.ANNOTATIONS -> FilePanelTab.ANNOTATIONS
    StartTab.LAST_USED -> lastTab?.let(FilePanelTab::fromName)
}
