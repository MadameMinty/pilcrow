// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import com.pilcrowmd.domain.reading.ReadingView
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.rendering.scrollToDocumentEnd
import com.pilcrowmd.rendering.warmedMarkwonRenderer
import com.pilcrowmd.storage.ScrollAnchor
import com.pilcrowmd.testing.readerModelFor
import com.pilcrowmd.viewmodel.DocumentId
import com.pilcrowmd.viewmodel.ReadingReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** F66: what each mode reports of its document: the end, notes that fit, and only the user's own scrolling. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ReadingWatchTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Reports : ReadingReporter {
        val views = mutableListOf<ReadingView>()
        var scrolls = 0

        override fun onView(view: ReadingView) {
            views += view
        }

        override fun onUserScroll() {
            scrolls++
        }
    }

    private val reports = Reports()
    private val last get() = reports.views.last()

    private val long = (0 until 80).joinToString("\n\n") { "Paragraph $it." }
    private val short = "One paragraph."

    private fun settle() = repeat(SETTLE_STEPS) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SETTLE_STEP_MILLIS))
        // Robolectric draws no frame for a scroll alone, as a device does.
        compose.runOnUiThread { compose.activity.window.decorView.viewTreeObserver.dispatchOnPreDraw() }
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { Box(Modifier.height(400.dp)) { content() } }
        settle()
    }

    private inline fun <reified T : View> find(): T =
        compose.activity.window.decorView.tree().filterIsInstance<T>().first()

    private fun View.tree(): Sequence<View> = sequence {
        yield(this@tree)
        if (this@tree is ViewGroup) (0 until childCount).forEach { yieldAll(getChildAt(it).tree()) }
    }

    private fun onUi(action: () -> Unit) {
        compose.runOnUiThread(action)
        settle()
    }

    private fun swipeUp() {
        compose.onRoot().performTouchInput { swipeUp(startY = 900f, endY = 300f) }
        settle()
    }

    // ── Read ──────────────────────────────────────────────────────────────────────────────────

    private var text by mutableStateOf("")
    private var reporter by mutableStateOf<ReadingReporter>(reports)
    private var jump by mutableStateOf(0)

    private fun read(content: String, at: ScrollAnchor = ScrollAnchor()) {
        text = content
        show {
            val context = LocalContext.current
            val renderer = remember { warmedMarkwonRenderer(context) }
            MarkdownPreview(
                model = remember(text) { renderer.readerModelFor(text) },
                renderer = renderer,
                mermaidRenderer = NullMermaidRenderer,
                scrollPosition = at,
                jumpPosition = 40,
                jumpSeq = jump,
                documentKey = text,
                reading = reporter,
            )
        }
    }

    @Test
    fun readReportsALongNoteAtItsTop() {
        read(long)
        assertFalse(last.endShown)
        assertFalse(last.nearEnd)
        assertFalse(last.fits)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun readReportsANoteThatFits() {
        read(short)
        assertTrue(last.fits)
        assertTrue(last.endShown)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun readRestoredAtItsEndIsNotAScroll() {
        read(long, at = ScrollAnchor(79, 0))
        assertTrue(last.endShown)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun readJumpedToTheBottomShowsTheEndAboveTheFreeLines() {
        read(long)
        val list = find<RecyclerView>()
        onUi { scrollToDocumentEnd(list) }
        assertTrue("the free lines below the end remain", list.canScrollVertically(1))
        assertTrue(last.endShown)
    }

    @Test
    fun readMeasuresTheWayBackFromTheEnd() {
        read(long)
        val list = find<RecyclerView>()
        onUi { scrollToDocumentEnd(list) }
        val step = list.height / 4
        repeat(3) { onUi { list.scrollBy(0, -step) } }
        assertFalse(last.endShown)
        assertTrue("three quarters of a screen up: ${last.distance}", last.nearEnd)
        repeat(2) { onUi { list.scrollBy(0, -step) } }
        assertFalse("a screen and a quarter up: ${last.distance}", last.nearEnd)
    }

    @Test
    fun readReportsADragAndAJumpTheUserAskedFor() {
        read(long)
        swipeUp()
        assertEquals(1, reports.scrolls)
        jump = 1
        settle()
        assertEquals(2, reports.scrolls)
    }

    @Test
    fun readReportsNoScrollForADragThatMovesNothing() {
        read(short)
        swipeUp()
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun readOfAnotherDocumentReportsToItsOwn() {
        read(long, at = ScrollAnchor(79, 0))
        val next = Reports()
        compose.runOnUiThread {
            text = long.replace("Paragraph", "Sentence")
            reporter = next
        }
        settle()
        val before = reports.views.size
        settle()
        assertEquals(before, reports.views.size)
        assertTrue(next.views.isNotEmpty())
        assertEquals(0, next.scrolls)
    }

    // ── Hybrid ────────────────────────────────────────────────────────────────────────────────

    private fun hybrid(content: String, caret: Int = 0) {
        val box = HybridEditText(compose.activity)
        show {
            HybridEditor(
                content = content,
                onContentChange = {},
                editor = box,
                initialCursor = caret,
                documentId = remember { DocumentId.mint() },
                reading = reports,
            )
        }
    }

    @Test
    fun hybridReportsTopAndEndAndNoScrollForALanding() {
        hybrid(long)
        assertFalse(last.endShown)
        assertFalse(last.fits)
        val scroller = find<HybridScroller>()
        onUi { scroller.scrollTo(0, scroller.getChildAt(0).height) }
        assertTrue(last.endShown)
        assertTrue("the room below the text does not count", last.distance < 0)
        onUi { scroller.scrollBy(0, -scroller.height) }
        assertTrue(last.nearEnd)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun hybridOpenedAtItsEndIsNotAScroll() {
        hybrid(long, caret = long.length)
        assertTrue(last.endShown)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun hybridReportsANoteThatFitsWhateverBlankLinesFollow() {
        hybrid(short + "\n".repeat(60))
        assertTrue(last.fits)
        assertTrue(last.endShown)
    }

    @Test
    fun hybridReportsADrag() {
        hybrid(long)
        swipeUp()
        assertTrue(find<HybridScroller>().scrollY > 0)
        assertTrue(reports.scrolls > 0)
    }

    // ── Edit ──────────────────────────────────────────────────────────────────────────────────

    private val editor by lazy { AccessibleCodeEditor(compose.activity) }

    private fun edit(content: String, caret: Int = 0) {
        val box = editor
        show {
            MarkdownEditor(
                content = content,
                onContentChange = {},
                codeEditorInstance = box,
                initialCursor = caret,
                documentId = remember { DocumentId.mint() },
                reading = reports,
            )
        }
        // Sora wraps on its own thread.
        repeat(WRAP_WAITS) {
            Thread.sleep(WRAP_WAIT_MILLIS)
            settle()
        }
    }

    @Test
    fun editReportsTopAndEndAndNoScrollForALanding() {
        edit(long)
        assertFalse(last.endShown)
        assertFalse(last.fits)
        onUi { editor.revealLineInMiddle(158) }
        assertTrue(last.endShown)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun editOpenedAtItsEndIsNotAScroll() {
        edit(long, caret = long.length)
        assertTrue(last.endShown)
        assertEquals(0, reports.scrolls)
    }

    @Test
    fun editReportsANoteThatFitsWhateverBlankLinesFollow() {
        edit(short + "\n".repeat(60))
        assertTrue(last.fits)
        assertTrue(last.endShown)
    }

    @Test
    fun editReportsADrag() {
        edit(long)
        swipeUp()
        assertTrue(reports.scrolls > 0)
    }

    @Test
    fun editStopsReportingWhenItLeavesTheScreen() {
        var shown by mutableStateOf(true)
        val box = editor
        show {
            if (shown) {
                MarkdownEditor(content = long, onContentChange = {}, codeEditorInstance = box, reading = reports)
            }
        }
        shown = false
        settle()
        val before = reports.views.size
        onUi { compose.activity.setContentView(box) }
        assertEquals(before, reports.views.size)
    }

    private companion object {
        const val SETTLE_STEPS = 6
        const val SETTLE_STEP_MILLIS = 200L
        const val WRAP_WAITS = 5
        const val WRAP_WAIT_MILLIS = 20L
    }
}
