// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Hedera's slots in the file panel, kept in one parameter so upstream's [FilePanel] changes little:
 * [annotationsTab] draws the Annotations tab's content.
 */
class FilePanelHedera(
    val annotationsTab: @Composable (Modifier) -> Unit = { AnnotationsTab(emptyList(), it) },
)
