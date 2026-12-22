// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest

/**
 * Hedera: the panel's tabs as pages, one per [FilePanelTab]. The caller still owns the selected tab: a
 * new [selected] slides its page in, and a swipe that comes to rest on another page calls [onSelect].
 */
internal class TabPager(val state: PagerState) {
    /** The tab on screen, or the one a slide is heading for: what the bottom bar marks. */
    val shown: FilePanelTab by derivedStateOf { FilePanelTab.entries[state.targetPage] }
}

@Composable
internal fun rememberTabPager(selected: FilePanelTab, onSelect: (FilePanelTab) -> Unit): TabPager {
    // Plain remember: [selected] is the saved state, and a page restored beside it could disagree.
    val pager = remember { TabPager(PagerState(currentPage = selected.ordinal) { FilePanelTab.entries.size }) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(selected) { pager.state.animateScrollToPage(selected.ordinal) }
    LaunchedEffect(pager) {
        snapshotFlow { if (pager.state.isScrollInProgress) null else pager.state.currentPage }
            .collectLatest { page ->
                if (page == null) return@collectLatest
                // A tap that takes over a moving page stops it for an instant: only a page still at rest a
                // frame later was chosen.
                withFrameNanos {}
                val tab = FilePanelTab.entries[page]
                if (tab != currentSelected) currentOnSelect(tab)
            }
    }
    return pager
}
