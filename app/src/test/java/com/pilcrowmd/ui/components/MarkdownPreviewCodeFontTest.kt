// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.graphics.Typeface
import android.os.Looper
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.RecyclerView
import com.pilcrowmd.R
import com.pilcrowmd.domain.markdown.FootnoteDefinitionBlock
import com.pilcrowmd.domain.markdown.ReaderModel
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import com.pilcrowmd.testing.readerModelFor
import com.pilcrowmd.ui.theme.CodeFont
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.NO_CODE_LIGATURES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * The code font chosen apart from the reading font, through the real reader composable: code blocks,
 * inline code and a footnote's code draw in it, prose in the reading font, and switching the code font
 * alone redraws the code, as does turning its ligatures off.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class MarkdownPreviewCodeFontTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fontSet = mutableStateOf(FontSets.of(FontSets.CLASSIC.id, CodeFonts.IBM_PLEX_MONO.id))
    private val ligatures = mutableStateOf(true)
    private lateinit var model: ReaderModel

    private fun show() {
        composeRule.setContent {
            val context = LocalContext.current
            val renderer = remember { warmedMarkwonRenderer(context) }
            model = remember { renderer.readerModelFor(CONTENT) }
            MarkdownPreview(
                model = model,
                renderer = renderer,
                mermaidRenderer = NullMermaidRenderer,
                fontSet = fontSet.value,
                codeLigatures = ligatures.value,
            )
        }
        drain()
    }

    private fun drain() {
        repeat(DRAIN_PASSES) {
            composeRule.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun face(res: Int): Typeface = ResourcesCompat.getFont(composeRule.activity, res)!!

    private fun findList(view: View): RecyclerView? = when (view) {
        is RecyclerView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findList(view.getChildAt(it)) }
        else -> null
    }

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    /** The typeface [word] is measured with in the first text view under [root] that shows it, after its spans. */
    private fun faceOf(root: View, word: String): Typeface? = paintOf(root, word).typeface

    /** The font features [word] is measured with, as [faceOf] finds it: null for the font's defaults. */
    private fun featuresOf(root: View, word: String): String? = paintOf(root, word).fontFeatureSettings

    private fun paintOf(root: View, word: String): TextPaint {
        val view = textViews(root).firstOrNull { word in it.text }
        assertNotNull("\"$word\" is on screen", view)
        // Robolectric's copy constructor may leave the typeface behind, so it is copied by hand.
        val paint = TextPaint(view!!.paint).apply {
            typeface = view.paint.typeface
            fontFeatureSettings = view.paint.fontFeatureSettings
        }
        val at = view.text.indexOf(word)
        (view.text as? Spanned)?.getSpans(at, at + 1, MetricAffectingSpan::class.java)
            ?.forEach { it.updateMeasureState(paint) }
        return paint
    }

    private fun list(): RecyclerView = findList(composeRule.activity.window.decorView)!!

    private fun assertReader(code: CodeFont, fonts: FontSet) {
        val list = list()
        assertSame("code block in ${code.id}", face(code.regular), faceOf(list, "answer"))
        assertSame("inline code in ${code.id}", face(code.regular), faceOf(list, "launch"))
        assertSame("prose in the reading font", face(fonts.readingRegular), faceOf(list, "Call"))
    }

    @Test
    fun `the reader draws code in the chosen code font and prose in the reading font`() {
        show()
        assertReader(CodeFonts.IBM_PLEX_MONO, fontSet.value)
    }

    @Test
    fun `switching only the code font redraws the reader's code`() {
        show()
        composeRule.runOnIdle { fontSet.value = FontSets.of(FontSets.CLASSIC.id, CodeFonts.JETBRAINS_MONO.id) }
        drain()
        assertReader(CodeFonts.JETBRAINS_MONO, fontSet.value)

        composeRule.runOnIdle { fontSet.value = FontSets.of(FontSets.CLASSIC.id, CodeFonts.IBM_PLEX_MONO.id) }
        drain()
        assertReader(CodeFonts.IBM_PLEX_MONO, fontSet.value)
    }

    @Test
    fun `a footnote's code draws in the chosen code font`() {
        show()
        val index = model.blocks.indexOfFirst { it is FootnoteDefinitionBlock }

        @Suppress("UNCHECKED_CAST")
        val handler = list().getTag(R.id.footnote_tap_handler) as (Int) -> Unit
        composeRule.runOnIdle { handler(index) }
        drain()

        val sheet = ShadowDialog.getLatestDialog()
        assertNotNull("the footnote sheet is open", sheet)
        assertSame(face(CodeFonts.IBM_PLEX_MONO.regular), faceOf(sheet.window!!.decorView, "noted"))
    }

    @Test
    fun `turning code ligatures off redraws the reader's code without them, footnotes too`() {
        show()
        composeRule.runOnIdle { ligatures.value = false }
        drain()
        assertEquals("code block", NO_CODE_LIGATURES, featuresOf(list(), "answer"))
        assertEquals("inline code", NO_CODE_LIGATURES, featuresOf(list(), "launch"))
        assertNull("prose keeps its features", featuresOf(list(), "Call"))
        assertSame("the code font stays", face(CodeFonts.IBM_PLEX_MONO.regular), faceOf(list(), "answer"))

        @Suppress("UNCHECKED_CAST")
        val handler = list().getTag(R.id.footnote_tap_handler) as (Int) -> Unit
        composeRule.runOnIdle { handler(model.blocks.indexOfFirst { it is FootnoteDefinitionBlock }) }
        drain()
        assertEquals(
            "footnote code",
            NO_CODE_LIGATURES,
            featuresOf(ShadowDialog.getLatestDialog().window!!.decorView, "noted"),
        )

        composeRule.runOnIdle { ligatures.value = true }
        drain()
        assertNull("on again", featuresOf(list(), "answer"))
        assertNull("on again", featuresOf(list(), "launch"))
    }

    private companion object {
        const val CONTENT = "```kotlin\nval answer = 42\n```\n\nCall `launch()` now[^1].\n\n[^1]: See `noted()` here.\n"
        const val DRAIN_PASSES = 5
    }
}
