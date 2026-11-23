// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

/** How an open document is shown. */
enum class ViewMode {
    /** The reader: rendered Markdown, nothing to type into. */
    READER,

    /** The source editor: the Markdown as written, with line numbers and syntax colours. */
    EDITOR,

    /**
     * Hybrid: the text is editable and every Markdown symbol stays, but the text is drawn the way the
     * Markdown says (heading sizes, bold, italic, code) with the symbols and syntax colours muted.
     */
    HYBRID,
    ;

    /** Whether the text can be typed into: [EDITOR] and [HYBRID]. */
    val isEditing: Boolean get() = this != READER

    companion object {
        /** The mode a document opens in when no choice is stored. */
        val DEFAULT_OPENING: ViewMode = HYBRID

        /** [valueOf], or null for an unknown or missing name (a preference written by another version). */
        fun fromName(name: String?): ViewMode? = entries.firstOrNull { it.name == name }
    }
}
