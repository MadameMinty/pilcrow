// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import androidx.annotation.StringRes
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.EditorSupport

/**
 * The notice Hybrid mode shows for a document of [contentLength] characters, or null for none: that it
 * may be slow to open, or that it is too long and is shown in Edit mode ([EditorSupport]).
 */
@StringRes
internal fun hybridLengthNoticeText(contentLength: Int): Int? = when {
    contentLength > EditorSupport.HYBRID_CEILING_CHARS -> R.string.main_hybrid_too_long
    contentLength > EditorSupport.HYBRID_SLOW_CHARS -> R.string.main_hybrid_slow
    else -> null
}
