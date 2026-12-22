// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.rendering

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.ui.theme.AmoledColorScheme
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.PrintColorScheme
import com.pilcrowmd.ui.theme.withAccentHue
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Settings > Theme > Hue: a hue-turned scheme reads with its base theme's instance, so Light's code
 * blocks keep Light's colors on the cream page instead of falling through to Dark's.
 */
@RunWith(RobolectricTestRunner::class)
class MarkwonForHueTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val renderer = warmedMarkwonRenderer(context)

    @Test
    fun `a hued scheme gets its base theme's instance`() {
        listOf(DarkColorScheme, AmoledColorScheme, LightColorScheme).forEach { base ->
            listOf(1, 90, 180, 359).forEach { hue ->
                val hued = renderer.markwonFor(base.withAccentHue(hue))
                assertSame("${base.primaryBackground} +$hue", renderer.markwonFor(base), hued)
            }
        }
        val light = renderer.markwonFor(LightColorScheme.withAccentHue(180))
        assertNotSame(renderer.markwonFor(DarkColorScheme), light)
    }

    @Test
    fun `a hued scheme at another reading size shares its base's scaled instance`() {
        val base = renderer.markwonFor(LightColorScheme, 1.3f)
        assertSame(base, renderer.markwonFor(LightColorScheme.withAccentHue(120), 1.3f))
        assertNotSame(renderer.markwonFor(DarkColorScheme, 1.3f), base)
    }

    @Test
    fun `any other scheme still gets Dark's`() {
        val dark = renderer.markwonFor(DarkColorScheme)
        assertSame(dark, renderer.markwonFor(PrintColorScheme))
        assertSame(dark, renderer.markwonFor(LightColorScheme.copy(primaryText = DarkColorScheme.primaryText)))
    }
}
