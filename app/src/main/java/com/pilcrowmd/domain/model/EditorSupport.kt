// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

/**
 * How much editor a document gets, by its length when it was opened (M-154). The editor costs far
 * more heap per character than the reader: Sora's buffer, a second copy of it for the highlighter,
 * and TextMate's per-line tokens and state (measured ~27 bytes per char, against the reader's ~9).
 * So above a size the editor opens without highlighting, and above a larger one not at all.
 */
enum class EditorSupport {
    /** The editor with Markdown syntax highlighting. */
    HIGHLIGHTED,

    /** The editor without highlighting: no TextMate analyzer, so no second buffer and no tokens. */
    PLAIN,

    /** Too large to edit on a phone: editor mode shows the reader, and says why. */
    READ_ONLY,
    ;

    companion object {
        /** PROPOSED, to be calibrated on a release build of the phone. */
        const val HIGHLIGHT_CEILING_CHARS = 2_000_000

        /** PROPOSED, to be calibrated on a release build of the phone. */
        const val EDIT_CEILING_CHARS = 10_000_000

        /**
         * From this length on, Hybrid mode says it may be slow to open the document, and opens it.
         * Its surface is a platform EditText, which lays out the whole text when it is given it (Sora
         * and the reader lay out what is on screen): opening is what a long document pays, not typing.
         * Measured on a release build on a 2025 flagship phone: 0.45 s to open and 10 to 40 ms a
         * keystroke at 200,000 characters, 2.6 s and 25 to 70 ms at 1,000,000. This value is where
         * opening passes one second.
         */
        const val HYBRID_SLOW_CHARS = 500_000

        /**
         * The longest document Hybrid mode takes; a longer one is shown in Edit mode instead, and the
         * screen says so. By the measurements above, opening one freezes the app for five seconds or
         * more, where Android offers to close it.
         */
        const val HYBRID_CEILING_CHARS = 2_000_000

        /**
         * S8-A64: the longest line the editor is given. Sora shapes a whole line on the main thread
         * to draw or edit it (one 5 MB CJK line was an ANR in Edit), so a longer file line reaches
         * the editor cut into display lines of at most this many chars (`VirtualLineBreaks`), and
         * soft wrap stays on for every document. Owner pick, 31 Oct 2026 (S8-A63 design).
         */
        const val MAX_EDITOR_LINE_CHARS = 2_000

        /** Whether any line of [text] is longer than [limit] chars, so the editor needs it cut. */
        fun needsLineBreaks(text: CharSequence, limit: Int = MAX_EDITOR_LINE_CHARS): Boolean {
            var lineStart = 0
            for (i in text.indices) {
                if (text[i] == '\n') {
                    if (i - lineStart > limit) return true
                    lineStart = i + 1
                }
            }
            return text.length - lineStart > limit
        }

        fun of(length: Int): EditorSupport = when {
            length > EDIT_CEILING_CHARS -> READ_ONLY
            length > HIGHLIGHT_CEILING_CHARS -> PLAIN
            else -> HIGHLIGHTED
        }
    }
}
