// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.screenshot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.components.SettingsScreen
import com.pilcrowmd.ui.theme.AmoledColorScheme
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Theme dialog: four choices, each with its icon. The half-filled circle (System) and the solid
 * disc (AMOLED) are the same size, and the disc shows on AMOLED's own black.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class ThemeDialogScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.05f),
    )

    @Test
    fun goldenDark() = capture(ThemeMode.DARK, "dark")

    @Test
    fun goldenAmoled() = capture(ThemeMode.AMOLED, "amoled")

    @Test
    fun goldenLight() = capture(ThemeMode.LIGHT, "light")

    private fun capture(theme: ThemeMode, suffix: String) {
        val scheme = when (theme) {
            ThemeMode.DARK -> DarkColorScheme
            ThemeMode.AMOLED -> AmoledColorScheme
            ThemeMode.LIGHT -> LightColorScheme
        }
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(scheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides scheme) {
                    SettingsScreen(themeMode = theme, appVersion = "1.0.0")
                }
            }
        }
        composeRule.onNodeWithText("Theme").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(isDialog()).captureRoboImage(
            filePath = "src/test/screenshots/settings_theme_dialog_$suffix.png",
            roborazziOptions = roborazziOptions,
        )
    }
}
