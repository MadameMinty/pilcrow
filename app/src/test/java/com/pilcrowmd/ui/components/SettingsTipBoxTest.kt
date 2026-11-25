// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** The tip box in the open About card: shown only when the screen is given a tip action, and what a tap does. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsTipBoxTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val tip = "Leave a tip (Ko-fi)"
    private var tips = 0

    private fun setSettings(withTip: Boolean) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                SettingsScreen(appVersion = "1.0.0", onLeaveTip = if (withTip) ({ tips++ }) else null)
            }
        }
    }

    @Test
    fun `the tip box is a button in the open About card, and a tap leaves a tip`() {
        setSettings(withTip = true)
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        composeRule.onNode(hasText(tip) and isButton, useUnmergedTree = false).performScrollTo().performClick()
        assertEquals(1, tips)
    }

    @Test
    fun `closing the About card hides the tip box`() {
        setSettings(withTip = true)
        // The card is one node; its title row is at the top. The middle may hold a link of its own.
        composeRule.onNodeWithText(app.getString(R.string.settings_about_title)).performScrollTo()
            .performTouchInput { click(Offset(centerX, TITLE_ROW_Y)) }
        composeRule.onNodeWithText(tip).assertDoesNotExist()
        assertEquals(0, tips)
    }

    @Test
    fun `with no tip action there is no tip box`() {
        setSettings(withTip = false)
        composeRule.onNodeWithText(tip).assertDoesNotExist()
    }

    @Test
    fun `leaving a tip opens the Ko-fi page in the browser`() {
        openTipPage(app)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://ko-fi.com/mmeminty", intent.data.toString())
    }

    @Test
    fun `with no browser the address is given in a toast`() {
        shadowOf(app).checkActivities(true)
        openTipPage(app)
        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals("No browser found. The address is ko-fi.com/mmeminty", ShadowToast.getTextOfLatestToast())
    }

    private companion object {
        /** Pixels below the card's top edge, inside its title row. */
        const val TITLE_ROW_Y = 60f
    }
}
