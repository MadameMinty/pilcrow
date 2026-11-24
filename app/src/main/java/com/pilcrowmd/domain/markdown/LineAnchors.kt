// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.markdown

/**
 * `#L226`: a link to a source line, as GitHub and VS Code write it. A heading whose anchor is the
 * same text wins ([HeadingAnchors]); callers ask here only when no heading matched.
 */
object LineAnchors {

    private val LINE = Regex("^[Ll]([0-9]{1,9})(?:-[Ll]?[0-9]{1,9})?$")

    /** The 1-based line [fragment] names (`L226`, or the first line of `L226-L230`); null when it names none. */
    fun lineOf(fragment: String): Int? =
        LINE.find(fragment.removePrefix("#"))?.groupValues?.get(1)?.toInt()?.takeIf { it > 0 }

    /** The fragment for the 1-based [line], without the `#`. */
    fun fragment(line: Int): String = "L$line"

    /** Where the 1-based [line] starts in [content]; a line past the end is the last one. */
    fun offsetOfLine(content: String, line: Int): Int {
        var at = 0
        repeat(line - 1) {
            val next = content.indexOf('\n', at)
            if (next < 0) return at
            at = next + 1
        }
        return at
    }

    /** The 1-based line holding the character at [offset]. */
    fun lineAt(content: String, offset: Int): Int {
        var line = 1
        for (i in 0 until offset.coerceIn(0, content.length)) if (content[i] == '\n') line++
        return line
    }
}
