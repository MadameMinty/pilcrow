// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Every accent is upstream's purple under the accent rule, and the rule leaves neutrals alone.
 */
class AccentRuleTest {

    private fun hex(color: Color) = "#%08X".format(color.toArgb())

    private fun assertRule(token: String, upstreamPurple: Long, actual: Color) =
        assertEquals(token, hex(Color(upstreamPurple).purpleHueShifted()), hex(actual))

    @Test
    fun `each scheme's accents are upstream's purples turned by the rule`() {
        assertRule("Dark accent", 0xFF8E7CD6, DarkColorScheme.accent)
        assertRule("Dark onAccent", 0xFF221C33, DarkColorScheme.onAccent)
        assertRule("Dark footnoteMarker", 0xFF9E8FDE, DarkColorScheme.footnoteMarker)
        assertRule("AMOLED accent", 0xFFA78FF3, AmoledColorScheme.accent)
        assertRule("AMOLED footnoteMarker", 0xFFA78FF3, AmoledColorScheme.footnoteMarker)
        assertRule("Light accent", 0xFF6B5CA8, LightColorScheme.accent)
        assertRule("Light footnoteMarker", 0xFF5B3FC4, LightColorScheme.footnoteMarker)
        assertRule("Print accent", 0xFF5A4A8A, PrintColorScheme.accent)
        assertRule("Print footnoteMarker", 0xFF5A4A8A, PrintColorScheme.footnoteMarker)
    }

    @Test
    fun `the rule keeps saturation and lightness`() {
        assertEquals("#FF9ED67C", hex(Color(0xFF8E7CD6).purpleHueShifted()))
    }

    @Test
    fun `neutrals and other hues are left alone`() {
        listOf(0xFFF6EFE1, 0xFF2C2C2B, 0xFF1D1B20, 0xFF80CBC4, 0xFFC0564C).forEach {
            assertEquals(hex(Color(it)), hex(Color(it).purpleHueShifted()))
        }
    }

    @Test
    fun `Material's purple defaults are turned too`() {
        val baseline = lightColorScheme()
        assertRule("primary", 0xFF6750A4, HederaMaterialColors.primary)
        assertNotEquals("menu surface", hex(baseline.surfaceContainer), hex(HederaMaterialColors.surfaceContainer))
        assertEquals(
            "menu surface",
            hex(baseline.surfaceContainer.purpleHueShifted()),
            hex(HederaMaterialColors.surfaceContainer),
        )
    }
}
