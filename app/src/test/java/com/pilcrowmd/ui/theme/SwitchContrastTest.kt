// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The Settings switch when on (`SettingSwitch`): the thumb, in the page colour, against the accent track,
 * and the track against the card. Both reach the WCAG 3:1 for UI parts in every on-screen scheme.
 */
class SwitchContrastTest {

    private val schemes = mapOf("Dark" to DarkColorScheme, "AMOLED" to AmoledColorScheme, "Light" to LightColorScheme)

    private fun failures(pair: (PilcrowColorScheme) -> Pair<Color, Color>) = schemes.mapNotNull { (name, scheme) ->
        val (fg, bg) = pair(scheme)
        val ratio = wcagContrast(fg, bg)
        if (ratio >= FLOOR) null else String.format(Locale.ROOT, "%s is %.2f:1", name, ratio)
    }

    @Test
    fun thumbStandsOutFromTheTrack() {
        val failures = failures { it.primaryBackground to it.accent }
        assertTrue("Thumb on track below $FLOOR:1: $failures", failures.isEmpty())
    }

    @Test
    fun trackStandsOutFromTheCard() {
        val failures = failures { it.accent to it.secondarySurface }
        assertTrue("Track on card below $FLOOR:1: $failures", failures.isEmpty())
    }

    private companion object {
        const val FLOOR = 3.0
    }
}
