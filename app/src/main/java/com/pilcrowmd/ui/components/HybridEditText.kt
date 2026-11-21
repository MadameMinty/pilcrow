// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.Spannable
import android.text.Spanned
import android.text.TextPaint
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LineBackgroundSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.Log
import android.util.TypedValue
import android.view.View
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.ui.graphics.toArgb
import com.pilcrowmd.domain.editor.HybridStyle
import com.pilcrowmd.domain.editor.HybridStyler
import com.pilcrowmd.domain.editor.StyleRun
import com.pilcrowmd.domain.editor.TextHistory
import com.pilcrowmd.domain.markdown.FormatAction
import com.pilcrowmd.domain.markdown.ListContinuation
import com.pilcrowmd.domain.markdown.MarkdownFormatting
import com.pilcrowmd.ui.theme.HybridColors
import com.pilcrowmd.ui.theme.PilcrowTypography

/** Everything the Hybrid editor needs to draw a text: colours, typefaces and the heading scale. */
@Suppress("LongParameterList") // One per thing the text is drawn with; a bag of values, not a call.
class HybridLook(
    val colors: HybridColors,
    val textColor: Int,
    val codeTextColor: Int,
    val inlineCodeBackground: Int,
    val codeBlockBackground: Int,
    val reading: Typeface,
    val readingBold: Typeface,
    val mono: Typeface,
    /** H1 to H6 as multiples of the body size. */
    val headingScale: FloatArray,
)

/**
 * The Hybrid editor (see [com.pilcrowmd.domain.model.ViewMode.HYBRID]): Android's own text box,
 * with the text styled the way its Markdown says ([HybridStyler]) and every symbol left in place.
 * A platform `EditText` rather than Sora because only it lays out mixed sizes and typefaces.
 *
 * It does three things Sora does for the source editor:
 * - undo and redo ([TextHistory]), since an EditText has none to speak of;
 * - the CRLF fold on every insertion (M-353): a pasted "\r\n" becomes "\n", like Sora's commitText;
 * - Enter continuing a list ([ListContinuation], M-168), as one undo step with the newline.
 *
 * Styles are refreshed for the lines an edit touched, plus one line each side (a setext underline
 * styles the line above). A touched fence, or the first line (front matter), refreshes to the end.
 */
@Suppress("TooManyFunctions") // The platform's overrides plus one history, one styler and one reveal API.
class HybridEditText(context: Context) : AppCompatEditText(context) {

    private val history = TextHistory()

    // A change that is not the user's: an undo, a redo. Recorded by nobody; everything else happens.
    private var applying = false

    // A whole new text going in: no history, no report, and the styles come once at the end.
    private var loading = false

    private var watcherDepth = 0
    private var pendingStart = 0
    private var pendingBefore: String = ""
    private var pendingAfter: String = ""

    var look: HybridLook? = null
        set(value) {
            if (field === value) return
            field = value
            if (value != null) {
                typeface = value.reading
                text?.let { restyle(it, 0, it.length) }
            }
        }

    private var bodySizeSp = 0f

