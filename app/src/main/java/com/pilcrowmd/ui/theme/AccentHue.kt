// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color

/** Degrees in one turn of the hue circle; a hue offset is kept in `0 until HUE_TURN`. */
const val HUE_TURN = 360

// Contrast each turned accent keeps on its scheme's surfaces, or the base's own contrast if lower.
private const val DARK_FLOOR = Double.POSITIVE_INFINITY // Dark keeps its base's own contrast: 6.28:1 on the page
private const val AMOLED_FLOOR = 7.0 // AAA, as AmoledContrastTest holds the base to
private const val LIGHT_FLOOR = 3.0 // WCAG UI parts; Light's own accent is 3.10:1

private const val LIGHTNESS_STEP = 0.005

// An onAccent this vivid and this near the accent's hue is tinted by it, and turns with it (Dark's dark green);
// any other (Light's cream, AMOLED's black) is a neutral and stays.
private const val TINT_CHROMA = 0.02
private const val TINT_HUE_SPAN = 45.0

private fun hueDistance(a: Double, b: Double): Double {
    val turn = HUE_TURN.toDouble()
    val apart = (a - b).mod(turn)
    return minOf(apart, turn - apart)
}

private fun Color.isTintOf(accent: Color): Boolean {
    val lch = toOklch()
    return lch.chroma > TINT_CHROMA && hueDistance(lch.hue, accent.toOklch().hue) < TINT_HUE_SPAN
}

/**
 * This color, its OKLCH lightness stepped away from the surfaces until it reaches each one's floor.
 * Every surface of one scheme sits on the same side of the color, so one direction raises them all.
 */
private fun Color.nudgedTo(floors: List<Pair<Color, Double>>): Color {
    fun passes(c: Color) = floors.all { (surface, floor) -> contrastRatio(c, surface) >= floor }
    if (passes(this)) return this
    val lch = toOklch()
    val lighter = wcagLuminance(this) >= wcagLuminance(floors.first().first)
    val step = if (lighter) LIGHTNESS_STEP else -LIGHTNESS_STEP
    var lightness = lch.lightness
    var nudged = this
    while (!passes(nudged) && lightness in 0.0..1.0) {
        lightness = (lightness + step).coerceIn(0.0, 1.0)
        nudged = lch.copy(lightness = lightness).toColor(alpha)
        if (lightness == 0.0 || lightness == 1.0) break
    }
    return nudged
}

/** The scheme's own floor for a turned accent on its surfaces, and for the text on the accent. */
private fun PilcrowColorScheme.contrastFloor(): Double = when {
    this === AmoledColorScheme -> AMOLED_FLOOR
    this === LightColorScheme -> LIGHT_FLOOR
    this === DarkColorScheme -> DARK_FLOOR
    else -> LIGHT_FLOOR
}

/**
 * This scheme with its accent family ([PilcrowColorScheme.accent], `onAccent` when tinted by the accent,
 * `footnoteMarker`) turned [degrees] round the OKLCH hue circle; every other token, text formatting
 * included, stays. Each turned
 * color keeps its base's contrast on the scheme's surfaces, or the scheme's floor if that is lower: its
 * lightness is nudged when the turn alone falls short. A whole turn (0, 360, …) returns this very instance.
 */
fun PilcrowColorScheme.withAccentHue(degrees: Int): PilcrowColorScheme {
    val turn = degrees.mod(HUE_TURN)
    if (turn == 0) return this
    require(accentHue == 0) { "Turn the base scheme, not one already turned" }
    val floor = contrastFloor()
    val surfaces = listOf(primaryBackground, secondarySurface, codeBlockBg)
    fun turned(color: Color, against: List<Color>, base: List<Color>, rotate: Boolean = true) =
        (if (rotate) color.rotateHueOklch(turn) else color).nudgedTo(
            against.zip(base) { surface, baseSurface -> surface to minOf(floor, contrastRatio(color, baseSurface)) },
        )
    val newAccent = turned(accent, surfaces, surfaces)
    return copy(
        accent = newAccent,
        onAccent = turned(onAccent, listOf(newAccent), listOf(accent), rotate = onAccent.isTintOf(accent)),
        footnoteMarker = if (footnoteMarker == accent) newAccent else turned(footnoteMarker, surfaces, surfaces),
        accentHue = turn,
    )
}

private val SCREEN_SCHEMES = listOf(DarkColorScheme, AmoledColorScheme, LightColorScheme)

/**
 * The screen scheme (Dark, AMOLED or Light) this one is, or is a [withAccentHue] turn of; null for any
 * other, Print included.
 */
fun PilcrowColorScheme.screenBase(): PilcrowColorScheme? = SCREEN_SCHEMES.firstOrNull { base ->
    this === base || (accentHue != 0 && this == base.withAccentFamilyOf(this))
}

private fun PilcrowColorScheme.withAccentFamilyOf(other: PilcrowColorScheme) = copy(
    accent = other.accent,
    onAccent = other.onAccent,
    footnoteMarker = other.footnoteMarker,
    accentHue = other.accentHue,
)
