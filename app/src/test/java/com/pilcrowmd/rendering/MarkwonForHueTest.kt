// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.rendering

import android.content.Context
import android.text.Spanned
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.ui.theme.AmoledColorScheme
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import com.pilcrowmd.ui.theme.PrintColorScheme
import com.pilcrowmd.ui.theme.inlineCodeTint
import com.pilcrowmd.ui.theme.withAccentHue
import io.noties.markwon.Markwon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Settings > Theme > Hue: a hue-turned scheme reads in its base theme's colors, so Light's code keeps
 * Light's colors on the cream page instead of falling through to Dark's, with inline code in the turned
 * scheme's own tint.
 */
@RunWith(RobolectricTestRunner::class)
class MarkwonForHueTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val renderer = warmedMarkwonRenderer(context)

    /** The chip colour and the text colour [markwon] draws inline code in. */
    private fun inlineCode(markwon: Markwon): Pair<Int, Int> {
        val text = markwon.toMarkdown("a `code` b") as Spanned
        val chip = text.getSpans(0, text.length, TextBoxSpan::class.java).single().backgroundColor
        val paint = TextPaint()
        text.getSpans(0, text.length, InlineCodeSpan::class.java).single().updateDrawState(paint)
        return chip to paint.color
    }

    private fun assertDrawsAs(what: String, base: PilcrowColorScheme, hued: PilcrowColorScheme, markwon: Markwon) {
        val (chip, text) = inlineCode(markwon)
        assertEquals("$what: the base's chip", base.inlineCodeBg.toArgb(), chip)
        assertEquals("$what: the turned scheme's tint", hued.inlineCodeTint.toArgb(), text)
    }

    @Test
    fun `a hued scheme draws in its base's colors and its own inline code tint`() {
        listOf(DarkColorScheme, AmoledColorScheme, LightColorScheme).forEach { base ->
            listOf(1, 90, 180, 359).forEach { hue ->
                val scheme = base.withAccentHue(hue)
                val hued = renderer.markwonFor(scheme)
                assertDrawsAs("${base.primaryBackground} +$hue", base, scheme, hued)
                assertSame("built once", hued, renderer.markwonFor(base.withAccentHue(hue)))
            }
        }
    }

    @Test
    fun `turning the hue turns the reader's inline code`() {
        val turned = DarkColorScheme.withAccentHue(180)
        assertNotEquals(DarkColorScheme.inlineCodeTint, turned.inlineCodeTint)
        assertNotSame(renderer.markwonFor(DarkColorScheme), renderer.markwonFor(turned))
        assertDrawsAs("Dark", DarkColorScheme, DarkColorScheme, renderer.markwonFor(DarkColorScheme))
        assertDrawsAs("Dark +180", DarkColorScheme, turned, renderer.markwonFor(turned))
    }

    @Test
    fun `a hued scheme at another reading size draws like its base`() {
        val scheme = LightColorScheme.withAccentHue(120)
        val hued = renderer.markwonFor(scheme, 1.3f)
        assertDrawsAs("Light +120 at 130%", LightColorScheme, scheme, hued)
        assertSame("built once", hued, renderer.markwonFor(LightColorScheme.withAccentHue(120), 1.3f))
        assertNotSame(renderer.markwonFor(LightColorScheme, 1.3f), hued)
    }

    @Test
    fun `any other scheme still gets Dark's`() {
        val dark = renderer.markwonFor(DarkColorScheme)
        assertSame(dark, renderer.markwonFor(PrintColorScheme))
        assertSame(dark, renderer.markwonFor(LightColorScheme.copy(primaryText = DarkColorScheme.primaryText)))
    }
}
