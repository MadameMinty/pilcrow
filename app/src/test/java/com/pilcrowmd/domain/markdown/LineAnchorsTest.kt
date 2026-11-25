// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LineAnchorsTest {

    @Test
    fun `a line fragment names its line with or without the hash`() {
        assertEquals(226, LineAnchors.lineOf("L226"))
        assertEquals(226, LineAnchors.lineOf("#L226"))
        assertEquals(226, LineAnchors.lineOf("#l226"))
    }

    @Test
    fun `a range names its first line`() {
        assertEquals(10, LineAnchors.lineOf("L10-L20"))
        assertEquals(10, LineAnchors.lineOf("L10-20"))
    }

    @Test
    fun `anything else names no line`() {
        for (fragment in listOf("", "#", "226", "L", "L0", "L-1", "L12x", "line-12", "L1-", "L99999999999")) {
            assertNull(fragment, LineAnchors.lineOf(fragment))
        }
    }

    @Test
    fun `a line starts after the newline before it`() {
        val text = "one\ntwo\n\nfour"
        assertEquals(0, LineAnchors.offsetOfLine(text, 1))
        assertEquals(4, LineAnchors.offsetOfLine(text, 2))
        assertEquals(8, LineAnchors.offsetOfLine(text, 3))
        assertEquals(9, LineAnchors.offsetOfLine(text, 4))
        assertEquals("a line past the end is the last one", 9, LineAnchors.offsetOfLine(text, 40))
    }

    @Test
    fun `an offset and its line agree both ways`() {
        val text = "one\ntwo\n\nfour"
        for (line in 1..4) assertEquals(line, LineAnchors.lineAt(text, LineAnchors.offsetOfLine(text, line)))
        assertEquals(1, LineAnchors.lineAt(text, 3))
        assertEquals(4, LineAnchors.lineAt(text, 999))
        assertEquals("L7", LineAnchors.fragment(7))
    }
}
