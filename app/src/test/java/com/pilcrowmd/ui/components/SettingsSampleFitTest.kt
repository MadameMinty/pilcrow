// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The size samples under the text size sliders fit their line at 100%, in every font set: neither
 * ends in an ellipsis. Each is read from its Text's own [TextLayoutResult].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsSampleFitTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var fontSetId by mutableStateOf(FontSets.ALL.first().id)
    private var previewScale by mutableStateOf(1f)

    private fun show() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(DarkColorScheme.primaryBackground)) {
                CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                    SettingsScreen(fontSetId = fontSetId, previewFontScale = previewScale, appVersion = "1.0.0")
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    private fun assertFitsInEveryFontSet(sample: String) {
        show()
        val cut = FontSets.ALL.mapNotNull { set ->
            fontSetId = set.id
            composeRule.waitForIdle()
            val layout = layoutOf(sample)
            val needs = layout.multiParagraph.intrinsics.maxIntrinsicWidth
            "${set.id} needs ${needs}px, has ${layout.size.width}px"
                .takeIf { layout.lineCount != 1 || layout.isLineEllipsized(0) }
        }
        assertEquals("'$sample' is cut off", emptyList<String>(), cut)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi", fontScale = 1.0f)
    fun theEditSampleFitsA360dpScreen() = assertFitsInEveryFontSet(EDIT_SAMPLE)

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = LARGER_SYSTEM_FONT)
    fun theEditSampleFitsA384dpScreenWithLargerSystemFont() = assertFitsInEveryFontSet(EDIT_SAMPLE)

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = 1.0f)
    fun theReadingSampleFitsA384dpScreen() = assertFitsInEveryFontSet(READING_SAMPLE)

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = LARGER_SYSTEM_FONT)
    fun theReadingSampleWrapsWholeAtTheLargestSize() {
        previewScale = LARGEST_SCALE
        show()
        val cut = FontSets.ALL.mapNotNull { set ->
            fontSetId = set.id
            composeRule.waitForIdle()
            val layout = layoutOf(READING_SAMPLE)
            set.id.takeIf { (0 until layout.lineCount).any { layout.isLineEllipsized(it) } }
        }
        assertEquals("the sample is cut off in", emptyList<String>(), cut)
    }

    private companion object {
        const val LARGEST_SCALE = 1.6f

        const val READING_SAMPLE = "Sphinx of black quartz, judge my vow!"
        const val EDIT_SAMPLE = "val sample = 42"

        /** One step up from the default system font size. */
        const val LARGER_SYSTEM_FONT = 1.15f
    }
}
