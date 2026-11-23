// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.screenshot

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.pilcrowmd.domain.model.DocumentStatistics
import com.pilcrowmd.ui.components.StatisticsDialog
import com.pilcrowmd.ui.components.StatisticsState
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Golden for the Statistics dialog of a long document. Dark only (v1), on a phone in portrait at OS
 * font size 1.0. A record of the look, not the guard: the logic is in `StatisticsDialogTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE_PORTRAIT, fontScale = 1.0f)
class StatisticsDialogScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // Same tolerance as the other dialog goldens.
    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.05f),
    )

    @Test
    fun statistics() {
        val statistics = DocumentStatistics(
            words = 52_418,
            characters = 318_904,
            charactersWithoutSpaces = 266_731,
            paragraphs = 1_204,
            lines = 6_377,
            headings = 87,
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                StatisticsDialog(state = StatisticsState.Counted(statistics), onDismiss = {})
            }
        }
        drainMainLooper()
        composeRule.onNode(isDialog()).captureRoboImage(
            filePath = "src/test/screenshots/statistics_dark.png",
            roborazziOptions = roborazziOptions,
        )
    }

    private fun drainMainLooper() {
        val mainLooper = shadowOf(Looper.getMainLooper())
        var guard = 0
        do {
            composeRule.waitForIdle()
            mainLooper.idle()
            check(guard++ < MAX_DRAIN_PASSES) { "Main looper never went idle before capture" }
        } while (!mainLooper.isIdle)
    }

    private companion object {
        const val MAX_DRAIN_PASSES = 50
    }
}

// A phone in portrait, as the other dialog goldens.
private const val PHONE_PORTRAIT = "w384dp-h832dp-night-450dpi"
