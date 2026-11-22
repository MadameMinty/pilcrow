// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui

import com.pilcrowmd.domain.model.FontScaleRange
import com.pilcrowmd.ui.components.ReaderZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the reader pinch-zoom clamp/quantise helper (Fix #6). */
class ReaderZoomTest {

    @Test
    fun clampsBelowMinToMin() {
        assertEquals(FontScaleRange.MIN, ReaderZoom.clampScale(0.3f), 0.0001f)
    }

    @Test
    fun clampsAboveMaxToMax() {
        assertEquals(FontScaleRange.MAX, ReaderZoom.clampScale(3.0f), 0.0001f)
    }

    @Test
    fun quantisesToWholePercent() {
        // 1.234 → 1.23 (whole-percent steps, matching the Settings slider granularity).
        assertEquals(1.23f, ReaderZoom.clampScale(1.234f), 0.0001f)
        assertEquals(1.24f, ReaderZoom.clampScale(1.236f), 0.0001f)
    }

    @Test
    fun midRangeScaleIsClampedWithinBounds() {
        val s = ReaderZoom.clampScale(1.1f)
        assertTrue(s in FontScaleRange.MIN..FontScaleRange.MAX)
        assertEquals(1.1f, s, 0.0001f)
    }

    @Test
    fun bothEndsOfTheRangeAreKept() {
        assertEquals(0.5f, ReaderZoom.clampScale(0.5f), 0f)
        assertEquals(2.0f, ReaderZoom.clampScale(2.0f), 0f)
    }

    @Test
    fun dampedScaleNoGestureKeepsScale() {
        assertEquals(1.0f, ReaderZoom.dampedScale(1.0f, 1.0f), 0.0001f)
    }

    @Test
    fun dampedScaleModeratePinchIsGradualNotSaturated() {
        // The original feel bug: a natural 2× pinch slammed straight to MAX (felt like large/small).
        // Damping (exponent 0.5) maps a 2× gesture to a gradual √2, well short of the cap.
        val s = ReaderZoom.dampedScale(1.0f, 2.0f)
        assertEquals(1.4142f, s, 0.0001f)
        assertTrue("must not saturate to max on a moderate pinch", s < FontScaleRange.MAX)
    }

    @Test
    fun dampedScaleTreatsPinchInAndOutAlike() {
        // Twice the finger distance and half of it are the same step, in opposite directions.
        val out = ReaderZoom.dampedScale(1.0f, 2.0f)
        val backIn = ReaderZoom.dampedScale(out, 0.5f)
        assertEquals(1.0f, backIn, 0.0001f)
        assertEquals(1f / out, ReaderZoom.dampedScale(1.0f, 0.5f), 0.0001f)
    }

    @Test
    fun dampedScaleIsContinuousNotQuantised() {
        // The LIVE scale drives setTextSize every frame, so it must be continuous (NOT rounded to
        // whole-percent like the persisted value) — otherwise the resize looks stepped. A 23.4%
        // pinch out, damped, is a continuous 11.09% increase, not 11% or 12%.
        assertEquals(1.1109f, ReaderZoom.dampedScale(1.0f, 1.234f), 0.0001f)
    }

    @Test
    fun onePinchFromDefaultReachesEitherEnd() {
        assertEquals(FontScaleRange.MAX, ReaderZoom.clampScale(ReaderZoom.dampedScale(1.0f, 4.0f)), 0f)
        assertEquals(FontScaleRange.MIN, ReaderZoom.clampScale(ReaderZoom.dampedScale(1.0f, 0.25f)), 0f)
        // Short of that, the end is not reached yet.
        assertTrue(ReaderZoom.dampedScale(1.0f, 3.9f) < FontScaleRange.MAX)
        assertTrue(ReaderZoom.dampedScale(1.0f, 0.26f) > FontScaleRange.MIN)
    }

    @Test
    fun dampedScaleClampsToBounds() {
        // The continuous live value still clamps to the same range as the committed value.
        assertEquals(FontScaleRange.MAX, ReaderZoom.dampedScale(1.0f, 9.0f), 0f)
        assertEquals(FontScaleRange.MIN, ReaderZoom.dampedScale(1.0f, 0.1f), 0f)
        assertEquals(FontScaleRange.MAX, ReaderZoom.dampedScale(2.0f, 1.5f), 0f)
        assertEquals(FontScaleRange.MIN, ReaderZoom.dampedScale(0.5f, 0.7f), 0f)
    }

    @Test
    fun dampedScaleLeavesEachEndAgain() {
        assertTrue(ReaderZoom.dampedScale(FontScaleRange.MIN, 1.5f) > FontScaleRange.MIN)
        assertTrue(ReaderZoom.dampedScale(FontScaleRange.MAX, 0.7f) < FontScaleRange.MAX)
    }

    @Test
    fun dampedScaleQuantisesToCommittedValueViaClampScale() {
        // On gesture end the continuous live value is quantised to the whole-percent committed value.
        assertEquals(1.11f, ReaderZoom.clampScale(ReaderZoom.dampedScale(1.0f, 1.234f)), 0.0001f)
    }
}
