// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.os.Looper
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Long-press selects text in Hybrid. The platform decides once whether a text box can show selection
 * handles, when its text or layout changes, and judges a box outside a window unable to. The hoisted
 * box gets its text while detached (a document opened, Read to Hybrid), so it must decide again on
 * attach; else a long-press logs "TextView does not support text selection" and selects nothing.
 */
@RunWith(RobolectricTestRunner::class)
class HybridSelectionTest {

    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val box = HybridEditText(activity).apply {
        look = hybridLook(activity, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
    }

    /** What the screen's factory does: out of the old scroller, into a new one. */
    private fun attach() {
        (box.parent as? ViewGroup)?.removeView(box)
        val scroller = ScrollView(activity)
        val params = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        scroller.addView(box, params)
        activity.setContentView(scroller)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun canSelectText(): Boolean =
        TextView::class.java.getDeclaredMethod("canSelectText").apply { isAccessible = true }.invoke(box) as Boolean

    @Test
    fun `a first text can be selected`() {
        box.setFileText("hello world")
        attach()
        assertTrue(canSelectText())
    }

    @Test
    fun `a text loaded while detached can be selected once attached`() {
        box.setFileText("hello world")
        attach()
        (box.parent as ViewGroup).removeView(box)
        box.setFileText("another document")
        attach()
        assertTrue(canSelectText())
    }

    @Test
    fun `the same text re-attached can still be selected`() {
        box.setFileText("hello world")
        attach()
        (box.parent as ViewGroup).removeView(box)
        box.setFileText("hello world")
        attach()
        assertTrue(canSelectText())
    }
}
