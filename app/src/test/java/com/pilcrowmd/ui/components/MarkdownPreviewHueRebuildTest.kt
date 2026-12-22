// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.components

import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import com.pilcrowmd.storage.ScrollAnchor
import com.pilcrowmd.testing.readerModelFor
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.ui.theme.withAccentHue
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Settings > Theme > Hue: the reader's blocks bake the accent in (the `<details>` chevron, footnote
 * markers), so a new hue builds a new adapter, as a new theme does; the same hue keeps the one it has.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class MarkdownPreviewHueRebuildTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun drain() {
        repeat(DRAIN_PASSES) {
            composeRule.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun findList(view: View): RecyclerView? = when (view) {
        is RecyclerView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findList(view.getChildAt(it)) }
        else -> null
    }

    private val list get() = findList(composeRule.activity.window.decorView)!!

    @Test
    fun `a new hue rebuilds the reader, the same hue does not`() {
        // Referential, so an equal copy still recomposes the reader.
        val scheme = mutableStateOf(DarkColorScheme, referentialEqualityPolicy())
        composeRule.setContent {
            val context = LocalContext.current
            val renderer = remember { warmedMarkwonRenderer(context) }
            val model = remember { renderer.readerModelFor(TEXT) }
            CompositionLocalProvider(LocalMDColors provides scheme.value) {
                Box(Modifier.height(BOX_DP.dp)) {
                    MarkdownPreview(
                        model = model,
                        renderer = renderer,
                        mermaidRenderer = NullMermaidRenderer,
                        scrollPosition = ScrollAnchor(0, 0),
                        documentUri = Uri.parse("content://t/hue.md"),
                    )
                }
            }
        }
        drain()
        val green = list.adapter!!

        composeRule.runOnIdle { scheme.value = DarkColorScheme.copy() }
        drain()
        assertSame("the same colors keep the adapter", green, list.adapter)

        composeRule.runOnIdle { scheme.value = DarkColorScheme.withAccentHue(180) }
        drain()
        assertNotSame("a new hue rebuilds the adapter", green, list.adapter)
    }

    private companion object {
        const val TEXT = "Text with a note.[^1]\n\n<details><summary>More</summary>\n\nHidden.\n\n</details>\n\n" +
            "[^1]: The note."
        const val BOX_DP = 400
        const val DRAIN_PASSES = 5
    }
}
