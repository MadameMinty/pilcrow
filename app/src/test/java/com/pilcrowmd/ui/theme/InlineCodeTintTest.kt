// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.sqrt

/** Read mode's inline code text: a mild accent tint of the code text, readable on the chip at every hue. */
class InlineCodeTintTest {

    private val schemes = mapOf(
        "Dark" to DarkColorScheme,
        "Light" to LightColorScheme,
        "AMOLED" to AmoledColorScheme,
    )

    /** Every scheme at every [HUE_STEP] of Settings > Theme > Hue, 0 (the scheme itself) included. */
    private fun turns(): List<Triple<String, PilcrowColorScheme, PilcrowColorScheme>> =
        schemes.flatMap { (name, base) ->
            (0 until HUE_TURN step HUE_STEP).map { hue -> Triple("$name +$hue", base, base.withAccentHue(hue)) }
        }

    private fun assertContrast(what: String, text: Color, surface: Color, floor: Double) {
        val ratio = wcagContrast(text, surface)
        assertTrue(String.format(Locale.ROOT, "%s: %.2f:1, below %.2f:1", what, ratio, floor), ratio >= floor)
    }

    @Test
    fun theTintIsReadableOnTheChip() {
        for ((name, base, scheme) in turns()) {
            val floor = if (base === AmoledColorScheme) AMOLED_FLOOR else FLOOR
            assertContrast("$name on the chip", scheme.inlineCodeTint, scheme.inlineCodeBg, floor)
        }
    }

    // `==`code`==`: the text stands on the mark, not the chip. AMOLED's code text was below AA there
    // before the tint (4.04:1); the tint keeps within 0.1 of it at any hue (3.98:1 at worst).
    @Test
    fun theTintIsReadableOnAMark() {
        for ((name, base, scheme) in turns()) {
            val floor = if (base === AmoledColorScheme) wcagContrast(base.editorText, base.highlight) - SLACK else FLOOR
            assertContrast("$name on a mark", scheme.inlineCodeTint, scheme.highlight, floor)
        }
    }

    @Test
    fun theTintIsMild() {
        for ((name, _, scheme) in turns()) {
            val tint = scheme.inlineCodeTint
            assertNotEquals("$name: tinted", scheme.editorText, tint)
            // How far along the way from the code text to the accent, in Oklab, where the mix is made.
            val share = oklabDistance(scheme.editorText, tint) / oklabDistance(scheme.editorText, scheme.accent)
            assertTrue(String.format(Locale.ROOT, "%s: %.2f of the way to the accent", name, share), share <= MILD)
        }
    }

    @Test
    fun theTintFollowsTheAccent() {
        val turned = DarkColorScheme.withAccentHue(HALF_TURN)
        assertNotEquals(DarkColorScheme.inlineCodeTint, turned.inlineCodeTint)
        val untinted = DarkColorScheme.copy(accent = DarkColorScheme.editorText).inlineCodeTint
        val drift = oklabDistance(untinted, DarkColorScheme.editorText)
        assertEquals("an accent equal to the code text gives the code text", 0f, drift, 1e-5f)
    }

    private fun oklabDistance(a: Color, b: Color): Float {
        val x = a.convert(ColorSpaces.Oklab)
        val y = b.convert(ColorSpaces.Oklab)
        val d = listOf(x.red - y.red, x.green - y.green, x.blue - y.blue)
        return sqrt(d.sumOf { (it * it).toDouble() }).toFloat()
    }

    private companion object {
        const val FLOOR = 4.5
        const val AMOLED_FLOOR = 7.0
        const val SLACK = 0.1
        const val HUE_STEP = 15
        const val HALF_TURN = 180

        // Under a third of the way to the accent: a tint, not the accent.
        const val MILD = 0.3f
    }
}
