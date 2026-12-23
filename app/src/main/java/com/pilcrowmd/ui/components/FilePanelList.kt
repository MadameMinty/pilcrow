// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import kotlinx.coroutines.flow.first

/**
 * The saved state above the tabs' pager. A page saves its own when it slides away, and on coming back
 * would hand a removal that is already done to the list again.
 */
internal val LocalPanelSavedState: ProvidableCompositionLocal<SaveableStateRegistry?> = compositionLocalOf { null }

/**
 * [PanelList] whose rows are removed at once, with Undo ([SwipeRemoval]): Recent and Favorites. [row]
 * gets what removes it. [rows] is the whole list, so a filter that hides a row drops no removal.
 */
@Suppress("LongParameterList") // the list's parts, each a plain value; a holder would only rename them
@Composable
internal fun <T> RemovableList(
    rows: List<T>,
    key: (T) -> Uri,
    stamp: (T) -> Any?,
    @StringRes removedText: Int,
    onRemove: (Uri) -> Unit,
    state: FilePanelState,
    actions: FilePanelActions,
    buttons: DpSize,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    row: @Composable (item: T, onRemove: () -> Unit) -> Unit,
) {
    val page = LocalSaveableStateRegistry.current
    CompositionLocalProvider(LocalSaveableStateRegistry provides (LocalPanelSavedState.current ?: page)) {
        val removal = rememberSwipeRemoval(rows, key, stamp, removedText, onRemove)
        CompositionLocalProvider(LocalSaveableStateRegistry provides page) {
            PanelList(rows, key, state, actions, buttons, modifier, removal, footer) { item ->
                row(item) { removal.remove(item) }
            }
        }
    }
}

/**
 * A panel list, shared by Recent, Favorites and My folders: the one-time swipe tip, the rows, and the
 * Undo snackbar of [removal] (null: the list removes without Undo). [row] draws a row, [footer] (if
 * any) follows the last one. The last item and the snackbar keep clear of the tab's [buttons] (their
 * size; a tab without any passes zero).
 */
@Suppress("LongParameterList") // the list's parts, each a plain value; a holder would only rename them
@Composable
internal fun <T> PanelList(
    rows: List<T>,
    key: (T) -> Uri,
    state: FilePanelState,
    actions: FilePanelActions,
    buttons: DpSize,
    modifier: Modifier = Modifier,
    removal: SwipeRemoval<T>? = null,
    footer: (@Composable () -> Unit)? = null,
    row: @Composable (item: T) -> Unit,
) {
    var tipOpen by remember { mutableStateOf(false) }
    val tipPending by rememberUpdatedState(state.swipeHintPending)
    val onTipShown by rememberUpdatedState(actions.onSwipeHintShown)
    LaunchedEffect(Unit) {
        snapshotFlow { tipPending }.first { it }
        tipOpen = true
        onTipShown()
    }
    val hidden = removal?.hidden.orEmpty()
    // Hedera: the rows that pass the tab's filter, by its sort.
    val shown = filtered(rows) { key(it).toString() }
    val filteredList = LocalFilteredList.current
    val listState = rememberLazyListState()
    TopOnNewFilter(listState)
    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            // Outside the list: an item put in above the first row would sit scrolled out of sight.
            if (tipOpen) SwipeTip(onClose = { tipOpen = false })
            // The bottom padding lets the last item scroll clear of the buttons.
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(bottom = buttons.height),
            ) {
                items(shown.filter { key(it) !in hidden }, key = { key(it).toString() }) { item ->
                    // The rows below a removed one close the gap smoothly.
                    Box(Modifier.animateItem()) { row(item) }
                }
                if (filteredList != null && shown.isEmpty()) {
                    item(key = "filtered") { FilteredEmpty(filteredList, state.folderRows) }
                } else if (footer != null && filteredList?.filter?.isOn != true) {
                    item(key = "footer") { footer() }
                }
            }
        }
        if (removal != null) {
            SnackbarHost(
                hostState = removal.snackbar,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { PanelSnackbar(it, buttons) }
        }
    }
}
