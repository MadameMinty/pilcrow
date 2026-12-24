// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pilcrowmd.domain.reading.ReadingView
import com.pilcrowmd.rendering.documentOverflowsViewport
import com.pilcrowmd.viewmodel.ReadingReporter
import io.github.rosemoe.sora.event.LayoutStateChangeEvent
import io.github.rosemoe.sora.event.ScrollEvent
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.subscribeAlways

/**
 * F66: tells [reporter] what [view] shows of its document. Looked at before every frame is drawn, so
 * late layouts, flings and restored positions are all seen as the user sees them, and nothing else is.
 */
internal abstract class ReadingWatch(private val view: View, private val reporter: () -> ReadingReporter?) {

    private val onFrame = ViewTreeObserver.OnPreDrawListener {
        look()
        true
    }
    private val onAttach = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(onFrame)

        override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(onFrame)
    }

    // Where the user began to scroll, until it has moved from there or the scroll ended.
    private var from: Any? = null
    private var fromFor: ReadingReporter? = null

    fun start() {
        view.addOnAttachStateChangeListener(onAttach)
        if (view.isAttachedToWindow) onAttach.onViewAttachedToWindow(view)
    }

    fun stop() {
        view.removeOnAttachStateChangeListener(onAttach)
        onAttach.onViewDetachedFromWindow(view)
    }

    /** The user is about to scroll, or asked for a jump: the next move is theirs. */
    fun userScrolls() {
        val to = reporter()
        if (from != null && fromFor === to) return
        from = place()
        fromFor = to
    }

    fun userScrollEnded() {
        look()
        from = null
    }

    private fun look() {
        val to = reporter() ?: return
        if (from != null && (fromFor !== to || place() != from)) {
            if (fromFor === to) to.onUserScroll()
            from = null
        }
        if (view.height > 0) measure()?.let(to::onView)
    }

    /** Where the document is scrolled to; two places are compared, never read. */
    protected abstract fun place(): Any

    /** Null while there is nothing to measure. */
    protected abstract fun measure(): ReadingView?
}

/** Read. The end is the bottom of the last block's text; the free lines below it do not count. */
internal class ReaderWatch(private val list: RecyclerView, reporter: () -> ReadingReporter?) :
    ReadingWatch(list, reporter) {

    // How far the end is below the screen while the last block is not laid out: from where it last was,
    // and how far the list scrolled since. Null (unknown) after a jump, which reports no distance.
    private var distance: Int? = null

    init {
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                distance = if (dx == 0 && dy == 0) null else distance?.minus(dy)
            }

            // A drag, a fling, a glide to a heading, and TalkBack's and the keyboard's scrolling.
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) userScrollEnded() else userScrolls()
            }
        })
        list.setOnGenericMotionListener { _, event ->
            if (event.action == MotionEvent.ACTION_SCROLL) userScrolls()
            false
        }
    }

    override fun place(): Any = list.currentScrollAnchor()

    override fun measure(): ReadingView? {
        val last = (list.adapter?.itemCount ?: 0) - 1
        if (last < 0 || list.childCount == 0 || list.hasPendingAdapterUpdates()) return null
        val block = (list.layoutManager as? LinearLayoutManager)?.findViewByPosition(last)
        if (block != null) distance = block.bottom - block.paddingBottom - (list.height - list.paddingBottom)
        val below = distance ?: estimate()
        return ReadingView(
            // A last block that is not laid out is not on the screen, whatever the sums say.
            distance = if (block == null) below.coerceAtLeast(1) else below,
            viewport = list.height,
            fits = !documentOverflowsViewport(list),
        )
    }

    // The list's own guess, from the average height of the blocks laid out.
    private fun estimate(): Int = list.computeVerticalScrollRange() - list.computeVerticalScrollOffset() - list.height
}

/** Edit. The end is the last line with text; Sora scrolls half a screen past it. */
internal class EditorWatch(private val editor: CodeEditor, reporter: () -> ReadingReporter?) :
    ReadingWatch(editor, reporter) {

    // Sora wraps long lines on another thread; until it is done its rows are not the real ones.
    private var wrapping = false
    private var key: List<Int>? = null
    private var last: ReadingView? = null

    private val receipts = listOf(
        editor.subscribeAlways<LayoutStateChangeEvent> {
            wrapping = it.isLayoutBusy
            key = null
        },
        editor.subscribeAlways<ScrollEvent> {
            val byUser = it.cause == ScrollEvent.CAUSE_USER_DRAG || it.cause == ScrollEvent.CAUSE_USER_FLING
            // Sora's own scrollBy(0, 0) also reports a drag; one that went nowhere.
            if (byUser && it.endY != it.startY) reporter()?.onUserScroll()
        },
    )

    fun end() {
        receipts.forEach { it.unsubscribe() }
        stop()
    }

    override fun place(): Any = editor.offsetY

    override fun measure(): ReadingView? {
        if (wrapping) return null
        val now = listOf(editor.offsetY, editor.height, editor.layout.layoutHeight, editor.text.length)
        if (now == key) return last
        val end = lastTextBottom()
        return ReadingView(end - (editor.offsetY + editor.height), editor.height, fits = end <= editor.height).also {
            key = now
            last = it
        }
    }

    private fun lastTextBottom(): Int {
        val text = editor.text
        var line = text.lineCount - 1
        while (line > 0 && text.getLine(line).isBlank()) line--
        val row = if (editor.isWordwrap) {
            editor.layout.getRowIndexForPosition(text.getCharIndex(line, text.getColumnCount(line)))
        } else {
            line
        }
        return editor.getRowBottom(row)
    }
}

/** Hybrid. The end is the last line with text; the box has room below it. */
@SuppressLint("ClickableViewAccessibility") // Only listens: the scroller handles every touch itself.
internal class HybridWatch(
    private val scroller: HybridScroller,
    private val box: HybridEditText,
    reporter: () -> ReadingReporter?,
) : ReadingWatch(scroller, reporter) {

    init {
        // The scroller gets a move only once it has taken the drag from the box.
        scroller.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> userScrolls()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> userScrollEnded()
            }
            false
        }
        scroller.setOnGenericMotionListener { _, event ->
            if (event.action == MotionEvent.ACTION_SCROLL) userScrolls()
            false
        }
        scroller.onThumbHeld = { held -> if (held) userScrolls() else userScrollEnded() }
        scroller.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                if (action in SCROLL_ACTIONS) userScrolls()
                return super.performAccessibilityAction(host, action, args)
            }
        }
    }

    override fun place(): Any = scroller.scrollY

    override fun measure(): ReadingView? {
        val layout = box.layout ?: return null
        val text = box.text ?: return null
        val end = text.indexOfLast { !it.isWhitespace() }.coerceAtLeast(0)
        val bottom = box.top + box.totalPaddingTop + layout.getLineBottom(layout.getLineForOffset(end))
        val height = scroller.height
        return ReadingView(bottom - (scroller.scrollY + height), height, fits = bottom <= height)
    }

    private companion object {
        val SCROLL_ACTIONS = setOf(
            AccessibilityAction.ACTION_SCROLL_FORWARD.id,
            AccessibilityAction.ACTION_SCROLL_BACKWARD.id,
            AccessibilityAction.ACTION_SCROLL_DOWN.id,
            AccessibilityAction.ACTION_SCROLL_UP.id,
        )
    }
}
