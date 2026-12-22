// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

// OKLCH hue turns and WCAG contrast, for Settings > Theme > Hue (see withAccentHue).

private const val CHANNELS = 3
private const val CHROMA_SEARCH_STEPS = 24
private const val GAMUT_TOLERANCE = 1e-6
private const val DEGREES_PER_HALF_TURN = 180.0

// WCAG 2.x relative luminance.
private const val LINEAR_KNEE = 0.04045
private const val LINEAR_SLOPE = 12.92
private const val GAMMA_OFFSET = 0.055
private const val GAMMA_SCALE = 1.055
private const val GAMMA = 2.4
private const val ENCODE_KNEE = 0.0031308
private const val LUMINANCE_R = 0.2126
private const val LUMINANCE_G = 0.7152
private const val LUMINANCE_B = 0.0722
private const val CONTRAST_FLARE = 0.05

// OKLab (Björn Ottosson, 2020): linear sRGB to LMS, LMS cube roots to Lab, and back.
private val RGB_TO_LMS = arrayOf(
    doubleArrayOf(0.4122214708, 0.5363325363, 0.0514459929),
    doubleArrayOf(0.2119034982, 0.6806995451, 0.1073969566),
    doubleArrayOf(0.0883024619, 0.2817188376, 0.6299787005),
)
private val LMS_TO_LAB = arrayOf(
    doubleArrayOf(0.2104542553, 0.7936177850, -0.0040720468),
    doubleArrayOf(1.9779984951, -2.4285922050, 0.4505937099),
    doubleArrayOf(0.0259040371, 0.7827717662, -0.8086757660),
)
private val LAB_TO_LMS = arrayOf(
    doubleArrayOf(1.0, 0.3963377774, 0.2158037573),
    doubleArrayOf(1.0, -0.1055613458, -0.0638541728),
    doubleArrayOf(1.0, -0.0894841775, -1.2914855480),
)
private val LMS_TO_RGB = arrayOf(
    doubleArrayOf(4.0767416621, -3.3077115913, 0.2309699292),
    doubleArrayOf(-1.2684380046, 2.6097574011, -0.3413193965),
    doubleArrayOf(-0.0041960863, -0.7034186147, 1.7076147010),
)

/** A color in OKLCH: perceived lightness 0..1, chroma, and hue in degrees. */
internal data class Oklch(val lightness: Double, val chroma: Double, val hue: Double)

private fun Array<DoubleArray>.times(v: DoubleArray) =
    DoubleArray(CHANNELS) { row -> this[row][0] * v[0] + this[row][1] * v[1] + this[row][2] * v[2] }

private fun toLinear(channel: Float): Double =
    if (channel <= LINEAR_KNEE) channel / LINEAR_SLOPE else ((channel + GAMMA_OFFSET) / GAMMA_SCALE).pow(GAMMA)

private fun toEncoded(linear: Double): Float {
    val v = linear.coerceIn(0.0, 1.0)
    return (if (v <= ENCODE_KNEE) v * LINEAR_SLOPE else GAMMA_SCALE * v.pow(1 / GAMMA) - GAMMA_OFFSET).toFloat()
}

internal fun Color.toOklch(): Oklch {
    val lms = RGB_TO_LMS.times(doubleArrayOf(toLinear(red), toLinear(green), toLinear(blue)))
    val lab = LMS_TO_LAB.times(DoubleArray(CHANNELS) { cbrt(lms[it]) })
    val hue = Math.toDegrees(atan2(lab[2], lab[1])).mod(HUE_TURN.toDouble())
    return Oklch(lab[0], hypot(lab[1], lab[2]), hue)
}

/** Linear sRGB of an OKLCH color; channels may fall outside 0..1 when it is out of gamut. */
private fun linearRgb(lightness: Double, chroma: Double, hue: Double): DoubleArray {
    val radians = hue * Math.PI / DEGREES_PER_HALF_TURN
    val lms = LAB_TO_LMS.times(doubleArrayOf(lightness, chroma * cos(radians), chroma * sin(radians)))
    return LMS_TO_RGB.times(DoubleArray(CHANNELS) { lms[it] * lms[it] * lms[it] })
}

private fun DoubleArray.inGamut() = all { it in -GAMUT_TOLERANCE..1 + GAMUT_TOLERANCE }

/** The sRGB color at this lightness and hue, with chroma lowered just enough to fit sRGB. */
internal fun Oklch.toColor(alpha: Float = 1f): Color {
    var rgb = linearRgb(lightness, chroma, hue)
    if (!rgb.inGamut()) {
        var low = 0.0
        var high = chroma
        repeat(CHROMA_SEARCH_STEPS) {
            val mid = (low + high) / 2
            if (linearRgb(lightness, mid, hue).inGamut()) low = mid else high = mid
        }
        rgb = linearRgb(lightness, low, hue)
    }
    return Color(toEncoded(rgb[0]), toEncoded(rgb[1]), toEncoded(rgb[2]), alpha)
}

/** This color turned [degrees] round the OKLCH hue circle: same perceived lightness, chroma fitted to sRGB. */
internal fun Color.rotateHueOklch(degrees: Int): Color {
    val lch = toOklch()
    return lch.copy(hue = (lch.hue + degrees).mod(HUE_TURN.toDouble())).toColor(alpha)
}

internal fun wcagLuminance(color: Color): Double =
    LUMINANCE_R * toLinear(color.red) + LUMINANCE_G * toLinear(color.green) + LUMINANCE_B * toLinear(color.blue)

/** The WCAG 2.x contrast ratio of two opaque colors. */
internal fun contrastRatio(a: Color, b: Color): Double {
    val la = wcagLuminance(a)
    val lb = wcagLuminance(b)
    return (maxOf(la, lb) + CONTRAST_FLARE) / (minOf(la, lb) + CONTRAST_FLARE)
}
