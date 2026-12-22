// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

/**
 * Settings > Theme > Hue: the accent family turns round the OKLCH circle, keeps its lightness and its
 * contrast floors at every degree, and a whole turn is the scheme itself.
 */
class AccentHueTest {

    private val schemes = mapOf("Dark" to DarkColorScheme, "AMOLED" to AmoledColorScheme, "Light" to LightColorScheme)

    private fun hueDistance(a: Double, b: Double): Double = abs((a - b + 540.0).mod(360.0) - 180.0)

    @Test
    fun `a whole turn returns the very same scheme`() {
        schemes.values.forEach { scheme ->
            listOf(0, 360, -360, 720).forEach { assertSame(scheme, scheme.withAccentHue(it)) }
        }
        assertSame(PrintColorScheme, PrintColorScheme.withAccentHue(0))
        assertSame(HederaMaterialColors, hederaMaterialColors(0))
        assertSame(HederaMaterialColors, hederaMaterialColors(360))
    }

    @Test
    fun `only the accent family turns`() {
        schemes.forEach { (name, scheme) ->
            val turned = scheme.withAccentHue(180)
            assertEquals(180, turned.accentHue)
            assertNotEquals("$name accent", scheme.accent, turned.accent)
            assertNotEquals("$name footnoteMarker", scheme.footnoteMarker, turned.footnoteMarker)
            val untouched = turned.copy(
                accent = scheme.accent,
                onAccent = scheme.onAccent,
                footnoteMarker = scheme.footnoteMarker,
                accentHue = 0,
            )
            assertEquals(name, scheme, untouched)
        }
    }

    @Test
    fun `a neutral onAccent stays, a green one turns`() {
        (1 until HUE_TURN).forEach { offset ->
            val light = LightColorScheme.withAccentHue(offset)
            assertEquals("Light +$offset", LightColorScheme.secondarySurface, light.onAccent)
            assertEquals("AMOLED +$offset", Color.Black, AmoledColorScheme.withAccentHue(offset).onAccent)
        }
        assertNotEquals(DarkColorScheme.onAccent, DarkColorScheme.withAccentHue(180).onAccent)
    }

    @Test
    fun `a negative offset is the same as its positive turn`() {
        assertEquals(DarkColorScheme.withAccentHue(270), DarkColorScheme.withAccentHue(-90))
    }

    @Test
    fun `the accent turns by the offset and keeps its lightness`() {
        schemes.forEach { (name, scheme) ->
            val base = scheme.accent.toOklch()
            listOf(45, 90, 180, 270).forEach { offset ->
                val turned = scheme.withAccentHue(offset).accent.toOklch()
                val expected = (base.hue + offset).mod(360.0)
                assertTrue("$name +$offset hue ${turned.hue} vs $expected", hueDistance(turned.hue, expected) < 4.0)
                assertEquals("$name +$offset lightness", base.lightness, turned.lightness, 0.06)
            }
        }
    }

