// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/** The accent rule: purple hues turn by this many degrees, saturation and lightness kept. */
internal const val ACCENT_HUE_SHIFT = -155f

private const val PURPLE_HUE_FROM = 235f
private const val PURPLE_HUE_TO = 320f

/** Below this HSL saturation a colour is a neutral, whatever its hue. */
private const val NEUTRAL_SATURATION = 0.12f

// HSL from RGB: the hue circle is six 60-degree sectors, red's starting at 0, green's at 2, blue's at 4.
private const val HUE_SECTOR = 60f
private const val SECTORS = 6f
private const val GREEN_SECTOR = 2f
private const val BLUE_SECTOR = 4f
private const val FULL_TURN = 360f

/** This colour with its HSL hue turned by [degrees] when it is a purple; any other colour unchanged. */
internal fun Color.purpleHueShifted(degrees: Float = ACCENT_HUE_SHIFT): Color {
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
    return Color.hsl((hue + degrees).mod(FULL_TURN), saturation, lightness, alpha)
}

/**
 * Material's baseline light colours under the accent rule. They paint what the app leaves at
 * Material's defaults: the ⋮ menus, the pull-to-refresh indicator, the search field's selection.
 */
val HederaMaterialColors: ColorScheme = lightColorScheme().run {
    copy(
        primary = primary.purpleHueShifted(),
        onPrimary = onPrimary.purpleHueShifted(),
        primaryContainer = primaryContainer.purpleHueShifted(),
        onPrimaryContainer = onPrimaryContainer.purpleHueShifted(),
        inversePrimary = inversePrimary.purpleHueShifted(),
        secondary = secondary.purpleHueShifted(),
        onSecondary = onSecondary.purpleHueShifted(),
        secondaryContainer = secondaryContainer.purpleHueShifted(),
        onSecondaryContainer = onSecondaryContainer.purpleHueShifted(),
        tertiary = tertiary.purpleHueShifted(),
        onTertiary = onTertiary.purpleHueShifted(),
        tertiaryContainer = tertiaryContainer.purpleHueShifted(),
        onTertiaryContainer = onTertiaryContainer.purpleHueShifted(),
        background = background.purpleHueShifted(),
        onBackground = onBackground.purpleHueShifted(),
        surface = surface.purpleHueShifted(),
        onSurface = onSurface.purpleHueShifted(),
        surfaceVariant = surfaceVariant.purpleHueShifted(),
        onSurfaceVariant = onSurfaceVariant.purpleHueShifted(),
        surfaceTint = surfaceTint.purpleHueShifted(),
        inverseSurface = inverseSurface.purpleHueShifted(),
        inverseOnSurface = inverseOnSurface.purpleHueShifted(),
        outline = outline.purpleHueShifted(),
        outlineVariant = outlineVariant.purpleHueShifted(),
        surfaceBright = surfaceBright.purpleHueShifted(),
        surfaceContainer = surfaceContainer.purpleHueShifted(),
        surfaceContainerHigh = surfaceContainerHigh.purpleHueShifted(),
        surfaceContainerHighest = surfaceContainerHighest.purpleHueShifted(),
        surfaceContainerLow = surfaceContainerLow.purpleHueShifted(),
        surfaceContainerLowest = surfaceContainerLowest.purpleHueShifted(),
        surfaceDim = surfaceDim.purpleHueShifted(),
    )
}
