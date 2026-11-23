// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.pilcrowmd.domain.model.ThemeMode

/**
 * Hybrid mode's colours: the source editor's syntax hues, muted towards the page's text colour so
 * they read as a hint of the Markdown under the words rather than as code. The hues are the ones
 * `md-dark.json` / `md-light.json` give the same constructs, so Edit and Hybrid agree on what is
 * blue (headings) and what is light brown (the `#` and other punctuation).
 */
data class HybridColors(
    val headingText: Color,
    val headingMarker: Color,
    val marker: Color,
    val listMarker: Color,
    val bold: Color,
    val italic: Color,
    val code: Color,
    val link: Color,
    val url: Color,
    val strikethrough: Color,
    /** Front matter: present, legible, and clearly not the document. */
    val meta: Color,
)

/** How far each hue is pulled towards the text colour: 0 is the editor's full colour, 1 is no colour. */
const val HYBRID_MUTE = 0.45f

@Suppress("LongParameterList") // One per hue the TextMate theme names.
private class HybridHues(
    val heading: Color,
    val punctuation: Color,
    val bold: Color,
    val italic: Color,
    val code: Color,
    val link: Color,
    val list: Color,
)

// md-dark.json and md-amoled.json tokenColors.
private val DARK_HUES = HybridHues(
    heading = Color(0xFF79C0FF),
    punctuation = Color(0xFFD4A574),
    bold = Color(0xFFE5C07B),
    italic = Color(0xFFC678DD),
    code = Color(0xFFE8A39A),
    link = Color(0xFF98C379),
    list = Color(0xFF56B6C2),
)

// md-light.json tokenColors.
private val LIGHT_HUES = HybridHues(
    heading = Color(0xFF8A4FAE),
    punctuation = Color(0xFF9A7C4A),
    bold = Color(0xFF2E6FB0),
    italic = Color(0xFF6B5CA8),
    code = Color(0xFFA8543F),
    link = Color(0xFF436B31),
    list = Color(0xFF5BA3AA),
)

/** The Hybrid colours for [scheme] under [mode]. */
fun hybridColors(scheme: PilcrowColorScheme, mode: ThemeMode): HybridColors {
    val hues = if (mode == ThemeMode.LIGHT) LIGHT_HUES else DARK_HUES
    fun muted(hue: Color) = lerp(hue, scheme.primaryText, HYBRID_MUTE)
    fun faint(hue: Color) = lerp(hue, scheme.secondaryText, HYBRID_MUTE)
    return HybridColors(
        headingText = muted(hues.heading),
        headingMarker = faint(hues.punctuation),
        marker = faint(hues.punctuation),
        listMarker = muted(hues.list),
        bold = muted(hues.bold),
        italic = muted(hues.italic),
        code = muted(hues.code),
        link = muted(hues.link),
        url = faint(hues.link),
        strikethrough = scheme.secondaryText,
        meta = scheme.secondaryText,
    )
}
