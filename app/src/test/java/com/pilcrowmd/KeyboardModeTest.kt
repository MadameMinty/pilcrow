// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd

import android.content.ComponentName
import android.view.WindowManager.LayoutParams
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The screens pad themselves above the keyboard; a window that also pans would move them twice. */
@RunWith(RobolectricTestRunner::class)
class KeyboardModeTest {

    @Test
    fun theWindowDoesNotPanForTheKeyboard() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val info = app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        assertEquals(
            LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
            info.softInputMode and LayoutParams.SOFT_INPUT_MASK_ADJUST,
        )
    }
}
