// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import com.pilcrowmd.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** The reading font and the code font combine into the one [FontSet] the reader and the editor draw with. */
class FontSetsTest {

    @Test
    fun `a mixed choice keeps the reading font of one set and takes the chosen code font`() {
        val classicPlex = FontSets.of("source", "ibm_plex_mono")
        assertEquals(R.font.source_serif_4_regular, classicPlex.readingRegular)
        assertEquals(R.font.source_serif_4_bold, classicPlex.readingBold)
        assertEquals(R.font.ibm_plex_mono_regular, classicPlex.monoRegular)
        assertEquals(R.font.ibm_plex_mono_bold, classicPlex.monoBold)
        assertEquals("the reading font's id", "source", classicPlex.id)

        val bookJetBrains = FontSets.of("book", "jetbrains_mono")
        assertEquals(R.font.merriweather_regular, bookJetBrains.readingRegular)
        assertEquals(R.font.jetbrains_mono_regular, bookJetBrains.monoRegular)
        assertEquals(R.font.jetbrains_mono_bold, bookJetBrains.monoBold)
    }

    @Test
    fun `unknown ids fall back to Classic and JetBrains Mono`() {
        assertEquals(FontSets.DEFAULT, FontSets.of("inter", "courier"))
        assertEquals(FontSets.DEFAULT, FontSets.of(null, null))
    }

    @Test
    fun `each reading font came with the code font a user without a choice keeps`() {
        assertEquals(CodeFonts.JETBRAINS_MONO, CodeFonts.pairedWith("source"))
        assertEquals(CodeFonts.IBM_PLEX_MONO, CodeFonts.pairedWith("book"))
        assertEquals(CodeFonts.JETBRAINS_MONO, CodeFonts.pairedWith("modern"))
        assertEquals(CodeFonts.JETBRAINS_MONO, CodeFonts.pairedWith(null))
    }
}