    /** The body text size in sp; headings and code scale from it. A no-op for the size already set. */
    fun setBodySize(sp: Float) {
        if (kotlin.math.abs(bodySizeSp - sp) < SIZE_EPSILON) return
        bodySizeSp = sp
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    /** The file's text after a change, the user's or an undo's. */
    var onFileTextChanged: ((String) -> Unit)? = null

    /** The caret's offset after it moved, for any reason but a text load. */
    var onCaretChanged: ((Int) -> Unit)? = null

    /** The history has a different answer to [canUndo] or [canRedo]. */
    var onHistoryChanged: (() -> Unit)? = null

    val canUndo: Boolean get() = history.canUndo
    val canRedo: Boolean get() = history.canRedo

    init {
        filters = arrayOf(InputFilter { source, start, end, _, _, _ -> foldCrlf(source, start, end) })
        addTextChangedListener(Watcher())
    }

    /** Shows [fileText], with its styles, and forgets the history: it is another text. */
    fun setFileText(fileText: String) {
        loading = true
        try {
            setText(fileText)
        } finally {
            loading = false
        }
        history.clear()
        text?.let { restyle(it, 0, it.length) }
        onHistoryChanged?.invoke()
    }

    fun fileText(): String = text?.toString().orEmpty()

    /** Whether the box holds exactly [fileText], without building a String when the lengths differ. */
    fun holdsFileText(fileText: String): Boolean {
        val current = text ?: return fileText.isEmpty()
        return current.length == fileText.length && current.toString() == fileText
    }

    fun undo() = applyStep(history.undo())

    fun redo() = applyStep(history.redo())

    private fun applyStep(change: TextHistory.Change?) {
        val editable = text ?: return
        if (change == null) return
        val end = change.start + change.before.length
        if (end > editable.length || editable.subSequence(change.start, end).toString() != change.before) {
            // The history and the text disagree: a change got past the watcher. Start over, never corrupt.
            Log.w(TAG, "history out of step with the text; cleared")
            history.clear()
            onHistoryChanged?.invoke()
            return
        }
        applying = true
        try {
            editable.replace(change.start, end, change.after)
        } finally {
            applying = false
        }
        setSelection(change.start + change.after.length)
        onHistoryChanged?.invoke()
    }

    /** A formatting-bar button (M-217): the rules of [MarkdownFormatting], as one undo step. */
    fun applyFormat(action: FormatAction) {
        val editable = text ?: return
        val result = MarkdownFormatting.apply(editable, selectionStart, selectionEnd, action)
        if (result.replacements.isEmpty()) return
        history.group({ editable }) {
            // Last to first, so each replacement's offsets are still those of the text it was made for.
            result.replacements.asReversed().forEach { r -> editable.replace(r.start, r.end, r.text) }
        }
        val length = editable.length
        setSelection(result.selectionStart.coerceIn(0, length), result.selectionEnd.coerceIn(0, length))
        revealSelection()
    }

    /** Selects `[start, end)` and scrolls it into view (a search match). */
    fun selectAndReveal(start: Int, end: Int) {
        val length = text?.length ?: return
        setSelection(start.coerceIn(0, length), end.coerceIn(0, length))
        revealSelection()
    }

    /**
     * Jumps to a heading from the Contents panel. The same string match as
     * [EditorController.scrollToHeading], with the same known limitation: the first occurrence wins.
     */
    fun scrollToHeading(level: Int, headingText: String, content: String) {
        val offset = content.indexOf("#".repeat(level) + " " + headingText)
        if (offset >= 0) revealInMiddle(offset)
    }

    /**
     * Puts the caret at [offset] and brings its line to the middle of the scroller holding this box
     * (the box itself is as tall as its text; [HybridEditor] puts it in a ScrollView).
     */
    fun revealInMiddle(offset: Int) {
        val length = text?.length ?: return
        val at = offset.coerceIn(0, length)
        setSelection(at)
        post {
            val layout = layout ?: return@post
            val scroller = parent as? View ?: return@post
            val lineTop = top + layout.getLineTop(layout.getLineForOffset(at)) + totalPaddingTop
            // A ScrollView clamps scrollTo to its content on its own.
            scroller.scrollTo(0, (lineTop - scroller.height / 2).coerceAtLeast(0))
        }
    }

    /** Asks the scroller for the selection's line, the way the platform does for a focused caret. */
    private fun revealSelection() {
        post {
            val layout = layout ?: return@post
            val line = layout.getLineForOffset(selectionEnd.coerceIn(0, length()))
            val top = layout.getLineTop(line) + totalPaddingTop
            val rect = Rect(0, top, width, layout.getLineBottom(line) + totalPaddingTop)
            requestRectangleOnScreen(rect)
        }
    }

    /**
     * The platform decides whether long-press may select only when the text or layout changes, and
     * says no to a box outside a window. This box gets its text while detached (a document opened,
     * Read to Hybrid) and keeps its layout on re-attach, so it decides again here. A cursor toggle is
     * the public call that re-runs that decision.
     */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isCursorVisible) {
            isCursorVisible = false
            isCursorVisible = true
        }
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (!loading) onCaretChanged?.invoke(selStart)
    }

    private inner class Watcher : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
            if (loading) return
            pendingStart = start
            pendingBefore = s.subSequence(start, start + count).toString()
        }

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            if (loading) return
            pendingAfter = s.subSequence(start, start + count).toString()
        }

        override fun afterTextChanged(s: Editable) {
            if (loading) return
            val start = pendingStart
            val before = pendingBefore
            val after = pendingAfter
            watcherDepth++
            try {
                if (!applying) history.record(start, before, after)
                val enter = !applying && before.isEmpty() && after == "\n"
                if (enter) continueList(s, start)
                restyle(s, start, start + after.length)
            } finally {
                watcherDepth--
            }
            if (watcherDepth == 0) {
                onFileTextChanged?.invoke(s.toString())
                onHistoryChanged?.invoke()
            }
        }
    }

    /** Enter at [newline] (where the "\n" now sits): the next list marker, or the end of the list. */
    private fun continueList(s: Editable, newline: Int) {
        val lineStart = s.lastIndexOf('\n', newline - 1) + 1
        val line = s.substring(lineStart, newline)
        val above = if (lineStart == 0) emptySequence() else s.subSequence(0, lineStart - 1).splitToSequence('\n')
        val action = ListContinuation.onEnter(line, newline - lineStart, above) ?: return
        // With the newline itself: one undo takes back the Enter and the marker it brought.
        history.group({ s }, withLast = true) {
            when (action) {
                is ListContinuation.Action.Continue -> s.insert(newline + 1, action.insertText.removePrefix("\n"))
                is ListContinuation.Action.EndList -> s.delete(lineStart + action.deleteStartColumn, newline + 1)
            }
        }
    }

    // ---- styling --------------------------------------------------------------------------------

    /** Styles the lines touching `[from, to)`, one line of margin each side; further when a fence is involved. */
    private fun restyle(s: Spannable, from: Int, to: Int) {
        val look = look ?: return
        val length = s.length
        val lineStart = lineStartOf(s, from)
        val lineFrom = if (lineStart == 0) 0 else lineStartOf(s, lineStart - 1)
        var lineTo = lineEndAfter(s, to)
        // The first line decides the front matter; a fence line decides every line after it.
        if (lineFrom == 0 || s.getSpans(lineFrom, lineTo, HybridLineSpan::class.java).any { it.fence }) lineTo = length
        // A plain copy: the styler slices every line before the range, and a slice of the Editable
        // copies its spans too.
        val plain = s.toString()
        var runs = HybridStyler.runs(plain, lineFrom, lineTo)
        if (lineTo < length && runs.any { it.style == HybridStyle.CODE_FENCE }) {
            lineTo = length
            runs = HybridStyler.runs(plain, lineFrom, lineTo)
        }
        s.getSpans(lineFrom, lineTo, HybridSpan::class.java).forEach { s.removeSpan(it) }
        runs.forEach { apply(s, it, look) }
    }

    /** The start of the line holding [offset]. */
    private fun lineStartOf(s: CharSequence, offset: Int): Int =
        if (offset <= 0) 0 else s.lastIndexOf('\n', offset - 1) + 1

    /** The end of the line after the one holding [offset], or the text's end. */
    private fun lineEndAfter(s: CharSequence, offset: Int): Int {
        val end = s.indexOf('\n', offset.coerceAtMost(s.length))
        if (end < 0) return s.length
        val next = s.indexOf('\n', end + 1)
        return if (next < 0) s.length else next
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    private fun apply(s: Spannable, run: StyleRun, look: HybridLook) {
        val c = look.colors
        val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        fun set(span: Any, start: Int = run.start, end: Int = run.end) {
            if (end > start) s.setSpan(span, start, end, flags)
        }
        fun code() {
            set(HybridTypefaceSpan(look.mono))
            set(HybridSizeSpan(CODE_SCALE))
        }
        fun codeLine(color: Int, fence: Boolean) {
            code()
            set(HybridColorSpan(color))
            set(HybridLineSpan(look.codeBlockBackground, fence), run.start, (run.end + 1).coerceAtMost(s.length))
        }
        when (run.style) {
            HybridStyle.HEADING_MARKER -> {
                set(HybridSizeSpan(look.headingScale[run.level - 1]))
                set(HybridColorSpan(c.headingMarker.toArgb()))
            }
            HybridStyle.HEADING_TEXT -> {
                set(HybridSizeSpan(look.headingScale[run.level - 1]))
                set(HybridTypefaceSpan(look.readingBold))
                set(HybridColorSpan(c.headingText.toArgb()))
            }
            HybridStyle.MARKER, HybridStyle.QUOTE_MARKER, HybridStyle.RULE -> set(HybridColorSpan(c.marker.toArgb()))
            HybridStyle.LIST_MARKER, HybridStyle.TASK_UNCHECKED, HybridStyle.TASK_CHECKED ->
                set(HybridColorSpan(c.listMarker.toArgb()))
            HybridStyle.BOLD -> {
                set(HybridTypefaceSpan(look.readingBold))
                set(HybridColorSpan(c.bold.toArgb()))
            }
            HybridStyle.ITALIC -> {
                set(HybridStyleSpan(Typeface.ITALIC))
                set(HybridColorSpan(c.italic.toArgb()))
            }
            HybridStyle.BOLD_ITALIC -> {
                set(HybridTypefaceSpan(look.readingBold))
                set(HybridStyleSpan(Typeface.ITALIC))
                set(HybridColorSpan(c.bold.toArgb()))
            }
            HybridStyle.STRIKETHROUGH -> {
                set(HybridStrikeSpan())
                set(HybridColorSpan(c.strikethrough.toArgb()))
            }
            HybridStyle.CODE -> {
                code()
                set(HybridColorSpan(c.code.toArgb()))
                set(HybridBackgroundSpan(look.inlineCodeBackground))
            }
            HybridStyle.CODE_BLOCK -> codeLine(look.codeTextColor, fence = false)
            HybridStyle.CODE_FENCE -> codeLine(c.marker.toArgb(), fence = true)
            HybridStyle.META -> codeLine(c.meta.toArgb(), fence = false)
            HybridStyle.TABLE -> code()
            HybridStyle.LINK_TEXT -> {
                set(HybridUnderlineSpan())
                set(HybridColorSpan(c.link.toArgb()))
            }
            HybridStyle.LINK_URL -> set(HybridColorSpan(c.url.toArgb()))
        }
    }

    private companion object {
        const val TAG = "HybridEditText"
        const val SIZE_EPSILON = 0.1f

        /** Code at the reader's code size, relative to the body. */
        const val CODE_SCALE = PilcrowTypography.CODE_BLOCK_FONT_SIZE_SP / PilcrowTypography.PROSE_BODY_FONT_SIZE_SP

        fun foldCrlf(source: CharSequence, start: Int, end: Int): CharSequence? {
            for (i in start until end) {
                if (source[i] == '\r') return source.subSequence(start, end).toString().replace("\r\n", "\n")
            }
            return null
        }
    }
}

