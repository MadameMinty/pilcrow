// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.screen.READER_TEXT_WIDTH_MEDIUM_DP
import com.pilcrowmd.ui.screen.READER_TEXT_WIDTH_NARROW_DP
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

/** S8-A159 in Hybrid: on a tablet the text is the reader's column, centred; null keeps the full width. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HybridTextColumnTest {

    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val density = activity.resources.displayMetrics.density
    private val box = HybridEditText(activity).apply {
        look = hybridLook(activity, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
        configureHybridBox(this, activity, DarkColorScheme, fontScale = 1f)
        setFileText("A paragraph.")
    }
    private val scroller = HybridScroller(activity, box).apply {
        pageMarginPx = (READER_PAGE_MARGIN_DP * density).toInt()
        addView(box, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    init {
        activity.setContentView(scroller)
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun textWidthAt(dp: Int?): Int {
        scroller.textWidthPx = dp?.let { (it * density).roundToInt() }
        idle()
        return box.width - box.totalPaddingLeft - box.totalPaddingRight
    }

    @Test
    fun narrowAndMediumAreTheReadersColumn() {
        assertEquals((READER_TEXT_WIDTH_NARROW_DP * density).roundToInt(), textWidthAt(READER_TEXT_WIDTH_NARROW_DP))
        assertEquals((READER_TEXT_WIDTH_MEDIUM_DP * density).roundToInt(), textWidthAt(READER_TEXT_WIDTH_MEDIUM_DP))
    }

    @Test
    fun theColumnIsCentred() {
        textWidthAt(READER_TEXT_WIDTH_NARROW_DP)
        assertEquals(scroller.width - box.right, box.left)
    }

    @Test
    fun noWidthIsTheFullWidth() {
        assertEquals(scroller.width - box.totalPaddingLeft - box.totalPaddingRight, textWidthAt(null))
    }
}
