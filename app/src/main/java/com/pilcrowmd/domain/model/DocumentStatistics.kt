// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

/**
 * What the Statistics dialog shows for one version of a document's text, counted on the text the
 * reader shows (`CountStatisticsUseCase`). [lines] are the file's own lines, as Edit mode numbers them.
 */
data class DocumentStatistics(
    val words: Int,
    val characters: Int,
    val charactersWithoutSpaces: Int,
    val paragraphs: Int,
    val lines: Int,
    /** Null for a document counted as plain text, which has no headings. */
    val headings: Int?,
) {
    /** Reading time in whole minutes at [WORDS_PER_MINUTE], rounded up; 0 below one minute. */
    val readingMinutes: Int
        get() = if (words < WORDS_PER_MINUTE) 0 else (words + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE

    companion object {
        const val WORDS_PER_MINUTE = 230
    }
}
