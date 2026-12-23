// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // The menu's type, and what gives it.

package com.pilcrowmd.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.viewmodel.FilterViewModel
import com.pilcrowmd.viewmodel.FolderRowUi

/** Menu items for a vault's row. */
typealias VaultRowMenu = (FolderRowUi) -> List<PanelMenuAction>

/** Hedera's items in the long-press menu of a vault, before Remove. None unless provided. */
val LocalVaultRowMenu: ProvidableCompositionLocal<VaultRowMenu> = compositionLocalOf { { emptyList() } }

/**
 * F62: "Show favorites" as [LocalVaultRowMenu]: the Favorites tab ([onShowFavorites]) with that vault as
 * its only filter. Greyed for a vault with no favorites, and while that is being found out.
 */
@Composable
internal fun rememberVaultRowMenu(filters: FilterViewModel?, onShowFavorites: () -> Unit): VaultRowMenu {
    if (filters == null) return { emptyList() }
    val label = stringResource(R.string.vault_show_favorites)
    val withFavorites by filters.vaultsWithFavorites.collectAsStateWithLifecycle()
    return remember(filters, label, withFavorites) {
        { vault ->
            val treeUri = vault.treeUri.toString()
            listOf(
                PanelMenuAction(label, enabled = treeUri in withFavorites) {
                    filters.update(FilterTab.FAVORITES) { FileFilter(vault = VaultFilter.In(treeUri)) }
                    onShowFavorites()
                },
            )
        }
    }
}
