// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import com.pilcrowmd.ui.theme.withAccentHue
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Settings > Theme > Hue: Light's Edit mode cursor is its accent, so it turns with the hue; at 0 it is
 * md-light.json's own green. Dark's blue cursor is not an accent and stays.
 */
@RunWith(RobolectricTestRunner::class)
class EditorCursorHueTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun cursor(mode: ThemeMode, scheme: PilcrowColorScheme): Int {
        val editor = CodeEditor(context)
        setupTextMateHighlighting(context, editor, mode, scheme, plainText = false)
        return editor.colorScheme.getColor(EditorColorScheme.SELECTION_INSERT)
    }

    @Test
    fun `Light's cursor is md-light's green at hue 0`() {
        assertEquals(0xFF67944C.toInt(), cursor(ThemeMode.LIGHT, LightColorScheme))
    }

    @Test
    fun `Light's cursor turns with the hue`() {
        val hued = LightColorScheme.withAccentHue(180)
        assertEquals(hued.accent.toArgb(), cursor(ThemeMode.LIGHT, hued))
    }

    @Test
    fun `Dark's blue cursor stays`() {
        assertEquals(0xFF79C0FF.toInt(), cursor(ThemeMode.DARK, DarkColorScheme.withAccentHue(180)))
    }
}
