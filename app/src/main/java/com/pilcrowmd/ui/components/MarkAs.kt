// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilcrowmd.R
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.viewmodel.ReadingViewModel

/** The status's name. */
@StringRes
internal fun ReadingStatus.labelRes(): Int = when (this) {
    ReadingStatus.NOT_STARTED -> R.string.reading_not_started
    ReadingStatus.STARTED -> R.string.reading_started
    ReadingStatus.DONE -> R.string.reading_done
}

/** F66: the "Mark as…" dialog of [reading] while a file is asked about. */
@Composable
internal fun MarkAsDialog(reading: ReadingViewModel) {
    val asked by reading.asked.collectAsStateWithLifecycle()
    asked?.let { MarkAsChoices(it.status, reading::choose, reading::dismiss) }
}

@Composable
internal fun MarkAsChoices(status: ReadingStatus, onSelected: (ReadingStatus) -> Unit, onDismiss: () -> Unit) {
    ChoiceDialog(
        title = stringResource(R.string.file_mark_as),
        choices = ReadingStatus.entries.map { DialogChoice(it, stringResource(it.labelRes())) },
        selected = status,
        onSelected = onSelected,
        onDismiss = onDismiss,
    )
}