    @Test
    fun `AMOLED's turned accent family reaches 7 to 1 at every degree`() {
        val surfaces = with(AmoledColorScheme) { listOf(primaryBackground, secondarySurface, codeBlockBg) }
        val failures = (1 until HUE_TURN).flatMap { offset ->
            val s = AmoledColorScheme.withAccentHue(offset)
            surfaces.flatMap { bg ->
                listOf("accent" to s.accent, "footnoteMarker" to s.footnoteMarker).mapNotNull { (role, fg) ->
                    failure("+$offset $role", fg, bg, 7.0)
                }
            } + listOfNotNull(failure("+$offset onAccent", s.onAccent, s.accent, 7.0))
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `Light's turned accent reaches 3 to 1 on the page and under its text at every degree`() {
        val failures = (1 until HUE_TURN).flatMap { offset ->
            val s = LightColorScheme.withAccentHue(offset)
            listOfNotNull(
                failure("+$offset accent on page", s.accent, s.primaryBackground, 3.0),
                failure("+$offset accent on card", s.accent, s.secondarySurface, 3.0),
                failure("+$offset onAccent on accent", s.onAccent, s.accent, 3.0),
                failure(
                    "+$offset footnoteMarker on page",
                    s.footnoteMarker,
                    s.primaryBackground,
                    wcagContrast(LightColorScheme.footnoteMarker, LightColorScheme.primaryBackground),
                ),
            )
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `Dark's turned accent family keeps its own contrast at every degree`() {
        val d = DarkColorScheme
        val surfaces = listOf(d.primaryBackground, d.secondarySurface, d.codeBlockBg)
        val failures = (1 until HUE_TURN).flatMap { offset ->
            val s = DarkColorScheme.withAccentHue(offset)
            surfaces.flatMap { bg ->
                listOfNotNull(
                    failure("+$offset accent", s.accent, bg, wcagContrast(d.accent, bg) - ROUNDING),
                    failure("+$offset marker", s.footnoteMarker, bg, wcagContrast(d.footnoteMarker, bg) - ROUNDING),
                )
            } + listOfNotNull(
                failure("+$offset onAccent", s.onAccent, s.accent, wcagContrast(d.onAccent, d.accent) - ROUNDING),
            )
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `the Settings switch stays readable at every degree`() {
        val failures = schemes.flatMap { (name, scheme) ->
            (1 until HUE_TURN).flatMap { offset ->
                val s = scheme.withAccentHue(offset)
                listOfNotNull(
                    failure("$name +$offset thumb on track", s.primaryBackground, s.accent, 3.0),
                    failure("$name +$offset track on card", s.accent, s.secondarySurface, 3.0),
                )
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `a color outside sRGB at the new hue loses chroma, not lightness`() {
        // Pure green turned to blue: blue at green's lightness cannot be as vivid, so chroma gives way.
        val green = Color(0xFF00FF00).toOklch()
        val turned = Color(0xFF00FF00).rotateHueOklch(120).toOklch()
        assertEquals(green.lightness, turned.lightness, 0.01)
        assertTrue("chroma ${turned.chroma} < ${green.chroma}", turned.chroma < green.chroma)
        assertTrue(hueDistance(turned.hue, green.hue + 120) < 2.0)
    }

    @Test
    fun `turning round the circle in steps comes back to the start`() {
        val start = DarkColorScheme.accent
        val back = start.rotateHueOklch(120).rotateHueOklch(120).rotateHueOklch(120)
        listOf(start.red to back.red, start.green to back.green, start.blue to back.blue).forEach { (a, b) ->
            assertEquals(a, b, 0.03f)
        }
    }

    @Test
    fun `a turned scheme knows its base`() {
        schemes.values.forEach { scheme ->
            assertSame(scheme, scheme.screenBase())
            assertSame(scheme, scheme.withAccentHue(200).screenBase())
        }
        assertNull(PrintColorScheme.screenBase())
        assertNull(LightColorScheme.withAccentHue(200).copy(primaryText = Color.Red).screenBase())
    }

    @Test
    fun `Material's green defaults turn with the accent, its neutrals stay`() {
        val turned = hederaMaterialColors(180)
        assertNotEquals(HederaMaterialColors.primary, turned.primary)
        assertEquals(HederaMaterialColors.primary.rotateHueOklch(180), turned.primary)
        // A neutral the rule left alone stays as it is.
        assertEquals(HederaMaterialColors.onSurface, turned.onSurface)
    }

    private companion object {
        const val ROUNDING = 0.01 // 8-bit channels
    }

    private fun failure(name: String, fg: Color, bg: Color, floor: Double): String? {
        val ratio = wcagContrast(fg, bg)
        if (ratio >= floor) return null
        return String.format(Locale.ROOT, "%s is %.2f:1, below %.2f:1", name, ratio, floor)
    }
}
