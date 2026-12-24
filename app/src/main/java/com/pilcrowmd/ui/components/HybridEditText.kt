// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputFilter
import android.text.Layout
import android.text.NoCopySpan
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineBackgroundSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.text.style.UpdateLayout
import android.util.Log
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.ui.graphics.toArgb
import com.pilcrowmd.domain.editor.HybridStyle
import com.pilcrowmd.domain.editor.HybridStyler
import com.pilcrowmd.domain.editor.OpenFence
import com.pilcrowmd.domain.editor.StyleRun
import com.pilcrowmd.domain.editor.TextHistory
import com.pilcrowmd.domain.markdown.FirstLineIndent
import com.pilcrowmd.domain.markdown.FormatAction
import com.pilcrowmd.domain.markdown.ListContinuation
import com.pilcrowmd.domain.markdown.MarkdownFormatting
import com.pilcrowmd.ui.theme.HybridColors
import com.pilcrowmd.ui.theme.PilcrowTypography
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The reader's vertical spacing, as the one text box of Hybrid mode needs it. The reader pads each
 * block's own view; here a block's first and last lines and the blank lines between blocks carry it.
 */
@Suppress("LongParameterList") // One per measure the reader spaces its blocks by; a bag of values.
class HybridSpacing(
    /** The box's line spacing multiplier, which the platform applies after a line's height is chosen. */
    val multiplier: Float,
    /** A wrapped heading's line pitch, as a multiple of the line's natural height (the reader's 1.2 x font size). */
    val headingPitch: Float,
    /** Space above a heading's first line and below its last, beyond the blank lines around it, in px. */
    val headingTopPx: Int,
    val headingBottomPx: Int,
    /** The height of a blank line between blocks, in px: the reader's gap between two paragraphs. */
    val blankLinePx: Int,
    /**
     * What a blank line gains for each line next to it that is a list item, a quote or a thematic
     * break, in px: the reader's padding of those blocks beyond a paragraph's. Also the room above
     * the text when its first line is one.
     */
    val blankLineNeighborPx: Int,
    /**
     * The rule under a level 1 or 2 heading: its colour, its height in px, and how far below the
     * baseline its bottom lies, per px of text size.
     */
    val ruleColor: Int,
    val rulePx: Int,
    val ruleBelowBaseline: Float,
)

/**
 * Everything the Hybrid editor needs to draw a text as the reader draws it: colours, typefaces, the
 * heading scale, and the reader's spacing between and inside blocks.
 */
@Suppress("LongParameterList") // One per thing the text is drawn with; a bag of values, not a call.
class HybridLook(
    val colors: HybridColors,
    val textColor: Int,
    val codeTextColor: Int,
    val inlineCodeBackground: Int,
    val codeBlockBackground: Int,
    val reading: Typeface,
    val mono: Typeface,
    /** Font features for code in [mono]: [com.pilcrowmd.ui.theme.NO_CODE_LIGATURES] with ligatures off, else null. */
    val monoFeatures: String? = null,
    /** H1 to H6 as multiples of the body size. */
    val headingScale: FloatArray,
    /** The reader's spacing, in the box's terms. */
    val spacing: HybridSpacing,
    /** F51: a paragraph's first line indented, as the reader indents it. */
    val indentFirstLine: Boolean = false,
)

/**
 * The Hybrid editor (see [com.pilcrowmd.domain.model.ViewMode.HYBRID]): Android's own text box,
 * with the text styled the way its Markdown says ([HybridStyler]) and every symbol left in place.
 * A platform `EditText` rather than Sora because only it lays out mixed sizes and typefaces.
 *
 * It does three things Sora does for the source editor:
 * - undo and redo ([TextHistory], the document's: the screen hands in the one Edit mode shares);
 * - the CRLF fold on every insertion (M-353): a pasted "\r\n" becomes "\n", like Sora's commitText;
 * - Enter continuing a list ([ListContinuation], M-168), as one undo step with the newline.
 *
 * Styles are refreshed for the lines an edit touched, plus one line each side (a setext underline
 * styles the line above). When that opens or closes a code fence, or moves the front matter's end,
 * every line it decides is refreshed too.
 *
 * Typing stays quick in a long document for these reasons, each of which a change here can undo:
 * - a refresh reads the text from a line or two above the edit, not from its top: each code line's
 *   span keeps the fence open after it;
 * - a refresh sets and removes only the spans that differ, mostly none: the platform re-sorts the
 *   text's whole span table for every span set or removed;
 * - many spans at once (a file, a fence opened, a long paste) go in as one styled text
 *   ([StyledText]), never span by span;
 * - the text is a [HybridEditable], which keeps the platform from laying a paragraph out again for
 *   every size and typeface span below the caret, on every keystroke;
 * - the keyboard is told only the text around the caret ([NearCaretConnection]).
 *
 * A tap on a task box (`[ ]`, `[x]`) ticks it instead of placing the caret there, as in Read mode;
 * the box's own [HybridTaskSpan] is the tap target, so the rest of the line is typed into as usual.
 */
