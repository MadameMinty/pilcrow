// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Hedera: the marker green as text keeps Dark's and AMOLED's marker and darkens only Light's. */
class AccentTextTest {

    private fun hex(argb: Int) = "#%08X".format(argb)

    @Test
    fun darkAndAmoledKeepTheMarker() {
        listOf(DarkColorScheme, AmoledColorScheme).forEach {
            assertEquals(hex(it.footnoteMarker.toArgb()), hex(it.accentText().toArgb()))
        }
    }

    @Test
    fun lightDarkensTheMarkerKeepingItsHue() {
        val text = LightColorScheme.accentText()
        assertNotEquals(hex(LightColorScheme.footnoteMarker.toArgb()), hex(text.toArgb()))
        val m = LightColorScheme.footnoteMarker
        // Every channel scaled by the same factor: hue and saturation unchanged.
        assertEquals(text.red / m.red, text.green / m.green, 0.01f)
        assertEquals(text.red / m.red, text.blue / m.blue, 0.01f)
    }
}
