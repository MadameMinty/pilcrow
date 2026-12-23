// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** F64: a search match in a file name that is shortened in its middle. */
class MatchInTest {

    private val name = "a-long-name.md"
    private val shown = "a-l…name.md"

    private fun shownOf(part: String): String? {
        val at = name.indexOf(part)
        return matchIn(name, shown, at..<at + part.length)?.let(shown::substring)
    }

    @Test
    fun aNameShownWholeKeepsItsMatch() {
        assertEquals(2..5, matchIn(name, name, 2..5))
        assertNull(matchIn(name, name, null))
    }

    @Test
    fun aMatchInTheStartOrTheEndStaysOnItsLetters() {
        assertEquals("a-l", shownOf("a-l"))
        assertEquals("name", shownOf("name"))
        assertEquals("md", shownOf("md"))
    }

    @Test
    fun aMatchCutOutIsTheEllipsis() {
        assertEquals("…", shownOf("ng"))
        assertEquals("l…na", shownOf("long-na"))
    }
}
