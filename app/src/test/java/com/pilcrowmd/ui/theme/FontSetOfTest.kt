// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import com.pilcrowmd.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reading font and the code font combine into the one [FontSet] the reader and the editor draw with. */
class FontSetOfTest {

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
    fun `code ligatures are on unless turned off, whatever the fonts`() {
        val on = FontSets.of("book", "jetbrains_mono")
        assertTrue(on.codeLigatures)
        assertNull("the font's own features", on.codeFeatures)

        val off = FontSets.of("book", "jetbrains_mono", codeLigatures = false)
        assertEquals(CODE_LIGATURES_OFF, off.codeFeatures)
        assertEquals("the same fonts", on.copy(codeLigatures = false), off)
        assertTrue("a new code font keeps the setting", off.withCode(CodeFonts.IBM_PLEX_MONO).codeFeatures != null)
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

    @Test
    fun `the slashed zero is one more font feature, alone or after ligatures off`() {
        assertEquals(null, codeFontFeatures(ligatures = true, slashedZero = false))
        assertEquals("'zero' 1", codeFontFeatures(ligatures = true, slashedZero = true))
        assertEquals("$CODE_LIGATURES_OFF,'zero' 1", codeFontFeatures(ligatures = false, slashedZero = true))
        assertEquals("'zero' 1", FontSets.of("book", "ibm_plex_mono", codeSlashedZero = true).codeFeatures)
    }

    @Test
    fun `Iosevka is a code font with ligatures and a zero that is always slashed`() {
        val iosevka = CodeFonts.byId("iosevka")
        assertEquals(CodeFonts.IOSEVKA, iosevka)
        assertTrue(iosevka.hasLigatures)
        assertTrue(iosevka.alwaysSlashedZero)
        assertEquals(
            listOf(false, false),
            listOf(CodeFonts.JETBRAINS_MONO, CodeFonts.IBM_PLEX_MONO).map {
                it.alwaysSlashedZero
            },
        )
    }
}
