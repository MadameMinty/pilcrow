// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.domain.markdown.FormatAction
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.rendering.HeadingScalePlugin
import com.pilcrowmd.rendering.ProseBlockEntry
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.PilcrowTypography
import com.pilcrowmd.ui.theme.PreviewLineHeightMultiplier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The Hybrid editor's own behaviour: its history, its CRLF fold, list continuation and task taps. */
@RunWith(RobolectricTestRunner::class)
// Real text measurement: a heading is taller than a paragraph, and a tap lands on the character it is aimed at.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HybridEditTextTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // With first-line indents (F51), so every comparison with a fresh box also checks the indents' reach.
    private fun editor(text: String): HybridEditText = HybridEditText(context).apply {
        layoutParams = ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT)
        look = hybridLook(context, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT, indentFirstLine = true)
        setFileText(text)
        measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        layout(0, 0, WIDTH, measuredHeight)
    }

    @Test
    fun `code follows the ligature setting`() {
        fun paintOfCode(ligatures: Boolean): android.text.TextPaint {
            val box = HybridEditText(context).apply {
                look = hybridLook(
                    context,
                    DarkColorScheme,
                    ThemeMode.DARK,
                    FontSets.DEFAULT,
                    codeLigatures = ligatures,
                )
                setFileText("a `x -> y` b")
            }
            val paint = android.text.TextPaint(box.paint)
            box.text!!.getSpans(4, 5, android.text.style.MetricAffectingSpan::class.java).forEach {
                it.updateMeasureState(paint)
            }
            return paint
        }
        assertEquals("on: the font's own features", null, paintOfCode(ligatures = true).fontFeatureSettings)
        assertEquals(
            "off",
            com.pilcrowmd.ui.theme.NO_CODE_LIGATURES,
            paintOfCode(ligatures = false).fontFeatureSettings,
        )
    }

    private fun HybridEditText.typeAt(offset: Int, s: String) {
        text!!.insert(offset, s)
    }

    private fun HybridEditText.tapAt(offset: Int) {
        val layout = layout!!
        val line = layout.getLineForOffset(offset)
        // The middle of the character at [offset].
        val x = (layout.getPrimaryHorizontal(offset) + layout.getPrimaryHorizontal(offset + 1)) / 2 + totalPaddingLeft
        val y = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f + totalPaddingTop
        val down = SystemClock.uptimeMillis()
        dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        dispatchTouchEvent(MotionEvent.obtain(down, down + TAP_MILLIS, MotionEvent.ACTION_UP, x, y, 0))
    }

    @Test
    fun `a loaded text has no history, an edit has one and undo takes it back`() {
        val box = editor("hello")
        assertFalse(box.canUndo)
        box.typeAt(5, " world")
        assertTrue(box.canUndo)
        box.undo()
        assertEquals("hello", box.fileText())
        assertTrue(box.canRedo)
        box.redo()
        assertEquals("hello world", box.fileText())
    }

    @Test
    fun `every change is reported, an undo too`() {
        val box = editor("a")
        val seen = mutableListOf<String>()
        box.onFileTextChanged = { seen += it }
        box.typeAt(1, "b")
        box.undo()
        assertEquals(listOf("ab", "a"), seen)
    }

    @Test
    fun `a pasted CRLF is folded to LF`() {
        val box = editor("")
        box.text!!.replace(0, 0, "a\r\nb")
        assertEquals("a\nb", box.fileText())
    }

    @Test
    fun `Enter on a list item writes the next marker, as one undo step`() {
        val box = editor("- one")
        box.typeAt(5, "\n")
        assertEquals("- one\n- ", box.fileText())
        box.undo()
        assertEquals("- one", box.fileText())
    }

    @Test
    fun `Enter on a task item writes an unticked box`() {
        val box = editor("- [x] done")
        box.typeAt(10, "\n")
        assertEquals("- [x] done\n- [ ] ", box.fileText())
    }

    @Test
    fun `Enter on an empty item ends the list`() {
        val box = editor("- one\n- ")
        box.typeAt(8, "\n")
        assertEquals("- one\n", box.fileText())
    }

    @Test
    fun `a formatting button is one undo step`() {
        val box = editor("word")
        box.setSelection(0, 4)
        box.applyFormat(FormatAction.Bold)
        assertEquals("**word**", box.fileText())
        box.undo()
        assertEquals("word", box.fileText())
    }

    /** Every style span on the box's text, as `Class:start-end`, sorted: what the text looks like. */
    private fun HybridEditText.styles(): List<String> {
        val s = text!!
        return s.getSpans(0, s.length, Any::class.java)
            .filter { it.javaClass.simpleName.startsWith("Hybrid") }
            .map {
                // A blank line's height is in its count of neighbors, not in its place.
                val neighbors = (it as? HybridBlankLineSpan)?.neighbors?.toString().orEmpty()
                "${it.javaClass.simpleName}$neighbors:${s.getSpanStart(it)}-${s.getSpanEnd(it)}"
            }
            .sorted()
    }

    /** The edited box must look exactly as a box given the same text at once does. */
    private fun assertStyledAsFresh(box: HybridEditText, after: String) {
        // A change of many spans is posted, as a whole new styled text.
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("styles after $after of\n${box.fileText()}", editor(box.fileText()).styles(), box.styles())
    }

    private val sample =
        "# T\n\npara **b**\n\n```\ncode\n\nmore\n```\n\ntail *i*\n\nSetext\n===\n\n> q\n\nlast `c`\n" +
            "\n- item\n- [ ] task\n\n---\n\n1. one\n\nend\n"

    @Test
    fun `an edit that opens or closes a fence restyles every line below it`() {
        val box = editor(sample)
        val opening = sample.indexOf("```")
        box.text!!.delete(opening, opening + 1)
        assertStyledAsFresh(box, "breaking the opening fence")
        box.typeAt(opening, "`")
        assertStyledAsFresh(box, "mending it")
        val tail = sample.indexOf("tail")
        box.typeAt(tail, "~~~\n")
        assertStyledAsFresh(box, "opening a fence with no end")
        box.text!!.delete(tail, tail + 4)
        assertStyledAsFresh(box, "removing it")
    }

    @Test
    fun `an edit inside a code block leaves the lines below as they were`() {
        val box = editor(sample)
        val code = sample.indexOf("code")
        box.typeAt(code, "x")
        box.typeAt(code, "\n")
        assertStyledAsFresh(box, "typing in the block")
        box.text!!.delete(code, code + 1)
        assertStyledAsFresh(box, "joining its lines")
    }

    @Test
    fun `front matter that appears, grows and goes is restyled with the lines it held`() {
        val box = editor(sample)
        box.typeAt(0, "---\nk: v\n---\n")
        assertStyledAsFresh(box, "adding front matter")
        box.typeAt(4, "more: x\n")
        assertStyledAsFresh(box, "a line in it")
        val closing = box.fileText().indexOf("---", 3)
        box.text!!.delete(closing, closing + 1)
        assertStyledAsFresh(box, "breaking its end")
        box.typeAt(closing, "-")
        assertStyledAsFresh(box, "mending its end")
        box.text!!.delete(0, 1)
        assertStyledAsFresh(box, "breaking its start")
    }

    @Test
    fun `front matter that comes or goes above a line of dashes restyles the blank line under it`() {
        // With the front matter the dashes are a rule; without it, the underline of the line above.
        val box = editor("---\nk\n...\n---\n\npara\n")
        box.typeAt(0, "x")
        assertStyledAsFresh(box, "breaking the front matter")
        assertLaidOutAsFresh(box, "breaking the front matter")
        box.text!!.delete(0, 1)
        assertStyledAsFresh(box, "mending it")
        assertLaidOutAsFresh(box, "mending it")
    }

    @Test
    fun `a heading made or unmade above blank lines changes the next paragraph's indent`() {
        val box = editor("a\n\n\n\nb\n\nc\n")
        box.typeAt(0, "# ")
        assertStyledAsFresh(box, "making the first line a heading")
        box.text!!.delete(0, 2)
        assertStyledAsFresh(box, "making it a paragraph again")
        val b = box.fileText().indexOf('b')
        box.typeAt(b, "---\n\n")
        assertStyledAsFresh(box, "a rule above b")
    }

    @Test
    fun `a setext underline restyles the line above it`() {
        val box = editor(sample)
        val underline = sample.indexOf("===")
        box.text!!.delete(underline, underline + 3)
        assertStyledAsFresh(box, "removing the underline")
        box.typeAt(underline, "=")
        assertStyledAsFresh(box, "typing it again")
    }

    @Test
    fun `any run of edits leaves the styles a fresh box has`() {
        val random = java.util.Random(SEED)
        val box = editor(sample)
        val alphabet = "`~#*-=>. \nab"
        repeat(FUZZ_EDITS) { i ->
            val s = box.text!!
            val at = random.nextInt(s.length + 1)
            val what = if (s.length > 0 && random.nextInt(3) == 0) {
                val end = (at + 1 + random.nextInt(3)).coerceAtMost(s.length)
                s.delete(at.coerceAtMost(end), end)
                "edit $i: delete $at..$end"
            } else {
                val piece = (0..random.nextInt(3)).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
                s.insert(at, piece)
                "edit $i: insert at $at"
            }
            assertStyledAsFresh(box, what)
        }
    }

    @Test
    fun `typing tells the layout nothing about the spans below the edit`() {
        val text = (1..SECTIONS).joinToString("") { "## Section $it\n\nSome **bold** text.\n\n" }
        val box = editor(text)
        val s = box.text!!
        var notices = 0
        val watcher = object : android.text.SpanWatcher {
            override fun onSpanAdded(text: android.text.Spannable, what: Any, start: Int, end: Int) = Unit

            override fun onSpanRemoved(text: android.text.Spannable, what: Any, start: Int, end: Int) = Unit

            override fun onSpanChanged(text: android.text.Spannable, what: Any, os: Int, oe: Int, ns: Int, ne: Int) {
                if (what.javaClass.simpleName.startsWith("Hybrid")) notices++
            }
        }
        s.setSpan(watcher, 0, s.length, android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        box.typeAt(text.indexOf("Some") + 4, "x")
        // The edited paragraph's own spans may be told; the sections below, several spans each, may not.
        assertTrue("$notices notices for one letter", notices < SECTIONS)
        assertStyledAsFresh(box, "one letter")
    }

    /**
     * The edited box must be laid out exactly as a box given the same text at once is: the room above
     * the text, and every line's start and top.
     */
    private fun assertLaidOutAsFresh(box: HybridEditText, after: String) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        box.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val fresh = editor(box.fileText())
        val a = box.layout
        val b = fresh.layout
        fun lines(l: android.text.Layout) = (0..l.lineCount).map { "${l.getLineStart(it)}@${l.getLineTop(it)}" }
        assertEquals("lines after $after of\n${box.fileText()}", lines(b), lines(a))
        assertEquals(
            "room above the text after $after of\n${box.fileText()}",
            fresh.totalPaddingTop,
            box.totalPaddingTop,
        )
    }

    @Test
    fun `the layout follows styles that change a line's size, with the lines below it`() {
        val box = editor(sample)
        box.typeAt(sample.indexOf("para"), "A longer start, ")
        assertLaidOutAsFresh(box, "typing in a paragraph")
        box.typeAt(0, "\n")
        assertLaidOutAsFresh(box, "a new first line")
        val para = box.fileText().indexOf("A longer")
        box.typeAt(para, "# ")
        assertLaidOutAsFresh(box, "a paragraph made a heading")
        box.text!!.delete(1, 3)
        assertLaidOutAsFresh(box, "a heading made a paragraph")
        val underline = box.fileText().indexOf("===")
        box.text!!.delete(underline, underline + 3)
        assertLaidOutAsFresh(box, "a setext underline removed")
        box.typeAt(box.fileText().indexOf("code"), "longer code line ")
        assertLaidOutAsFresh(box, "typing in a code block")
    }

    @Test
    fun `the layout follows a fence that opens or closes`() {
        val box = editor(sample)
        val fence = sample.indexOf("```")
        box.text!!.delete(fence, fence + 1)
        assertLaidOutAsFresh(box, "the opening fence broken")
        box.typeAt(fence, "`")
        assertLaidOutAsFresh(box, "the opening fence mended")
    }

    @Test
    fun `any run of edits leaves the layout a fresh box has`() {
        val random = java.util.Random(SEED)
        val box = editor(sample)
        val alphabet = "`#*-=> \nabcdefgh"
        repeat(LAYOUT_FUZZ_EDITS) { i ->
            val s = box.text!!
            val at = random.nextInt(s.length + 1)
            if (s.length > 0 && random.nextInt(3) == 0) {
                s.delete(at.coerceAtMost(s.length - 1), (at + 1).coerceAtMost(s.length))
            } else {
                s.insert(at, alphabet[random.nextInt(alphabet.length)].toString())
            }
            assertLaidOutAsFresh(box, "edit $i at $at")
        }
    }

    /** The lines the box breaks [text] into at [width] pixels. */
    private fun linesAt(width: Int, text: String, context: Context = this.context): List<String> {
        val box = HybridEditText(context).apply {
            look = hybridLook(context, DarkColorScheme, ThemeMode.DARK, FontSets.DEFAULT)
            setBodySize(BODY_SP)
            setFileText(text)
            measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, width, measuredHeight)
        }
        val layout = box.layout
        return (0 until layout.lineCount).map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
    }

    @Test
    fun `a heading's hyphenated word breaks after a hyphen and stays on the line of its hash`() {
        val lines = linesAt(NARROW, "# Reader-editor-writer-publisher quadrilateral")
        assertTrue("the word must be too wide for one line, or the case proves nothing: $lines", lines.size > 1)
        assertTrue("the hash keeps the word's start beside it: $lines", lines.first().startsWith("# Reader-"))
        lines.dropLast(1).forEach { line ->
            assertTrue(
                "a line ends after a hyphen or a space: $lines",
                line.last() == '-' || line.last().isWhitespace(),
            )
        }
    }

    @Test
    fun `no word is split where the text has no hyphen, at any width`() {
        // Long plain words, at every width a phone or a tablet column has: a dictionary would split some.
        val text = "## A second-level heading that also runs on long enough to wrap\n\n" +
            "Extraordinarily incomprehensible internationalization notwithstanding, responsibilities " +
            "and considerations accumulate unquestionably.\n"
        for (width in NARROW..WIDE step WIDTH_STEP) {
            val lines = linesAt(width, text)
            lines.forEachIndexed { i, line ->
                val next = lines.getOrNull(i + 1) ?: return@forEachIndexed
                val cutsWord = line.isNotEmpty() && !line.last().isWhitespace() && !next.first().isWhitespace()
                assertTrue("at $width px a line ends inside a word: '$line' | '$next'", !cutsWord || line.last() == '-')
            }
        }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "ja")
    fun `Japanese keeps its locale, which picks the form of the characters it shares with Chinese`() {
        val box = HybridEditText(context)
        assertEquals("ja", box.textLocale.language)
        assertEquals(android.text.Layout.HYPHENATION_FREQUENCY_NONE, box.hyphenationFrequency)
    }

    @Test
    fun `a tap on a box ticks it, a second tap unticks it, and undo takes a tick back`() {
        val box = editor("- [ ] task\n- [x] done")
        box.tapAt(3)
        assertEquals("- [x] task\n- [x] done", box.fileText())
        box.tapAt(3)
        assertEquals("- [ ] task\n- [x] done", box.fileText())
        box.tapAt(box.fileText().indexOf("[x]") + 1)
        assertEquals("- [ ] task\n- [ ] done", box.fileText())
        box.undo()
        assertEquals("- [ ] task\n- [x] done", box.fileText())
    }

    @Test
    fun `a tap on the words of a task item does not tick it`() {
        val box = editor("- [ ] task")
        box.tapAt(8)
        assertEquals("- [ ] task", box.fileText())
    }

    /** A box as the screen configures it for reading: the body size, and the look's own line spacing. */
    private fun readingBox(text: String, width: Int, fontSet: FontSet = FontSets.DEFAULT): HybridEditText =
        HybridEditText(context).apply {
            setPadding(0, 0, 0, 0)
            look = hybridLook(context, DarkColorScheme, ThemeMode.DARK, fontSet)
            setBodySize(BODY_SP)
            setFileText(text)
            measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, width, measuredHeight)
        }

    private fun HybridEditText.lineHeight(line: Int) = layout.getLineBottom(line) - layout.getLineTop(line)

    @Test
    fun `a wrapped heading's lines sit as far apart as the reader sets them`() {
        val box = readingBox("# One two three four five six seven eight nine ten\n\nbody\n", NARROW)
        assertTrue("the heading must wrap, or the case proves nothing", box.layout.getLineForOffset(40) > 0)
        val headingSize = BODY_SP * HeadingScalePlugin.HEADING_SIZE_MULTIPLIERS[0]
        // Lines after the first and before the last carry no padding: the pitch alone.
        val pitch = box.layout.getLineBaseline(1) - box.layout.getLineBaseline(0)
        assertEquals(PilcrowTypography.HEADING_LINE_HEIGHT * headingSize, pitch.toFloat(), PX_TOLERANCE)
    }

    @Test
    fun `a blank line between two paragraphs is the reader's gap between them`() {
        val box = readingBox("first\n\nsecond\n", WIDTH)
        assertEquals(2 * ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP, box.lineHeight(1).toFloat(), PX_TOLERANCE)
        val body = box.lineHeight(0)
        assertTrue("a body line is taller than the gap, as in the reader", body > box.lineHeight(1))
    }

    @Test
    fun `a blank line next to a list item, a quote or a rule is the reader's gap there`() {
        val density = context.resources.displayMetrics.density
        val paragraph = ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP * density
        val other = ProseBlockEntry.PROSE_VERTICAL_PADDING_DP * density
        listOf("- item", "1. item", "- [ ] task", "> quote", "---").forEach { block ->
            val box = readingBox("para\n\n$block\n\npara\n\n$block\n\n$block\n", WIDTH)
            assertEquals("a paragraph, then $block", paragraph + other, box.lineHeight(1).toFloat(), PX_TOLERANCE)
            assertEquals("$block, then a paragraph", other + paragraph, box.lineHeight(3).toFloat(), PX_TOLERANCE)
            assertEquals("$block, then $block", 2 * other, box.lineHeight(7).toFloat(), PX_TOLERANCE)
        }
        // A heading keeps its own padding on its own line; the blank line carries the list's.
        val box = readingBox("# Heading\n\n- item\n\n## Heading\n", WIDTH)
        assertEquals(paragraph + other, box.lineHeight(1).toFloat(), PX_TOLERANCE)
        assertEquals(other + paragraph, box.lineHeight(3).toFloat(), PX_TOLERANCE)
    }

    @Test
    fun `a blank line's gap follows an edit of the line next to it`() {
        val box = editor("para\n\nitem\n\npara\n")
        box.typeAt(6, "- ")
        assertLaidOutAsFresh(box, "a paragraph made a list item")
        assertEquals(listOf("HybridBlankLineSpan1:13-14", "HybridBlankLineSpan1:5-6"), box.blankLines())
        box.text!!.delete(6, 8)
        assertLaidOutAsFresh(box, "a list item made a paragraph")
        assertEquals(listOf("HybridBlankLineSpan0:11-12", "HybridBlankLineSpan0:5-6"), box.blankLines())
    }

    private fun HybridEditText.blankLines() = styles().filter { it.startsWith("HybridBlankLineSpan") }

    /** A box set up as the screen sets it up, paddings included. */
    private fun screenBox(text: String, fontSet: FontSet = FontSets.DEFAULT): HybridEditText =
        HybridEditText(context).apply {
            layoutParams = ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT)
            look = hybridLook(context, DarkColorScheme, ThemeMode.DARK, fontSet)
            configureHybridBox(this, context, DarkColorScheme, fontScale = 1f)
            setFileText(text)
            measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, WIDTH, measuredHeight)
        }

    /** The screen's box: its room above the text and the first line's above its baseline, in px. */
    private fun firstBaseline(text: String, fontSet: FontSet = FontSets.DEFAULT): Int =
        screenBox(text, fontSet).firstBaseline()

    private fun HybridEditText.firstBaseline(): Int = totalPaddingTop + layout.getLineBaseline(0)

    @Test
    @org.robolectric.annotation.Config(qualifiers = DENSE)
    fun `the screen's box starts a reader paragraph's padding below its top`() {
        val density = context.resources.displayMetrics.density
        val paragraph = (ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP * density).toInt()
        assertEquals(paragraph, screenBox("para\n").paddingTop)
    }

    /**
     * How far below its view's top a reader block's first baseline lies: a text view set up as
     * [ProseBlockEntry] sets its own, [paddingDp] above a first line at [scale] times the body size.
     */
    private fun readerFirstBaseline(paddingDp: Float, scale: Float, fontSet: FontSet): Int {
        val line = android.text.SpannableString("Heading")
        line.setSpan(android.text.style.RelativeSizeSpan(scale), 0, line.length, 0)
        val view = android.widget.TextView(context).apply {
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, BODY_SP)
            setLineSpacing(0f, PreviewLineHeightMultiplier)
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, fontSet.readingRegular)
            setPadding(0, (paddingDp * resources.displayMetrics.density).toInt(), 0, 0)
            text = line
            measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, WIDTH, measuredHeight)
        }
        return view.paddingTop + view.layout.getLineBaseline(0)
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = DENSE)
    fun `the first paragraph's baseline is as far below the box's top as a reader paragraph's`() {
        FontSets.ALL.forEach { fontSet ->
            val reader = readerFirstBaseline(ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP, 1f, fontSet)
            assertEquals(fontSet.id, reader, firstBaseline("para\n\nmore\n", fontSet))
        }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = DENSE)
    fun `a first heading's baseline is as far below the box's top as a reader heading's`() {
        FontSets.ALL.forEach { fontSet ->
            HeadingScalePlugin.HEADING_SIZE_MULTIPLIERS.forEachIndexed { i, scale ->
                val reader = readerFirstBaseline(ProseBlockEntry.HEADING_TOP_PADDING_DP, scale, fontSet)
                val heading = "#".repeat(i + 1) + " Heading\n\nbody\n"
                // The heading's extra is rounded on its own, the reader's padding as one.
                assertEquals(
                    "${fontSet.id} level ${i + 1}",
                    reader.toFloat(),
                    firstBaseline(heading, fontSet).toFloat(),
                    1f,
                )
            }
        }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = DENSE)
    fun `a first list item, quote or rule's baseline is as far below the box's top as the reader's`() {
        FontSets.ALL.forEach { fontSet ->
            val reader = readerFirstBaseline(ProseBlockEntry.PROSE_VERTICAL_PADDING_DP, 1f, fontSet)
            SET_APART_BLOCKS.forEach { block ->
                assertEquals("${fontSet.id}: $block", reader, firstBaseline("$block\n\npara\n", fontSet))
            }
        }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = DENSE)
    fun `the first baseline follows an edit that changes what the first line is`() {
        val paragraph = readerFirstBaseline(ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP, 1f, FontSets.DEFAULT)
        val list = readerFirstBaseline(ProseBlockEntry.PROSE_VERTICAL_PADDING_DP, 1f, FontSets.DEFAULT)
        val box = screenBox("item\n\npara\n")
        fun baseline(): Int {
            box.measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            return box.firstBaseline()
        }
        assertEquals("a paragraph", paragraph, baseline())
        box.typeAt(0, "-")
        assertEquals("a dash alone is a paragraph", paragraph, baseline())
        box.typeAt(1, " ")
        assertEquals("a paragraph made a list item", list, baseline())
        val frontMatter = "---\nk: v\n---\n"
        box.typeAt(0, frontMatter)
        // The front matter's first line is the first line now, as it is above a paragraph.
        val aboveParagraph = screenBox(frontMatter + "item\n\npara\n").firstBaseline()
        assertEquals("front matter above the list", aboveParagraph, baseline())
        box.text!!.delete(0, frontMatter.length)
        assertEquals("the front matter gone", list, baseline())
        box.text!!.delete(0, 2)
        assertEquals("a list item made a paragraph", paragraph, baseline())
    }

    @Test
    fun `the room above the text follows edits of the first line as a fresh box has it`() {
        val box = editor("item\n\npara\n")
        box.typeAt(0, "> ")
        assertLaidOutAsFresh(box, "a paragraph made a quote")
        box.text!!.replace(0, 1, "-")
        assertLaidOutAsFresh(box, "a quote made a list item")
        box.typeAt(0, "---\nk: v\n---\n")
        assertLaidOutAsFresh(box, "front matter above the list")
        box.text!!.delete(0, 1)
        assertLaidOutAsFresh(box, "the front matter broken")
        box.text!!.delete(0, box.fileText().indexOf("item"))
        assertLaidOutAsFresh(box, "a list item made a paragraph")
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = DENSE)
    fun `a heading further down stands off the text above it as before, whatever the font's top`() {
        FontSets.ALL.forEach { fontSet ->
            val box = readingBox("body\n\n# Heading\n\nbody\n", WIDTH, fontSet)
            val plain = readingBox("body\n\n# Heading", WIDTH, fontSet)
            val density = context.resources.displayMetrics.density
            val extra =
                (ProseBlockEntry.HEADING_TOP_PADDING_DP - ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP) * density
            val above = box.layout.getLineBaseline(2) - box.layout.getLineTop(2)
            val natural = plain.layout.getLineBaseline(2) - plain.layout.getLineTop(2)
            assertEquals(fontSet.id, extra, (above - natural).toFloat(), PX_TOLERANCE)
        }
    }

    @Test
    fun `a block's last line has no line spacing under it, as a text's last line in the reader`() {
        val box = readingBox("one\ntwo\n\nthree\n", WIDTH)
        val fm = box.paint.fontMetricsInt
        val natural = (fm.descent - fm.ascent).toFloat()
        assertTrue("a line inside the block keeps its spacing", box.lineHeight(0) > natural + PX_TOLERANCE)
        assertEquals(natural, box.lineHeight(1).toFloat(), PX_TOLERANCE)
        // Baseline to baseline across the gap: the font's height and the reader's padding, nothing more.
        val across = box.layout.getLineBaseline(3) - box.layout.getLineBaseline(1)
        assertEquals(natural + 2 * ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP, across.toFloat(), 2 * PX_TOLERANCE)
    }

    @Test
    fun `a heading stands off the text around it as in the reader`() {
        val box = readingBox("before\n\n## Heading\n\nafter\n", WIDTH)
        val plain = readingBox("before\n\n## Heading", WIDTH)
        // Above: the blank line plus the heading's own extra make the reader's 30dp (24 + a paragraph's 6).
        val headingLine = 2
        val natural = plain.lineHeight(headingLine) // the text's last line: the font's own height
        val above = box.lineHeight(1) + (box.layout.getLineBaseline(headingLine) - box.layout.getLineTop(headingLine)) -
            (plain.layout.getLineBaseline(headingLine) - plain.layout.getLineTop(headingLine))
        assertEquals(
            ProseBlockEntry.HEADING_TOP_PADDING_DP + ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP,
            above.toFloat(),
            PX_TOLERANCE,
        )
        // Below: what the heading line adds under its text, plus the blank line, make 18dp (12 + 6).
        val below =
            box.lineHeight(headingLine) -
                (ProseBlockEntry.HEADING_TOP_PADDING_DP - ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP) -
                natural + box.lineHeight(3)
        assertEquals(
            ProseBlockEntry.HEADING_BOTTOM_PADDING_DP + ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP,
            below,
            PX_TOLERANCE,
        )
    }

    @Test
    fun `headings and bold text are the regular face thickened, as the reader draws them`() {
        val box = readingBox("# Heading\n\nsome **bold** and ***both***\n", WIDTH)
        val s = box.text!!
        fun paintAt(offset: Int): android.text.TextPaint {
            val paint = android.text.TextPaint(box.paint)
            s.getSpans(offset, offset + 1, android.text.style.CharacterStyle::class.java).forEach {
                it.updateDrawState(paint)
            }
            return paint
        }
        listOf("Heading", "bold", "both").forEach { word ->
            val paint = paintAt(box.fileText().indexOf(word))
            assertTrue("$word is thickened", paint.isFakeBoldText)
            assertEquals("$word keeps the regular weight's file", false, paint.typeface.isBold)
        }
        assertEquals(false, paintAt(box.fileText().indexOf("some")).isFakeBoldText)
    }

    @Test
    fun `level 1 and 2 headings get the reader's rule, deeper ones none`() {
        val box = readingBox("# One\n\n## Two\n\n### Three\n", WIDTH)
        val rules = box.styles().filter { it.startsWith("HybridHeadingRuleSpan") }
        assertEquals(setOf("HybridHeadingRuleSpan:2-5", "HybridHeadingRuleSpan:10-13"), rules.toSet())
    }

    private companion object {
        const val PX_TOLERANCE = 1.5f

        /** A density at which the font's top and its ascent are whole px apart. */
        const val DENSE = "xxhdpi"
        const val WIDTH = 1080
        const val NARROW = 300
        const val WIDE = 900
        const val WIDTH_STEP = 13
        const val BODY_SP = 17f
        const val SEED = 7L
        const val FUZZ_EDITS = 1500
        const val SECTIONS = 200
        const val LAYOUT_FUZZ_EDITS = 400
        const val TAP_MILLIS = 50L

        /** The first blocks the reader pads as a list, a quote or a rule, not as a paragraph. */
        val SET_APART_BLOCKS = listOf("- item", "1. item", "- [ ] task", "> quote", "---", "***")
    }
}
