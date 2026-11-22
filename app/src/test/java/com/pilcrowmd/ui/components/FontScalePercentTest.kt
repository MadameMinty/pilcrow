// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import com.pilcrowmd.domain.model.FontScaleRange
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The A−/A+ size stepper and its % readout must land on clean 5% stops (…95, 100, 105, 110…)
 * — never the float-truncation artifact "104". [scaleToPercent] rounds; [steppedScale] works in
 * integer-percent space.
 */
class FontScalePercentTest {

    @Test
    fun percent_rounds_not_truncates() {
        // 1.05f as a float is ~1.0499999 → toInt() gave 104; roundToInt() gives 105.
        assertEquals(105, scaleToPercent(1.05f))
        assertEquals(100, scaleToPercent(1.0f))
        assertEquals(50, scaleToPercent(0.5f))
        assertEquals(200, scaleToPercent(2.0f))
    }

    @Test
    fun stepUp_landsOnCleanFivePercentStops() {
        assertEquals(105, scaleToPercent(steppedScale(1.0f, +5)))
        assertEquals(110, scaleToPercent(steppedScale(1.05f, +5)))
        assertEquals(100, scaleToPercent(steppedScale(0.95f, +5)))
    }

    @Test
    fun stepDown_landsOnCleanFivePercentStops() {
        assertEquals(95, scaleToPercent(steppedScale(1.0f, -5)))
        assertEquals(100, scaleToPercent(steppedScale(1.05f, -5)))
    }

    @Test
    fun stepping_snapsOffGridValueToNearestFiveFirst() {
        // 1.02 (102%) → nearest 5% stop is 100% → +5 ⇒ 105%, −5 ⇒ 95%.
        assertEquals(105, scaleToPercent(steppedScale(1.02f, +5)))
        assertEquals(95, scaleToPercent(steppedScale(1.02f, -5)))
    }

    @Test
    fun stepping_clampsToRange() {
        assertEquals(200, scaleToPercent(steppedScale(2.0f, +5)))
        assertEquals(50, scaleToPercent(steppedScale(0.5f, -5)))
    }

    @Test
    fun stepping_reachesBothEndsFromDefault() {
        var up = 1.0f
        repeat(20) { up = steppedScale(up, +5) }
        assertEquals(FontScaleRange.MAX, up, 0f)

        var down = 1.0f
        repeat(10) { down = steppedScale(down, -5) }
        assertEquals(FontScaleRange.MIN, down, 0f)
    }

    @Test
    fun stepping_passesTheOldBounds() {
        assertEquals(80, scaleToPercent(steppedScale(0.85f, -5)))
        assertEquals(165, scaleToPercent(steppedScale(1.6f, +5)))
    }
}
