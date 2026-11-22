// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import com.pilcrowmd.domain.model.FontScaleRange
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure helper for reader pinch-to-zoom (Fix #6). Keeps the clamp/quantise logic out of the gesture
 * callback so it is unit-testable. The result feeds the **same** `previewFontScale` setting the
 * Settings A−/A+ slider writes, so pinch and Settings stay in lockstep (single source of truth).
 */
object ReaderZoom {
    // Whole-percent quantisation step (matches the Settings slider's 1% granularity).
    private const val PERCENT = 100f

    /**
     * Damping applied to the raw pinch gesture (UAT feedback): a natural pinch spans 2–3×, which
     * from 100% is the whole way to either end of [FontScaleRange], so a 1:1 mapping feels like a
     * large/small toggle. The exponent maps the gesture geometrically: spreading the fingers to
     * twice their distance and closing them to half of it change the size by the same factor
     * (√2), and both ends are within reach of one gesture (4× out, ¼ in).
     */
    private const val DAMPING = 0.5f

    /**
     * Quantise a raw scale to whole-percent steps (matching the Settings slider's 1% granularity)
     * and clamp into [FontScaleRange].
     */
    fun clampScale(raw: Float): Float {
        val rounded = (raw * PERCENT).roundToInt() / PERCENT
        return FontScaleRange.clamp(rounded)
    }

    /**
     * Continuous live font scale for a pinch that started at [startScale] and has accumulated
     * [gestureScale] (the product of the detector's per-event scale factors). The gesture is
     * **damped** so the zoom is gradual, then clamped to [FontScaleRange] — but **NOT
     * quantised**, because this value drives `setTextSize` every frame and must vary continuously
     * for a smooth resize. The persisted value is this run through [clampScale] on gesture end.
     */
    fun dampedScale(startScale: Float, gestureScale: Float): Float {
        val damped = gestureScale.coerceAtLeast(0f).pow(DAMPING)
        return FontScaleRange.clamp(startScale * damped)
    }
}
