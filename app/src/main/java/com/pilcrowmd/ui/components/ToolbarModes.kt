// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.ui.graphics.vector.ImageVector
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.ViewMode

// The toolbar's mode button: what each mode is called and drawn as, and where a tap or a long press goes.

@StringRes
internal fun ViewMode.labelRes(): Int = when (this) {
    ViewMode.READER -> R.string.toolbar_read
    ViewMode.EDITOR -> R.string.toolbar_edit
    ViewMode.HYBRID -> R.string.toolbar_hybrid
}

internal fun ViewMode.icon(): ImageVector = when (this) {
    ViewMode.READER -> Icons.AutoMirrored.Outlined.MenuBook
    ViewMode.EDITOR -> Icons.Outlined.EditNote
    ViewMode.HYBRID -> Icons.Outlined.HistoryEdu
}

/** The mode a tap on the toolbar's button goes to from [mode]: Edit from Read, Read from the other two. */
internal fun tapViewMode(mode: ViewMode): ViewMode = if (mode == ViewMode.READER) ViewMode.EDITOR else ViewMode.READER

/** The mode a long press on the toolbar's button goes to from [mode]: the one a tap does not reach. */
internal fun holdViewMode(mode: ViewMode): ViewMode = if (mode == ViewMode.HYBRID) ViewMode.EDITOR else ViewMode.HYBRID
