// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

import kotlin.math.ceil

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
    /**
     * Formula (`$…$`, `$$…$$`) characters without delimiters and spaces: not words, but read. Counted on
     * the text as Markdown parses it, so a few characters short of the source: backslash escapes (`\\`,
     * `\{`, `\,`) lose a backslash and emphasis markers (`$a*b*c$`) are gone.
     */
    val formulaCharacters: Int = 0,
) {
    /**
     * Words the reading time is for: [words], and a word per [FORMULA_CHARACTERS_PER_WORD] characters of
     * formula, as typing speeds count a word. LaTeX source is longer than what it draws, and a
     * formula reads slower than prose: the two roughly cancel.
     */
    val readingWords: Double
        get() = words + formulaCharacters.toDouble() / FORMULA_CHARACTERS_PER_WORD

    /** Reading time in whole minutes at [WORDS_PER_MINUTE], rounded up; 0 below one minute. */
    val readingMinutes: Int
        get() = if (readingWords < WORDS_PER_MINUTE) 0 else ceil(readingWords / WORDS_PER_MINUTE).toInt()

    companion object {
        const val WORDS_PER_MINUTE = 230
        const val FORMULA_CHARACTERS_PER_WORD = 5
    }
}