/** Marks every span the Hybrid editor sets, so a refresh removes exactly those. */
private interface HybridSpan

private class HybridColorSpan(color: Int) :
    ForegroundColorSpan(color),
    HybridSpan

private class HybridBackgroundSpan(color: Int) :
    BackgroundColorSpan(color),
    HybridSpan

private class HybridSizeSpan(proportion: Float) :
    RelativeSizeSpan(proportion),
    HybridSpan

private class HybridStyleSpan(style: Int) :
    StyleSpan(style),
    HybridSpan

private class HybridStrikeSpan :
    StrikethroughSpan(),
    HybridSpan

private class HybridUnderlineSpan :
    UnderlineSpan(),
    HybridSpan

/** A typeface, the whole typeface: `TypefaceSpan(Typeface)` needs API 28 and minSdk is 26. */
private class HybridTypefaceSpan(private val typeface: Typeface) :
    MetricAffectingSpan(),
    HybridSpan {
    override fun updateMeasureState(paint: TextPaint) = apply(paint)

    override fun updateDrawState(paint: TextPaint) = apply(paint)

    private fun apply(paint: Paint) {
        val wanted = paint.typeface?.style ?: Typeface.NORMAL
        // Keep an italic the text already has; the weight is this typeface's own.
        paint.typeface = if (wanted and Typeface.ITALIC != 0) Typeface.create(typeface, Typeface.ITALIC) else typeface
    }
}

/** The band behind a code line, the box's full width; [fence] marks a fence line for the refresh. */
private class HybridLineSpan(private val color: Int, val fence: Boolean) :
    LineBackgroundSpan,
    HybridSpan {
    @Suppress("LongParameterList") // LineBackgroundSpan's signature
    override fun drawBackground(
        canvas: Canvas,
        paint: Paint,
        left: Int,
        right: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        lineNumber: Int,
    ) {
        val was = paint.color
        paint.color = color
        canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), paint)
        paint.color = was
    }
}
