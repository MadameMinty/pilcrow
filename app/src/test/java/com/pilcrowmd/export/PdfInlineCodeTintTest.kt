// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.export

import android.content.Context
import android.text.Spanned
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.PdfColors
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.rendering.InlineCodeSpan
import com.pilcrowmd.rendering.buildPrintMarkwon
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.inlineCodeTint
import com.pilcrowmd.ui.theme.withAccentHue
import io.noties.markwon.Markwon
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Match app theme" draws inline code in the screen's tint, Hue included; "Light for printing" stays neutral. */
@RunWith(RobolectricTestRunner::class)
class PdfInlineCodeTintTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun inlineCodeColour(markwon: Markwon): Int {
        val text = markwon.toMarkdown("Para `code` here.") as Spanned
        val paint = TextPaint()
        text.getSpans(0, text.length, InlineCodeSpan::class.java).single().updateDrawState(paint)
        return paint.color
    }

    @Test
    fun `the themed pdf takes the turned theme's tint, as the screen does`() {
        val palette = PdfPalette.of(PdfColors.MATCH_APP_THEME, ThemeMode.DARK, accentHue = HUE)
        val turned = DarkColorScheme.withAccentHue(HUE)
        val pdf = inlineCodeColour(buildPrintMarkwon(context, codeColors = palette.code))
        assertEquals("pdf", turned.inlineCodeTint.toArgb(), pdf)
        val screen = inlineCodeColour(warmedMarkwonRenderer(context).markwonFor(turned))
        assertEquals("pdf and screen", screen, pdf)
    }

    @Test
    fun `light for printing keeps the code text at any hue`() {
        val palette = PdfPalette.of(PdfColors.LIGHT_FOR_PRINTING, ThemeMode.DARK, accentHue = HUE)
        val pdf = inlineCodeColour(buildPrintMarkwon(context, codeColors = palette.code))
        assertEquals(LightColorScheme.editorText.toArgb(), pdf)
    }

    private companion object {
        const val HUE = 180
    }
}