@Suppress("TooManyFunctions") // The platform's overrides plus one history, one styler and one reveal API.
class HybridEditText(context: Context) : AppCompatEditText(context) {

    /** The undo history changes are recorded in: the document's, shared with Edit mode, once the screen sets it. */
    var history: TextHistory = TextHistory()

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
                // The spans that set heading and blank-line heights divide by this, so it is set with them.
                setLineSpacing(0f, value.spacing.multiplier)
                if (length() > 0) reloadStyled()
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

    val canUndo: Boolean get() = history.canUndo
    val canRedo: Boolean get() = history.canRedo

    // What the last refresh found, for the next one to tell a moved front matter end by.
    private var frontMatterEnd = 0
    private var styledLength = 0

    init {
        setEditableFactory(
            object : Editable.Factory() {
                override fun newEditable(source: CharSequence): Editable = HybridEditable(source)
            },
        )
        // No autofill: it copies up to 100,000 characters of the text, spans and all, on every keystroke.
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        filters = arrayOf(InputFilter { source, start, end, _, _, _ -> foldCrlf(source, start, end) })
        addTextChangedListener(Watcher())
        breakAtOwnHyphens()
    }

    /**
     * Lets a line end after a hyphen the text has (`well-` / `known`), and never at a hyphen it does
     * not have: every character on screen is one of the file's.
     *
     * The platform leaves the break after a word's own hyphen to hyphenation, which is off for an
     * EditText: a hyphenated word too wide for the line is cut wherever the line runs out. Turned
     * on, it also splits ordinary words by a dictionary and draws a hyphen there. The dictionary is
     * picked by the text's locale, so the box takes one that has none, and only the text's own
     * hyphens are left to break at.
     *
     * Chinese, Japanese and Korean keep their locale and the old cut: there the locale also picks
     * which form of a shared character is drawn, and that matters more than a hyphen.
     *
     * The high-quality strategy, as the reader's text has: the simple one breaks at a hyphen only
     * when the word is wider than a whole line, and so pushes the word off the line it starts on,
     * leaving a heading's `#` alone above it.
     */
    private fun breakAtOwnHyphens() {
        breakStrategy = Layout.BREAK_STRATEGY_HIGH_QUALITY
        val language = resources.configuration.locales[0].language
        if (language in SHARED_CHARACTER_LANGUAGES) return
        textLocale = Locale.ROOT
        hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NORMAL
    }

    /** Shows [fileText], with its styles. The history is the document's and is left alone. */
    fun setFileText(fileText: String) {
        poster.removeCallbacks(reload)
        reloadPending = false
        showStyled(fileText)
    }

    /** Gives the box [plain] with every style already on it ([StyledText]), as one text. */
    private fun showStyled(plain: String) {
        val look = look
        val spans = ArrayList<SpanAt>()
        if (look != null) {
            val runs = HybridStyler.style(plain, 0, plain.length, indents = look.indentFirstLine).runs
            runs.forEach { spansOf(plain, it, look) { span, start, end -> spans.add(SpanAt(span, start, end)) } }
        }
        loading = true
        try {
            setText(StyledText(plain, spans))
        } finally {
            loading = false
        }
        frontMatterEnd = HybridStyler.frontMatterEnd(plain)
        styledLength = plain.length
        placeFirstBlock(plain, frontMatterEnd)
    }

    // Room above the text beyond the top padding: a first list item, quote or rule's, as the reader pads them.
    private var firstBlockPx = 0

    /** The top padding, plus the room a first list item, quote or rule takes beyond a paragraph's. */
    override fun getCompoundPaddingTop(): Int = super.getCompoundPaddingTop() + firstBlockPx

    /** Sets the room above the text for the first line of [plain], whose front matter ends at [frontMatterEnd]. */
    private fun placeFirstBlock(plain: String, frontMatterEnd: Int) {
        val look = look
        val px = if (look != null && HybridStyler.startsSetApart(plain, frontMatterEnd)) {
            look.spacing.blankLineNeighborPx
        } else {
            0
        }
        if (px == firstBlockPx) return
        firstBlockPx = px
        requestLayout()
        invalidate()
    }

    private var reloadPending = false
    private val reload = Runnable { reloadStyled() }

    // Not View.post: off a window that waits for the next attach, and the box is styled while detached too.
    private val poster = Handler(Looper.getMainLooper())

