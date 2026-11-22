// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

/**
 * Bounds of the "Reading text size" and "Edit text size" settings, as a multiplier of the base font
 * size. The one source for the Settings sliders, the pinch zoom of both modes, and the clamps in the
 * view model and in storage.
 */
object FontScaleRange {
    const val MIN: Float = 0.5f
    const val MAX: Float = 2f

    /** [scale] held inside the range. */
    fun clamp(scale: Float): Float = scale.coerceIn(MIN, MAX)
}
