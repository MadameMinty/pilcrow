// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.export

import com.pilcrowmd.domain.model.PdfColors
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.AmoledColorScheme
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.withAccentHue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Settings > Theme > Hue: a PDF that matches the app theme takes the hue; one for printing stays green. */
class PdfPaletteHueTest {

    @Test
    fun `Match app theme takes the hue`() {
        mapOf(
            ThemeMode.DARK to DarkColorScheme,
            ThemeMode.AMOLED to AmoledColorScheme,
            ThemeMode.LIGHT to LightColorScheme,
        ).forEach { (mode, scheme) ->
            val palette = PdfPalette.of(PdfColors.MATCH_APP_THEME, mode, 150)
            assertEquals(scheme.withAccentHue(150), palette.page)
            assertEquals(scheme.withAccentHue(150), palette.code)
        }
    }

    @Test
    fun `at hue 0 Match app theme is the theme itself`() {
        assertSame(LightColorScheme, PdfPalette.of(PdfColors.MATCH_APP_THEME, ThemeMode.LIGHT, 0).page)
    }

    @Test
    fun `Light for printing stays green`() {
        assertSame(PdfPalette.PRINT, PdfPalette.of(PdfColors.LIGHT_FOR_PRINTING, ThemeMode.LIGHT, 150))
    }
}