    /**
     * Styles the whole text again by giving it to the box anew, the selection kept. For a change of
     * many spans (a fence opened, a long paste, another look): on the box's own text every span set
     * or removed re-sorts the text's whole span table, so many of them take seconds.
     */
    private fun reloadStyled() {
        reloadPending = false
        val plain = fileText()
        val from = selectionStart
        val to = selectionEnd
        showStyled(plain)
        if (from >= 0) setSelection(from.coerceAtMost(plain.length), to.coerceIn(0, plain.length))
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
            return
        }
        applying = true
        try {
            editable.replace(change.start, end, change.after)
        } finally {
            applying = false
        }
        setSelection(change.start + change.after.length)
    }

    /** A formatting-bar button (M-217): the rules of [MarkdownFormatting], as one undo step. */
    fun applyFormat(action: FormatAction) {
        val editable = text ?: return
        val result = MarkdownFormatting.apply(editable, selectionStart, selectionEnd, action)
        if (result.replacements.isEmpty()) return
        history.group({ from, to -> editable.substring(from, to) }) {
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

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(outAttrs) ?: return null
        // No full-screen copy of the text in landscape: it would hold only the part around the caret.
        outAttrs.imeOptions = outAttrs.imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        return NearCaretConnection(connection) { text }
    }

    // A tap that landed on a task box: taken whole, so the caret and the keyboard stay where they are.
    private var boxTap: HybridTaskSpan? = null
    private var boxTapX = 0f
    private var boxTapY = 0f

    @Suppress("ReturnCount")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                boxTap = taskBoxUnder(event)
                boxTapX = event.x
                boxTapY = event.y
                if (boxTap != null) return true
            }
            MotionEvent.ACTION_MOVE -> if (boxTap != null) {
                val slop = ViewConfiguration.get(context).scaledTouchSlop
                if (kotlin.math.abs(event.x - boxTapX) > slop ||
                    kotlin.math.abs(event.y - boxTapY) > slop
                ) {
                    boxTap = null
                }
                return true
            }
            MotionEvent.ACTION_UP -> boxTap?.let { span ->
                boxTap = null
                if (span === taskBoxUnder(event)) toggleTaskBox(span)
                return true
            }
            MotionEvent.ACTION_CANCEL -> boxTap = null
        }
        return super.onTouchEvent(event)
    }

    private fun taskBoxUnder(event: MotionEvent): HybridTaskSpan? {
        val layout = layout ?: return null
        val spannable = text ?: return null
        val x = event.x.toInt() - totalPaddingLeft + scrollX
        val y = event.y.toInt() - totalPaddingTop + scrollY
        val line = layout.getLineForVertical(y)
        if (y < layout.getLineTop(line) || y > layout.getLineBottom(line)) return null
        val offset = layout.getOffsetForHorizontal(line, x.toFloat())
        // A point query: every boundary of the box's three characters counts, its two edges included.
        return spannable.getSpans(offset, offset, HybridTaskSpan::class.java).firstOrNull()
    }

    /** `[ ]` becomes `[x]` and `[x]` or `[X]` becomes `[ ]`: one character, one undo step. */
    private fun toggleTaskBox(span: HybridTaskSpan) {
        val editable = text ?: return
        val start = editable.getSpanStart(span)
        if (start < 0 || !isTaskBoxAt(editable, start + 1)) return
        editable.replace(start + 1, start + 2, if (span.checked) " " else "x")
    }

    /** Whether [content] still holds a task box around [offset], the character between the brackets. */
    private fun isTaskBoxAt(content: CharSequence, offset: Int): Boolean = offset in 1 until content.length - 1 &&
        content[offset - 1] == '[' &&
        content[offset + 1] == ']' &&
        (content[offset] == ' ' || content[offset] == 'x' || content[offset] == 'X')

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (!loading) onCaretChanged?.invoke(selStart)
    }

    // The layout's height before the outermost edit in progress; -1 with no layout yet.
    private var heightBefore = -1

    /**
     * Draws every line again after an edit that changed the text's height. The platform draws the
     * text in cached blocks of lines and moves the blocks below an edit only when the edit changes
     * the number of lines: a line that becomes a heading, or stops being one, leaves the lines below
     * drawn where they were until each is drawn again. Setting the shadow to what it is marks every
     * block for drawing again; no other public call does.
     */
    private fun redrawBlocksIfMoved() {
        val height = layout?.height ?: return
        if (heightBefore >= 0 && height != heightBefore) setShadowLayer(shadowRadius, shadowDx, shadowDy, shadowColor)
    }

    private inner class Watcher : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
            if (loading) return
            if (watcherDepth == 0) heightBefore = layout?.height ?: -1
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
                redrawBlocksIfMoved()
                onFileTextChanged?.invoke(s.toString())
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
        history.group({ from, to -> s.substring(from, to) }, withLast = true) {
            when (action) {
                is ListContinuation.Action.Continue -> s.insert(newline + 1, action.insertText.removePrefix("\n"))
                is ListContinuation.Action.EndList -> s.delete(lineStart + action.deleteStartColumn, newline + 1)
            }
        }
    }

    // ---- styling --------------------------------------------------------------------------------

    /**
     * Styles the lines touching `[from, to)` after an edit there, one line of margin each side, and
     * every line below when the edit opened or closed a code fence.
     */
    @Suppress("CyclomaticComplexMethod") // One pass: the range, what decides it, then the styles.
    private fun restyle(s: Spannable, from: Int, to: Int) {
        val look = look ?: return
        // A whole restyle is on its way; the spans it replaces are no guide until then.
        if (reloadPending) return
        // A plain copy: a slice of the Editable copies its spans too.
        val plain = s.toString()
        val length = plain.length
        val lineStart = lineStartOf(plain, from)
        var lineFrom = if (lineStart == 0) 0 else lineStartOf(plain, lineStart - 1)
        var lineTo = lineEndAfter(plain, to)
        // Front matter that appeared, went or changed length: its lines, old and new, are styled again.
        val frontMatterNow = HybridStyler.frontMatterEnd(plain)
        val frontMatterWas =
            (if (from <= frontMatterEnd) frontMatterEnd + length - styledLength else frontMatterEnd).coerceIn(0, length)
        if (frontMatterNow != frontMatterWas) {
            lineFrom = 0
            // To the end of the line there: [lineTo] is always a line's end.
            val reach = maxOf(lineTo, frontMatterNow, frontMatterWas)
            lineTo = plain.indexOf('\n', reach).let { if (it < 0) length else it }
        }
        frontMatterEnd = frontMatterNow
        styledLength = length
        // Only an edit on the first line, or of the front matter, changes what the first line is.
        if (lineFrom == 0) placeFirstBlock(plain, frontMatterNow)
        lineTo = throughUnderlines(plain, lineTo)
        // F51: a paragraph's indent reads the last line with text above it, past any blank lines; that
        // paragraph's first line may in turn be a heading by an underline below it.
        if (look.indentFirstLine) lineTo = throughUnderlines(plain, throughNextTextLine(plain, lineTo))
        // From the line above the first styled one, which says whether that one is a setext underline;
        // and further up while the line read first could be an underline itself.
        var readFrom = lineFrom
        while (readFrom > 0) {
            val lineEnd = readFrom - 1
            readFrom = lineStartOf(plain, lineEnd)
            if (!underlineLike(plain, readFrom, lineEnd)) break
        }
        val fenceBefore = if (readFrom == 0) null else fenceAfterLineEndingAt(s, readFrom - 1)
        // The fence the last styled line left open before the edit, by its span.
        val fenceWas = if (lineTo < length) fenceAfterLineEndingAt(s, lineTo) else null
        val styled = HybridStyler.style(plain, lineFrom, lineTo, readFrom, fenceBefore, look.indentFirstLine)
        // A fence opened or closed: every line below reads differently.
        val fenceMoved = lineTo < length && styled.fenceAtEnd != fenceWas
        if (fenceMoved || !replaceStyles(s, plain, lineFrom, lineTo, styled.runs, look)) {
            reloadPending = true
            poster.post(reload)
        }
    }

    /** The fence open after the line whose newline is at [newline], as its span recorded it. */
    private fun fenceAfterLineEndingAt(s: Spannable, newline: Int): OpenFence? =
        s.getSpans(newline, newline + 1, HybridLineSpan::class.java)
            .firstOrNull { s.getSpanStart(it) <= newline && s.getSpanEnd(it) > newline }
            ?.fenceAfter

    /**
     * Makes the styles in `[from, to]` those of [runs], touching only the spans that differ; a span
     * the text already has in the right place stays. False, with nothing done, when too many differ
     * to change one by one.
     */
    @Suppress("LongParameterList") // The text twice (spans, chars), the range, the styles and the look.
    private fun replaceStyles(
        s: Spannable,
        plain: String,
        from: Int,
        to: Int,
        runs: List<StyleRun>,
        look: HybridLook,
    ): Boolean {
        // One past [to], a line's newline: an empty code line's spans start on that newline.
        val had = HashMap<SpanAt, ArrayDeque<HybridSpan>>()
        s.getSpans(from, (to + 1).coerceAtMost(s.length), HybridSpan::class.java).forEach {
            had.getOrPut(SpanAt(it, s.getSpanStart(it), s.getSpanEnd(it))) { ArrayDeque() }.add(it)
        }
        val missing = ArrayList<SpanAt>()
        runs.forEach { run ->
            spansOf(plain, run, look) { span, start, end ->
                val wanted = SpanAt(span, start, end)
                val same = had[wanted]
                if (same.isNullOrEmpty()) missing.add(wanted) else same.removeLast()
            }
        }
        val stale = had.values.flatten()
        if (missing.size + stale.size > SPAN_BY_SPAN_LIMIT) return false
        if (missing.isEmpty() && stale.isEmpty()) return true
        val work = {
            stale.forEach { s.removeSpan(it) }
            missing.forEach { s.setSpan(it.span, it.start, it.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
        (s as? HybridEditable)?.withLayoutAware(work) ?: work()
        return true
    }

    /** The start of the line holding [offset]. */
    private fun lineStartOf(s: CharSequence, offset: Int): Int =
        if (offset <= 0) 0 else s.lastIndexOf('\n', offset - 1) + 1

    /** Whether the line `[start, end)` holds only `=` or `-` (and blanks): what a setext underline looks like. */
    private fun underlineLike(s: CharSequence, start: Int, end: Int): Boolean {
        var marks = 0
        for (i in start until end) {
            when (s[i]) {
                '=', '-' -> marks++
                ' ', '\t' -> Unit
                else -> return false
            }
        }
        return marks > 0
    }

    /**
     * [lineEnd], or further down: a line of only = or - makes the line above it a heading, and reads
     * by that line, so while the line ending there is one, or the next is (it styles the one before),
     * the next line is styled too.
     */
    private fun throughUnderlines(s: CharSequence, lineEnd: Int): Int {
        var end = lineEnd
        while (end < s.length) {
            val nextEnd = s.indexOf('\n', end + 1).let { if (it < 0) s.length else it }
            val chained = underlineLike(s, lineStartOf(s, end), end) || underlineLike(s, end + 1, nextEnd)
            if (!chained) break
            end = nextEnd
        }
        return end
    }

    /** The end of the first line with text after the line ending at [lineEnd], past blank lines, or the text's end. */
    private fun throughNextTextLine(s: CharSequence, lineEnd: Int): Int {
        var end = lineEnd
        while (end < s.length) {
            val next = s.indexOf('\n', end + 1).let { if (it < 0) s.length else it }
            val blank = s.subSequence(end + 1, next).isBlank()
            end = next
            if (!blank) break
        }
        return end
    }

    /** The end of the line after the one holding [offset], or the text's end. */
    private fun lineEndAfter(s: CharSequence, offset: Int): Int {
        val end = s.indexOf('\n', offset.coerceAtMost(s.length))
        if (end < 0) return s.length
        val next = s.indexOf('\n', end + 1)
        return if (next < 0) s.length else next
    }

    /** The spans of one [run] of [text], each with its place, handed to [set]. */
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    private fun spansOf(text: CharSequence, run: StyleRun, look: HybridLook, set: (HybridSpan, Int, Int) -> Unit) {
        val c = look.colors
        fun set(span: HybridSpan) = set(span, run.start, run.end)
        fun code() {
            set(HybridTypefaceSpan(look.mono, look.monoFeatures))
            set(HybridSizeSpan(CODE_SCALE))
        }
        fun codeLine(color: Int) {
            code()
            set(HybridColorSpan(color))
            // With the line's newline, so the band is the line's; an empty code line's run has it already.
            val withNewline = if (text[run.end - 1] == '\n') run.end else (run.end + 1).coerceAtMost(text.length)
            set(HybridLineSpan(look.codeBlockBackground, run.fenceAfter), run.start, withNewline)
        }
        when (run.style) {
            HybridStyle.HEADING_MARKER -> {
                set(HybridSizeSpan(look.headingScale[run.level - 1]))
                set(HybridColorSpan(c.headingMarker.toArgb()))
            }
            HybridStyle.HEADING_TEXT -> {
                val scale = look.headingScale[run.level - 1]
                set(HybridSizeSpan(scale))
                set(HybridBoldSpan())
                set(HybridColorSpan(c.headingText.toArgb()))
                set(HybridHeadingLineSpan(look.spacing))
                if (run.level <= RULED_HEADING_LEVELS) set(HybridHeadingRuleSpan(look.spacing, scale))
            }
            HybridStyle.MARKER, HybridStyle.QUOTE_MARKER, HybridStyle.RULE -> set(HybridColorSpan(c.marker.toArgb()))
            HybridStyle.LIST_MARKER -> set(HybridColorSpan(c.listMarker.toArgb()))
            HybridStyle.TASK_UNCHECKED, HybridStyle.TASK_CHECKED -> {
                set(HybridColorSpan(c.listMarker.toArgb()))
                set(HybridTaskSpan(checked = run.style == HybridStyle.TASK_CHECKED))
            }
            HybridStyle.BOLD -> {
                set(HybridBoldSpan())
                set(HybridColorSpan(c.bold.toArgb()))
            }
            HybridStyle.ITALIC -> {
                set(HybridStyleSpan(Typeface.ITALIC))
                set(HybridColorSpan(c.italic.toArgb()))
            }
            HybridStyle.BOLD_ITALIC -> {
                set(HybridBoldSpan())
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
            HybridStyle.CODE_BLOCK -> codeLine(look.codeTextColor)
            HybridStyle.CODE_FENCE -> codeLine(c.marker.toArgb())
            HybridStyle.META -> codeLine(c.meta.toArgb())
            HybridStyle.TABLE -> code()
            HybridStyle.LINK_TEXT -> {
                set(HybridUnderlineSpan())
                set(HybridColorSpan(c.link.toArgb()))
            }
            HybridStyle.LINK_URL -> set(HybridColorSpan(c.url.toArgb()))
            HybridStyle.BLANK -> set(HybridBlankLineSpan(look.spacing, run.level))
            HybridStyle.BLOCK_END -> set(HybridBlockEndSpan(look.spacing))
            HybridStyle.PARAGRAPH_START -> set(HybridIndentSpan(this))
        }
    }

    private companion object {
        const val TAG = "HybridEditText"
        const val SIZE_EPSILON = 0.1f

        /** The reader draws a rule under headings of level 1 and 2 (Markwon's HeadingSpan). */
        const val RULED_HEADING_LEVELS = 2

        /** Languages whose locale picks the form a character shared between them is drawn in. */
        val SHARED_CHARACTER_LANGUAGES = setOf("zh", "ja", "ko")

        /**
         * The most spans a refresh sets and removes one by one; more go in as a whole new text. Each
         * one costs a pass over every span of the document, a new text one layout of it: about even
         * at a few hundred, whatever the document's length.
         */
        const val SPAN_BY_SPAN_LIMIT = 200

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

/**
 * Marks every span the Hybrid editor sets, so a refresh finds exactly those. [look] is what the span
 * draws with: two spans of one class and one [look] in the same place are the same style.
 */
internal interface HybridSpan {
    val look: Any?
}

/** A span and its place; equal when the place, the span's class and its look are. */
private class SpanAt(val span: HybridSpan, val start: Int, val end: Int) {
    override fun equals(other: Any?): Boolean = other is SpanAt &&
        start == other.start &&
        end == other.end &&
        span.javaClass == other.span.javaClass &&
        span.look == other.span.look

    override fun hashCode(): Int = (start * 31 + end) * 31 + span.javaClass.hashCode()
}

/** The tap target over a task box's three characters; draws nothing of its own. */
private class HybridTaskSpan(val checked: Boolean) : HybridSpan {
    override val look: Any get() = checked
}

private class HybridColorSpan(color: Int) :
    ForegroundColorSpan(color),
    HybridSpan {
    override val look: Any get() = foregroundColor
}

private class HybridBackgroundSpan(color: Int) :
    BackgroundColorSpan(color),
    HybridSpan {
    override val look: Any get() = backgroundColor
}

private class HybridSizeSpan(proportion: Float) :
    RelativeSizeSpan(proportion),
    HybridSpan {
    override val look: Any get() = sizeChange
}

private class HybridStyleSpan(style: Int) :
    StyleSpan(style),
    HybridSpan {
    override val look: Any get() = style
}

private class HybridStrikeSpan :
    StrikethroughSpan(),
    HybridSpan {
    override val look: Any? get() = null
}

private class HybridUnderlineSpan :
    UnderlineSpan(),
    HybridSpan {
    override val look: Any? get() = null
}

/**
 * Bold as the reader draws it, for headings and bold text alike: the regular face thickened by the
 * platform (Markwon's default, with no heading typeface set), not the font's own Bold file.
 */
private class HybridBoldSpan :
    MetricAffectingSpan(),
    HybridSpan {
    override val look: Any? get() = null

    override fun updateMeasureState(paint: TextPaint) {
        paint.isFakeBoldText = true
    }

    override fun updateDrawState(paint: TextPaint) {
        paint.isFakeBoldText = true
    }
}

/**
 * A heading's lines as the reader sets them: its wrapped lines [HybridSpacing.headingPitch] apart
 * instead of the body's multiplier, and the reader's padding above its first line and below its last.
 * The box's multiplier is applied to the height chosen here, so every height is divided by it first.
 */
private class HybridHeadingLineSpan(private val spacing: HybridSpacing) :
    LineHeightSpan,
    UpdateLayout,
    HybridSpan {
    override val look: Any get() = spacing

    // The font's own ascent on this heading's lines, as its first line had it.
    private var fontAscent = 0

    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        fm: Paint.FontMetricsInt,
    ) {
        val spanned = text as? Spanned ?: return
        // The span's first line: the one whose top is where the span's lines begin.
        val first = spanstartv == lineHeight
        // The platform hands each further line of the paragraph the ascent this span left on the
        // line before, not the font's own, so the padding above the first line would be on them all.
        if (first) fontAscent = fm.ascent else fm.ascent = fontAscent
        // The font's top, from its ascent: the text's first line starts there, as a reader block's does.
        val fontTop = if (first) fm.top - fm.ascent else 0
        // The text's very last line gets no multiplier, so it keeps the height the font gives it.
        if (end >= text.length) return
        val last = spanned.getSpanEnd(this) in (start + 1)..end
        val natural = fm.descent - fm.ascent
        val below = if (last) natural + spacing.headingBottomPx else (natural * spacing.headingPitch).roundToInt()
        if (first) fm.ascent -= spacing.headingTopPx
        val above = if (first) spacing.headingTopPx else 0
        fm.descent = fm.ascent + ((above + below) / spacing.multiplier).roundToInt()
        fm.top = fm.ascent + fontTop
        fm.bottom = fm.descent
    }
}

/** The rule the reader draws under a level 1 or 2 heading, at the bottom of the heading's last line. */
private class HybridHeadingRuleSpan(private val spacing: HybridSpacing, private val scale: Float) :
    LineBackgroundSpan,
    HybridSpan {
    override val look: Any get() = spacing to scale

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
        val spanned = text as? Spanned ?: return
        if (spanned.getSpanEnd(this) !in (start + 1)..end) return
        val ruleBottom = baseline + paint.textSize * scale * spacing.ruleBelowBaseline
        val was = paint.color
        paint.color = spacing.ruleColor
        canvas.drawRect(left.toFloat(), ruleBottom - spacing.rulePx, right.toFloat(), ruleBottom, paint)
        paint.color = was
    }
}

/**
 * A blank line between blocks at the reader's gap between them, whatever the body size: the gap
 * between two paragraphs, and more for each of its [neighbors] (0 to 2), the lines above and below
 * that are a list item, a quote or a thematic break.
 */
internal class HybridBlankLineSpan(private val spacing: HybridSpacing, val neighbors: Int) :
    LineHeightSpan,
    UpdateLayout,
    HybridSpan {
    override val look: Any get() = spacing to neighbors

    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        fm: Paint.FontMetricsInt,
    ) {
        if (end >= text.length) return
        val gap = spacing.blankLinePx + neighbors * spacing.blankLineNeighborPx
        val height = (gap / spacing.multiplier).roundToInt()
        fm.ascent = -(height * BLANK_LINE_ASCENT).roundToInt()
        fm.descent = height + fm.ascent
        fm.top = fm.ascent
        fm.bottom = fm.descent
    }

    private companion object {
        /** The share of a blank line above its baseline, about a text line's own. */
        const val BLANK_LINE_ASCENT = 0.8f
    }
}

/**
 * A block's last line without the box's line spacing under it, as the reader has it: there each block
 * is a text of its own, and a text's last line gets none. Sits on the line's newline. A heading's
 * last line is left to [HybridHeadingLineSpan].
 */
private class HybridBlockEndSpan(private val spacing: HybridSpacing) :
    LineHeightSpan,
    UpdateLayout,
    HybridSpan {
    override val look: Any get() = spacing

    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        fm: Paint.FontMetricsInt,
    ) {
        val spanned = text as? Spanned ?: return
        // Called for every line of the paragraph; only the one that holds the newline ends the block.
        if (spanned.getSpanStart(this) !in start until end) return
        if (spanned.getSpans(start, end, HybridHeadingLineSpan::class.java).isNotEmpty()) return
        // The box multiplies whatever height is chosen here, so choose the one that comes out natural.
        val natural = fm.descent - fm.ascent
        fm.descent = fm.ascent + (natural / spacing.multiplier).roundToInt()
        fm.bottom = fm.descent
    }
}

/**
 * F51: a paragraph's first line [FirstLineIndent.EMS] text sizes in, on the side the text starts
 * from, as the reader indents it. Read from [box] when laid out, so a pinch moves it with the text.
 */
private class HybridIndentSpan(private val box: android.widget.TextView) :
    LeadingMarginSpan,
    HybridSpan {
    override val look: Any get() = FirstLineIndent.EMS

    override fun getLeadingMargin(first: Boolean): Int =
        if (first) (box.textSize * FirstLineIndent.EMS).roundToInt() else 0

    @Suppress("LongParameterList") // LeadingMarginSpan's signature
    override fun drawLeadingMargin(
        canvas: Canvas,
        paint: Paint,
        x: Int,
        dir: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        first: Boolean,
        layout: Layout,
    ) = Unit
}

/** A typeface, the whole typeface: `TypefaceSpan(Typeface)` needs API 28 and minSdk is 26. */
private class HybridTypefaceSpan(private val typeface: Typeface, private val features: String? = null) :
    MetricAffectingSpan(),
    HybridSpan {
    override val look: Any get() = typeface to features

    override fun updateMeasureState(paint: TextPaint) = apply(paint)

    override fun updateDrawState(paint: TextPaint) = apply(paint)

    private fun apply(paint: Paint) {
        val wanted = paint.typeface?.style ?: Typeface.NORMAL
        // Keep an italic the text already has; the weight is this typeface's own.
        paint.typeface = if (wanted and Typeface.ITALIC != 0) Typeface.create(typeface, Typeface.ITALIC) else typeface
        paint.fontFeatureSettings = features
    }
}

/** The band behind a code line, the box's full width; [fenceAfter] is the fence still open after the line. */
private class HybridLineSpan(private val color: Int, val fenceAfter: OpenFence?) :
    LineBackgroundSpan,
    HybridSpan {
    override val look: Any get() = color to fenceAfter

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

/**
 * A text with all its styles, to hand the box at once. The box copies it into its own text
 * ([HybridEditable]) in one pass and sorts the spans once; set one by one, on that text or on a
 * `SpannableString`, each span costs a pass over all the others.
 */
private class StyledText(private val text: String, spans: List<SpanAt>) :
    CharSequence by text,
    Spanned {
    private val all = spans.sortedBy { it.start }
    private val places = java.util.IdentityHashMap<Any, SpanAt>(all.size * 2).apply { all.forEach { put(it.span, it) } }

    override fun <T : Any?> getSpans(start: Int, end: Int, type: Class<T>?): Array<T> {
        val kind = type ?: Any::class.java
        val found = all.filter { kind.isInstance(it.span) && it.start <= end && it.end >= start }

        @Suppress("UNCHECKED_CAST")
        val out = java.lang.reflect.Array.newInstance(kind, found.size) as Array<Any?>
        found.forEachIndexed { i, at -> out[i] = at.span }
        @Suppress("UNCHECKED_CAST")
        return out as Array<T>
    }

    override fun getSpanStart(tag: Any?): Int = places[tag]?.start ?: -1

    override fun getSpanEnd(tag: Any?): Int = places[tag]?.end ?: -1

    override fun getSpanFlags(tag: Any?): Int = if (places.containsKey(tag)) Spanned.SPAN_EXCLUSIVE_EXCLUSIVE else 0

    override fun nextSpanTransition(start: Int, limit: Int, type: Class<*>?): Int {
        val kind = type ?: Any::class.java
        var next = limit
        all.forEach {
            if (kind.isInstance(it.span)) {
                if (it.start in (start + 1) until next) next = it.start
                if (it.end in (start + 1) until next) next = it.end
            }
        }
        return next
    }

    override fun toString(): String = text
}

/**
 * The box's text. On every insert or delete the platform tells the span watchers about each span
 * below the edit, because its offsets moved, and the layout answers each size or typeface span by
 * laying that span's paragraph out again: thousands of layouts per keystroke in a long document. The
 * edit's own notice already has the layout redo the edited paragraphs, and a span that only moved
 * changes nothing in its own, so during an edit those notices reach no one.
 *
 * Spans set from inside a text watcher (the styles of the edited lines) are real changes: set them
 * in [withLayoutAware].
 */
private class HybridEditable(source: CharSequence) : SpannableStringBuilder(source) {
    private var replacing = 0

    // Where the text put in by the edit in progress ends; spans wholly after it only moved.
    private var movedFrom = NOT_YET
    private var aware = 0

    init {
        setSpan(EditEnd(), 0, length, SPAN_INCLUSIVE_INCLUSIVE)
    }

    override fun replace(start: Int, end: Int, tb: CharSequence, tbstart: Int, tbend: Int): SpannableStringBuilder {
        val outer = movedFrom
        movedFrom = NOT_YET
        replacing++
        try {
            return super.replace(start, end, tb, tbstart, tbend)
        } finally {
            replacing--
            movedFrom = outer
        }
    }

    fun withLayoutAware(work: () -> Unit) {
        aware++
        try {
            work()
        } finally {
            aware--
        }
    }

    override fun <T : Any?> getSpans(queryStart: Int, queryEnd: Int, kind: Class<T>?): Array<T> {
        if (kind == SpanWatcher::class.java) {
            val onlyMoved = replacing > 0 && aware == 0 && movedFrom != NOT_YET && queryStart > movedFrom
            if (onlyMoved) {
                // One shared array: this is asked once per span below the edit.
                @Suppress("UNCHECKED_CAST")
                return NO_WATCHERS as Array<T>
            }
        }
        return super.getSpans(queryStart, queryEnd, kind)
    }

    /** Learns where the edit's new text ends, after any input filter changed it. */
    private inner class EditEnd :
        TextWatcher,
        NoCopySpan {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            movedFrom = start + count
        }

        override fun afterTextChanged(s: Editable) = Unit
    }

    private companion object {
        const val NOT_YET = -1
        val NO_WATCHERS = arrayOfNulls<SpanWatcher>(0)
    }
}
