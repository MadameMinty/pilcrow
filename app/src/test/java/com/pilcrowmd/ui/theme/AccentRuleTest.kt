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
        assertEquals(token, hex(Color(upstreamPurple).underAccentRule()), hex(actual))

    @Test
    fun `each scheme's accents are upstream's purples under the rule`() {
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
    fun `the rule turns the hue, then lowers HSV value 12 points and raises saturation 8`() {
        // #8E7CD6: HSV saturation 0.4206, value 0.8392, hue 252.1 turned to 97.1.
        val ruled = Color(0xFF8E7CD6).underAccentRule()
        val expected = Color.hsv(97.1f, 0.4206f + 0.08f, 0.8392f - 0.12f)
        assertEquals(hex(expected), hex(ruled))
    }

    @Test
    fun `saturation and value stay within 0 to 1`() {
        // #3300CC: HSV saturation 1, which the rule cannot raise further; value 0.8.
        val ruled = Color(0xFF3300CC).underAccentRule()
        assertEquals("saturation clamped at 1", 0f, minOf(ruled.red, ruled.green, ruled.blue), 0.002f)
        assertEquals("value 0.8 - 0.12", 0.68f, maxOf(ruled.red, ruled.green, ruled.blue), 0.002f)
    }

    @Test
    fun `neutrals and other hues are left alone`() {
        listOf(0xFFF6EFE1, 0xFF2C2C2B, 0xFF1D1B20, 0xFF80CBC4, 0xFFC0564C).forEach {
            assertEquals(hex(Color(it)), hex(Color(it).underAccentRule()))
        }
    }

    @Test
    fun `Material's purple defaults are under the rule too`() {
        val baseline = lightColorScheme()
        assertRule("primary", 0xFF6750A4, HederaMaterialColors.primary)
        assertNotEquals("menu surface", hex(baseline.surfaceContainer), hex(HederaMaterialColors.surfaceContainer))
        assertEquals(
            "menu surface",
            hex(baseline.surfaceContainer.underAccentRule()),
            hex(HederaMaterialColors.surfaceContainer),
        )
    }
}
