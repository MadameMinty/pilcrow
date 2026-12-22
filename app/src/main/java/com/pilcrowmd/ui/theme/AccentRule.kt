// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

// The accent rule's three steps; [underAccentRule] applies them.
private const val ACCENT_HUE_SHIFT = -155f
private const val ACCENT_VALUE_FACTOR = 0.88f
private const val ACCENT_SATURATION_FACTOR = 1.08f

private const val PURPLE_HUE_FROM = 235f
private const val PURPLE_HUE_TO = 320f

/** Below this HSL saturation a color is a neutral, whatever its hue. */
private const val NEUTRAL_SATURATION = 0.12f

// HSL from RGB: the hue circle is six 60-degree sectors, red's starting at 0, green's at 2, blue's at 4.
private const val HUE_SECTOR = 60f
private const val SECTORS = 6f
private const val GREEN_SECTOR = 2f
private const val BLUE_SECTOR = 4f
private const val FULL_TURN = 360f

/**
 * This color under the accent rule when it is a purple; any other color unchanged. The rule: HSL hue
 * turned by -155 degrees, then HSV value times 0.88 and HSV saturation times 1.08, clamped to 0..1.
 */
internal fun Color.underAccentRule(): Color {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val chroma = max - min
    if (chroma == 0f) return this
    val lightness = (max + min) / 2f
    val saturation = chroma / (1f - abs(2 * lightness - 1f))
    val sector = when (max) {
        red -> ((green - blue) / chroma).mod(SECTORS)
        green -> (blue - red) / chroma + GREEN_SECTOR
        else -> (red - green) / chroma + BLUE_SECTOR
    }
    val hue = sector * HUE_SECTOR
    if (hue !in PURPLE_HUE_FROM..PURPLE_HUE_TO || saturation < NEUTRAL_SATURATION) return this
    // A hue turn keeps the largest channel and the chroma, so HSV comes from the color as it is.
    return Color.hsv(
        hue = (hue + ACCENT_HUE_SHIFT).mod(FULL_TURN),
        saturation = (chroma / max * ACCENT_SATURATION_FACTOR).coerceIn(0f, 1f),
        value = (max * ACCENT_VALUE_FACTOR).coerceIn(0f, 1f),
        alpha = alpha,
    )
}

/**
 * Material's baseline light colors under the accent rule. They paint what the app leaves at
 * Material's defaults: the ⋮ menus, the pull-to-refresh indicator, the search field's selection.
 */
val HederaMaterialColors: ColorScheme = materialColors { it.underAccentRule() }

/**
 * [HederaMaterialColors] with the colors the accent rule turned green also turned [degrees] round the
 * OKLCH hue circle, as [withAccentHue] turns the app's accent. A whole turn returns [HederaMaterialColors].
 */
fun hederaMaterialColors(degrees: Int): ColorScheme {
    val turn = degrees.mod(HUE_TURN)
    if (turn == 0) return HederaMaterialColors
    return materialColors { color -> color.underAccentRule().let { if (it != color) it.rotateHueOklch(turn) else it } }
}

/** Material's baseline light colors, each passed through [recolor]. */
private fun materialColors(recolor: (Color) -> Color): ColorScheme = lightColorScheme().run {
    copy(
        primary = recolor(primary),
        onPrimary = recolor(onPrimary),
        primaryContainer = recolor(primaryContainer),
        onPrimaryContainer = recolor(onPrimaryContainer),
        inversePrimary = recolor(inversePrimary),
        secondary = recolor(secondary),
        onSecondary = recolor(onSecondary),
        secondaryContainer = recolor(secondaryContainer),
        onSecondaryContainer = recolor(onSecondaryContainer),
        tertiary = recolor(tertiary),
        onTertiary = recolor(onTertiary),
        tertiaryContainer = recolor(tertiaryContainer),
        onTertiaryContainer = recolor(onTertiaryContainer),
        background = recolor(background),
        onBackground = recolor(onBackground),
        surface = recolor(surface),
        onSurface = recolor(onSurface),
        surfaceVariant = recolor(surfaceVariant),
        onSurfaceVariant = recolor(onSurfaceVariant),
        surfaceTint = recolor(surfaceTint),
        inverseSurface = recolor(inverseSurface),
        inverseOnSurface = recolor(inverseOnSurface),
        outline = recolor(outline),
        outlineVariant = recolor(outlineVariant),
        surfaceBright = recolor(surfaceBright),
        surfaceContainer = recolor(surfaceContainer),
        surfaceContainerHigh = recolor(surfaceContainerHigh),
        surfaceContainerHighest = recolor(surfaceContainerHighest),
        surfaceContainerLow = recolor(surfaceContainerLow),
        surfaceContainerLowest = recolor(surfaceContainerLowest),
        surfaceDim = recolor(surfaceDim),
    )
}
