// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.mdColors
import kotlinx.coroutines.flow.first

/** The one-time tip above whichever list first has a row; a tap closes it. */
@Composable
private fun SwipeTip(onClose: () -> Unit) {
    Text(
        text = stringResource(R.string.file_panel_swipe_hint),
        color = mdColors().secondaryText,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClose)
            .wrapContentHeight()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/**
 * A panel list, shared by Recent, Favorites and My folders: the one-time swipe tip, the rows, and the
 * Undo snackbar of [removal] (null: the list removes without Undo). [row] draws a row, [footer] (if
 * any) follows the last one. [bottomClearance] keeps the last item and the snackbar clear of the tab's
 * buttons; a tab without one passes 0.
 */
@Suppress("LongParameterList") // the list's parts, each a plain value; a holder would only rename them
@Composable
internal fun <T> PanelList(
    rows: List<T>,
    key: (T) -> Uri,
    state: FilePanelState,
    actions: FilePanelActions,
    bottomClearance: Dp,
    modifier: Modifier = Modifier,
    removal: RowRemoval? = null,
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
                contentPadding = PaddingValues(bottom = bottomClearance),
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
            ) { PanelSnackbar(it, bottom = maxOf(bottomClearance, SNACKBAR_MIN_BOTTOM)) }
        }
    }
}

@Composable
private fun PanelSnackbar(data: SnackbarData, bottom: Dp) {
    val c = mdColors()
    Snackbar(
        snackbarData = data,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = bottom),
        containerColor = c.secondarySurface,
        contentColor = c.primaryText,
        // Primary text, not the accent: the accent reads 3.7:1 on this surface (as on the bottom bar).
        actionColor = c.primaryText,
    )
}

/** The snackbar's margin above the bottom bar on a tab without buttons. */
private val SNACKBAR_MIN_BOTTOM = 16.dp
