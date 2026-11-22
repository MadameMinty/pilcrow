// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.pilcrowmd.domain.model.FontScaleRange
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Both size sliders span [FontScaleRange] in whole-percent stops, and a slider set to either end
 * reports exactly that end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsSizeSliderRangeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var previewScale: Float? = null
    private var editorScale: Float? = null

    private val isSlider = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    private fun show() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                    SettingsScreen(
                        previewFontScale = 1.0f,
                        onPreviewFontScaleChanged = { previewScale = it },
                        editorFontScale = 1.0f,
                        onEditorFontScaleChanged = { editorScale = it },
                        appVersion = "1.0.0",
                    )
                }
            }
        }
    }

    /** Sets slider [index] (0 = reading, 1 = edit) as an accessibility service would. */
    private fun setSlider(index: Int, value: Float) {
        composeRule.onAllNodes(isSlider)[index].performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        composeRule.waitForIdle()
    }

    @Test
    fun bothSlidersSpanTheRangeInWholePercentStops() {
        show()
        val sliders = composeRule.onAllNodes(isSlider).fetchSemanticsNodes()
        assertEquals("one slider per size control", 2, sliders.size)
        for (slider in sliders) {
            val info = slider.config[SemanticsProperties.ProgressBarRangeInfo]
            assertEquals(FontScaleRange.MIN..FontScaleRange.MAX, info.range)
            // 149 stops between the ends: 51%, 52% … 199%.
            assertEquals(149, info.steps)
        }
    }

    @Test
    fun readingSliderReachesBothEnds() {
        show()
        setSlider(0, FontScaleRange.MIN)
        assertEquals(0.5f, previewScale)
        setSlider(0, FontScaleRange.MAX)
        assertEquals(2.0f, previewScale)
    }

    @Test
    fun editSliderReachesBothEnds() {
        show()
        setSlider(1, FontScaleRange.MAX)
        assertEquals(2.0f, editorScale)
        setSlider(1, FontScaleRange.MIN)
        assertEquals(0.5f, editorScale)
    }

    @Test
    fun sliderSnapsToAWholePercentAndStaysInRange() {
        show()
        setSlider(0, 0.734f)
        assertEquals(0.73f, previewScale)
        setSlider(0, 1.876f)
        assertEquals(1.88f, previewScale)
        setSlider(0, 0.2f)
        assertEquals(0.5f, previewScale)
        setSlider(0, 3f)
        assertEquals(2.0f, previewScale)
    }
}
