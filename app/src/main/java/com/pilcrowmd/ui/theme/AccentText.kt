// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Hedera: [PilcrowColorScheme.footnoteMarker] as body text. Upstream's purple marker reads 4.5:1 on
 * every page; Hedera's green under the accent rule does not on Light (2.48:1), so the text darkens in
 * HSV value, hue and saturation kept, until it does. Dark and AMOLED keep the marker as it is.
 */
fun PilcrowColorScheme.accentText(): Color {
    var color = footnoteMarker
    var value = 1f
    while (value > 0f && contrast(color, primaryBackground) < MIN_TEXT_CONTRAST) {
        value -= VALUE_STEP
        color = footnoteMarker.copy(
            red = footnoteMarker.red * value,
            green = footnoteMarker.green * value,
            blue = footnoteMarker.blue * value,
        )
    }
    return color
}

private fun contrast(a: Color, b: Color): Double {
    val la = a.luminance() + LUMINANCE_OFFSET
    val lb = b.luminance() + LUMINANCE_OFFSET
    return (maxOf(la, lb) / minOf(la, lb)).toDouble()
}

private const val MIN_TEXT_CONTRAST = 4.5
private const val VALUE_STEP = 0.01f
private const val LUMINANCE_OFFSET = 0.05f
