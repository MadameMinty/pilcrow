// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import android.util.TypedValue
import android.view.View
import android.widget.TextView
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
import androidx.core.content.res.ResourcesCompat
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.ui.theme.PilcrowTypography
import com.pilcrowmd.ui.theme.PreviewLineHeightMultiplier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The size samples under the text size sliders are whole at 100%, in every font set: neither ends in
 * an ellipsis, the reading sample is one line, and the longer code sample is one on a wide phone.
 * A wrapped reading sample has its lines as far apart as Read mode. Each is read from its Text.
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

    /** The code sample is 40 characters: one line from about 400 dp of screen, two whole lines below. */
    private fun assertCodeSampleWrapsWhole(maxLines: Int) {
        show()
        val layout = layoutOf(CODE_SAMPLE)
        assertTrue("${layout.lineCount} lines", layout.lineCount <= maxLines)
        assertEquals(CODE_SAMPLE.length, layout.getLineEnd(layout.lineCount - 1))
        assertTrue("cut off", (0 until layout.lineCount).none { layout.isLineEllipsized(it) })
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi", fontScale = 1.0f)
    fun theCodeSampleWrapsWholeOnA360dpScreen() = assertCodeSampleWrapsWhole(maxLines = 2)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi", fontScale = 1.0f)
    fun theCodeSampleFitsOneLineOnA411dpScreen() = assertCodeSampleWrapsWhole(maxLines = 1)

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = LARGER_SYSTEM_FONT)
    fun theCodeSampleWrapsWholeOnA384dpScreenWithLargerSystemFont() = assertCodeSampleWrapsWhole(maxLines = 2)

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

    /** The baseline-to-baseline distance of a TextView set up as Read mode's prose, at the sample's size and width. */
    private fun readerLinePitch(set: FontSet, sizeSp: Float, widthPx: Int): Int {
        val context = composeRule.activity
        val view = TextView(context).apply {
            typeface = ResourcesCompat.getFont(context, set.readingRegular)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setLineSpacing(0f, PreviewLineHeightMultiplier)
            // Off so the first line carries no font padding; the pitch between lines is the same either way.
            includeFontPadding = false
            text = READING_SAMPLE
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        assertTrue("the reference wraps", view.layout.lineCount > 1)
        return view.layout.getLineBaseline(1) - view.layout.getLineBaseline(0)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi", fontScale = 1.0f)
    fun theWrappedReadingSampleIsLineSpacedAsReadMode() = assertLineSpacedAsReadMode()

    @Test
    @Config(qualifiers = "w384dp-h832dp-night-xxxhdpi", fontScale = LARGEST_SYSTEM_FONT)
    fun theWrappedReadingSampleIsLineSpacedAsReadModeAtTheLargestSystemFont() = assertLineSpacedAsReadMode()

    private fun assertLineSpacedAsReadMode() {
        previewScale = LARGEST_SCALE
        show()
        val off = FontSets.ALL.mapNotNull { set ->
            fontSetId = set.id
            composeRule.waitForIdle()
            val layout = layoutOf(READING_SAMPLE)
            assertTrue("${set.id}: the sample wraps", layout.lineCount > 1)
            val pitch = (layout.getLineBaseline(1) - layout.getLineBaseline(0)).roundToInt()
            val reader =
                readerLinePitch(set, PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * LARGEST_SCALE, layout.size.width)
            "${set.id}: sample ${pitch}px, Read mode ${reader}px".takeIf { abs(pitch - reader) > 1 }
        }
        assertEquals("line spacing differs from Read mode", emptyList<String>(), off)
    }

    private companion object {
        const val LARGEST_SCALE = 1.6f

        const val READING_SAMPLE = "Sphinx of black quartz, judge my vow!"
        const val CODE_SAMPLE = "let answer = (42 + 0); // <- & question?"

        /** One step up from the default system font size. */
        const val LARGER_SYSTEM_FONT = 1.15f

        /** Android's largest system font size; the sp to px conversion is non-linear up there. */
        const val LARGEST_SYSTEM_FONT = 2.0f
    }
}
