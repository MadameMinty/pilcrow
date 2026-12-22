// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.pilcrowmd.R

/**
 * The row removed from Recent or Favorites through its menu. [pending] is hidden and can still come
 * back with Undo; once the snackbar goes without Undo it is handed to [onCommit] and kept hidden
 * ([gone]) until the list no longer has it, so it does not flash back while the removal is written.
 */
@Stable
internal class RowRemoval(private val onCommit: (Uri) -> Unit) {
    val snackbar = SnackbarHostState()
    var pending by mutableStateOf<Uri?>(null)
        private set
    var gone by mutableStateOf(emptySet<Uri>())

    val hidden: Set<Uri> get() = pending?.let { gone + it } ?: gone

    /** Hides a row, with Undo. A row still waiting for its snackbar is removed for good first. */
    fun remove(uri: Uri) {
        pending?.let(::commit)
        pending = uri
    }

    fun undo() {
        pending = null
    }

    fun commit(uri: Uri) {
        gone = gone + uri
        if (pending == uri) pending = null
        onCommit(uri)
    }
}

@Composable
internal fun rememberRowRemoval(rows: List<Uri>, @StringRes removedText: Int, onRemove: (Uri) -> Unit): RowRemoval {
    val current by rememberUpdatedState(onRemove)
    val removal = remember { RowRemoval { current(it) } }
    LaunchedEffect(rows) {
        removal.gone = removal.gone.filterTo(mutableSetOf()) { uri -> uri in rows }
    }
    val removed = stringResource(removedText)
    val undo = stringResource(R.string.toolbar_undo)
    LaunchedEffect(removal.pending) {
        val uri = removal.pending ?: return@LaunchedEffect
        val result = removal.snackbar.showSnackbar(removed, undo, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) removal.undo() else removal.commit(uri)
    }
    // Leaving the list (another tab, a file opened) ends the chance to undo: the removal stands.
    DisposableEffect(removal) { onDispose { removal.pending?.let(removal::commit) } }
    return removal
}
