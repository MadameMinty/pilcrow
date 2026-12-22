// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.screenshot

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.ui.components.SettingsScreen
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.ui.theme.withAccentHue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Settings > Theme > Hue at 180 degrees, in Dark and Light: the Hue row (rainbow track of the theme's
 * accent, thumb in the turned accent, Default shown) and every accent on the screen turned with it.
 * PIXEL goldens: look at the PNGs after a re-record (see [SettingsScreenshotTest]).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-night-xhdpi")
class SettingsHueScreenshotTest(private val themeMode: ThemeMode) {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // The Settings goldens' cross-OS tolerance.
    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.05f),
    )

    @Test
    fun settingsHue180() {
        val base = if (themeMode == ThemeMode.LIGHT) LightColorScheme else DarkColorScheme
        val scheme = base.withAccentHue(HUE)
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(scheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides scheme) {
                    SettingsScreen(themeMode = themeMode, appVersion = "1.0.0", accentHue = HUE)
                }
            }
        }
        drainMainLooper()
        composeRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/settings_hue_180_${themeMode.name.lowercase()}.png",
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

    companion object {
        private const val HUE = 180
        private const val MAX_DRAIN_PASSES = 50

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<ThemeMode> = listOf(ThemeMode.DARK, ThemeMode.LIGHT)
    }
}
