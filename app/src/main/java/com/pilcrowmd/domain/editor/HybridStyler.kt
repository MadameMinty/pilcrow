// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

/** What a run of Hybrid-mode text is drawn as. The symbols stay in the text; only their look changes. */
enum class HybridStyle {
    /** The `#`s of an ATX heading with the spaces after them, or a setext underline: the heading's size, muted. */
    HEADING_MARKER,

    /** A heading's words: the heading size and weight. `level` is 1 to 6. */
    HEADING_TEXT,

    /** Any other Markdown symbol: emphasis delimiters, backticks, link brackets, table pipes, trailing `#`s. */
    MARKER,

    /** A list bullet or number with its delimiter. */
    LIST_MARKER,

    /** The `[ ]` of a task list item. */
    TASK_UNCHECKED,

    /** The `[x]` of a task list item. */
    TASK_CHECKED,

    /** A `>` quote marker. */
    QUOTE_MARKER,

    BOLD,
    ITALIC,
    BOLD_ITALIC,
    STRIKETHROUGH,

    /** The text inside a code span. */
    CODE,

    /** A line inside a fenced code block (an empty one takes its newline, so there is a line to paint). */
    CODE_BLOCK,

    /** A fence line: the backticks or tildes with any info string. */
    CODE_FENCE,

    /** The words of a link or an image. */
    LINK_TEXT,

    /** A link's destination, with its title if any. */
    LINK_URL,

    /** A table row, drawn in the code font so its columns line up. */
    TABLE,

    /** A line of YAML front matter, delimiters included. */
    META,

    /** A thematic break. */
    RULE,

    /**
     * A blank line outside a code block, with its newline: the gap between two blocks. `level` is how
     * many of the lines above and below it (0 to 2) are a list item, a quote or a thematic break, the
     * blocks the reader sets further from their neighbors than a paragraph.
     */
    BLANK,

    /**
     * The newline of a block's last line, where a blank line follows outside a code block. The reader
     * ends a block there, and the block's last line has no line spacing after it.
     */
    BLOCK_END,

    /**
     * The first line of a paragraph that starts indented, as the reader indents it (F51): not the
     * first paragraph at the top or after a heading, a thematic break, front matter or an HTML line.
     * Only when asked for ([HybridStyler.style]'s `indents`).
     */
    PARAGRAPH_START,
}

/**
 * [style] on `[start, end)` of the text; [level] is a heading's level, a [HybridStyle.BLANK] line's
 * count of neighbors, and 0 for everything else.
 */
data class StyleRun(
    val start: Int,
    val end: Int,
    val style: HybridStyle,
    val level: Int = 0,
    /** On a code line ([HybridStyle.CODE_BLOCK], [HybridStyle.CODE_FENCE]): the fence still open after it. */
    val fenceAfter: OpenFence? = null,
)

/** A fenced code block's opening fence: what closes it is a run of [char], at least [length] long. */
data class OpenFence(val char: Char, val length: Int)

/** The styles of some lines, and the fence still open after the last of them. */
class Styled(val runs: List<StyleRun>, val fenceAtEnd: OpenFence?)

/**
 * The styles Hybrid mode draws a Markdown text with. Every symbol stays where it is, so the text
 * behind the styles is the file's own, and offsets never need mapping.
 *
 * A line is read on its own, as the source editor's grammar reads it, with two exceptions that
 * need their neighbours: a fenced code block, whose fences decide the lines between them, and a
 * setext heading, whose `===`/`---` underline styles the line above. Inline styles never cross a
 * line ([InlineScanner]). Not a CommonMark parser: the aim is a faithful look while typing, not a
 * rendering.
 *
 * No run is ever empty, and runs of different kinds may nest (a bold word inside a heading).
 */
@Suppress("TooManyFunctions") // One per shape a line can take, and the questions the editor asks of the text.
object HybridStyler {

    private const val MAX_FENCE_INDENT = 3
    private const val SETEXT_H1 = 1
    private const val SETEXT_H2 = 2
    private const val ATX_CLOSING_GROUP = 3

    private val LEAD = Regex("""^([ \t]*)((?:>[ \t]*)*)""")
    private val ATX_HEADING = Regex("""^(#{1,6})(?:[ \t]+(.*?))??(?:[ \t]+(#+))?[ \t]*$""")
    private val THEMATIC_BREAK = Regex("""^([-*_])[ \t]*(?:\1[ \t]*){2,}$""")
    private val SETEXT_UNDERLINE = Regex("""^(=+|-+)[ \t]*$""")
    private val LIST_MARKER = Regex("""^([-*+]|\d{1,9}[.)])([ \t]+)""")
    private val TASK_BOX = Regex("""^\[([ xX])\](?=[ \t]|$)""")
    private val FENCE = Regex("""^(`{3,}|~{3,})(.*)$""")
    private val FRONTMATTER_END = Regex("""^(---|\.\.\.)[ \t]*$""")

    /**
     * The styles of the lines of [text] that touch `[from, to]`: every line whose end is at or after
     * [from] and whose start is at or before [to]. The lines before them are read only for what they
     * decide (an open fence, front matter). Callers pass line bounds; with [from] == [to] on an
     * empty line, that line.
     */
    fun runs(text: CharSequence, from: Int = 0, to: Int = text.length): List<StyleRun> = style(text, from, to).runs

    /**
     * [runs], without reading the text from its top: reading starts at [readFrom], a line start at or
     * before [from], where [fenceAtReadFrom] is the fence open. A caller that kept each code line's
     * [StyleRun.fenceAfter] knows it. The line at [readFrom] is read as if no paragraph came before
     * it, so start a line or two early when the first styled line may be a setext underline.
     */
    // One loop over the lines, and the three things a line can be in; the reading place and the options.
    @Suppress("CyclomaticComplexMethod", "LongParameterList")
    fun style(
        text: CharSequence,
        from: Int,
        to: Int,
        readFrom: Int = 0,
        fenceAtReadFrom: OpenFence? = null,
        indents: Boolean = false,
    ): Styled {
        val out = ArrayList<StyleRun>()
        val frontmatterEnd = frontMatterEnd(text)
        val lines = LineReader(text, readFrom)
        var fence: OpenFence? = fenceAtReadFrom
        var previous = LineKind.OTHER
        var aboveSetApart = false
        var firstStyled = -1
        while (lines.next()) {
            val start = lines.start
            val end = lines.end
            if (start > to) break
            val emit = if (end >= from) out else null
            if (emit != null && firstStyled < 0) firstStyled = start
            val open = fence
            var setApart = false
            var blank = false
            previous = when {
                start < frontmatterEnd -> {
                    emit?.add(StyleRun(start, end, HybridStyle.META))
                    LineKind.OTHER
                }
                open != null -> {
                    val closes = isClosingFence(text, start, end, open)
                    val style = if (closes) HybridStyle.CODE_FENCE else HybridStyle.CODE_BLOCK
                    if (closes) fence = null
                    // An empty code line takes its newline, so the block's background has a line to paint.
                    val runEnd = if (end > start) end else (end + 1).coerceAtMost(text.length)
                    if (runEnd > start) emit?.add(StyleRun(start, runEnd, style, fenceAfter = fence))
                    LineKind.OTHER
                }
                else -> {
                    val line = styleLine(text, start, end, emit, previous)
                    val indented = indents && line === PARAGRAPH_LINE && startsIndented(text, start, frontmatterEnd)
                    if (indented) emit?.add(StyleRun(start, end, HybridStyle.PARAGRAPH_START))
                    fence = line.opensFence
                    setApart = line.setApart
                    blank = line === BLANK_LINE
                    if (fence == null && endsBlock(text, start, end)) {
                        emit?.add(StyleRun(end, end + 1, HybridStyle.BLOCK_END))
                    }
                    line.kind
                }
            }
            // With its newline, so there is a character to carry the gap's height; the last line has none.
            if (blank && emit != null && end < text.length) {
                // The line below follows a blank one, so it is no setext underline.
                val below = styleLine(text, end + 1, lineEnd(text, end + 1), null, LineKind.OTHER)
                val neighbors = listOf(aboveSetApart, below.setApart).count { it }
                emit.add(StyleRun(start, end + 1, HybridStyle.BLANK, neighbors))
            }
            aboveSetApart = setApart
        }
        // A setext underline styles the line above it too; above the first styled line, that is not asked for.
        if (firstStyled > 0) out.removeAll { it.start < firstStyled }
        return Styled(out, fence)
    }

    /**
     * Whether the paragraph line at [start] begins an indented paragraph: it starts the paragraph (a
     * blank line or a closing fence above it) at the margin, is no HTML, and the last line with text above it is
     * no heading, thematic break, setext underline, HTML line or front matter. Reads the lines above
     * itself, so a caller that starts reading below them still gets the answer.
     */
    @Suppress("ReturnCount")
    private fun startsIndented(text: CharSequence, start: Int, frontmatterEnd: Int): Boolean {
        // At the margin: an indented line may continue a list item. Not an HTML line, which the reader keeps apart.
        if (start == 0 || start <= frontmatterEnd || text[start] in " \t<") return false
        var lineEnd = start - 1
        var lineStart = lineStartBefore(text, lineEnd)
        // Text right above: the same paragraph, or a list item or quote it continues; a fence it follows.
        if (!text.subSequence(lineStart, lineEnd).isBlank()) {
            return FENCE.containsMatchIn(text.subSequence(lineStart, lineEnd).trimStart())
        }
        while (text.subSequence(lineStart, lineEnd).isBlank()) {
            if (lineStart == 0) return false
            lineEnd = lineStart - 1
            lineStart = lineStartBefore(text, lineEnd)
        }
        if (lineStart < frontmatterEnd) return false
        val above = text.subSequence(lineStart, lineEnd).trim()
        val sectionStart = ATX_HEADING.matches(above) ||
            THEMATIC_BREAK.matches(above) ||
            SETEXT_UNDERLINE.matches(above) ||
            above.startsWith('<')
        return !sectionStart
    }

    /** The start of the line whose end (its newline, or the text's end) is at [lineEnd]. */
    private fun lineStartBefore(text: CharSequence, lineEnd: Int): Int {
        var i = lineEnd
        while (i > 0 && text[i - 1] != '\n') i--
        return i
    }

    /** What a line was, as far as the next line's setext underline needs to know. */
    private enum class LineKind { PARAGRAPH, OTHER }

    /** [setApart]: a line of a list item, a quote or a thematic break. */
    private class LineResult(val kind: LineKind, val opensFence: OpenFence? = null, val setApart: Boolean = false)

    private val OTHER_LINE = LineResult(LineKind.OTHER)
    private val BLANK_LINE = LineResult(LineKind.OTHER)
    private val SET_APART_LINE = LineResult(LineKind.OTHER, setApart = true)
    private val PARAGRAPH_LINE = LineResult(LineKind.PARAGRAPH)

    /**
     * Styles one line outside a fence (into [out] when non-null). The shapes a line can take, in the
     * order CommonMark tries them, read top to bottom.
     */
    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    private fun styleLine(
        text: CharSequence,
        start: Int,
        end: Int,
        out: MutableList<StyleRun>?,
        previous: LineKind,
    ): LineResult {
        val line = text.subSequence(start, end)
        if (line.isBlank()) return BLANK_LINE
        val lead = LEAD.find(line) ?: return OTHER_LINE
        val indent = lead.groupValues[1].length
        val quotes = lead.groupValues[2]
        val bodyStart = start + indent + quotes.length
        quotes.forEachIndexed { i, ch ->
            if (ch == '>') out?.add(StyleRun(start + indent + i, start + indent + i + 1, HybridStyle.QUOTE_MARKER))
        }
        val body = text.subSequence(bodyStart, end)
        val quoted = quotes.isNotEmpty()
        val inQuote = if (quoted) SET_APART_LINE else OTHER_LINE

        val fence = fenceOpening(body)
        if (fence != null) {
            out?.add(StyleRun(bodyStart, end, HybridStyle.CODE_FENCE, fenceAfter = fence))
            return LineResult(LineKind.OTHER, fence, quoted)
        }
        val underline = if (quotes.isEmpty() && previous == LineKind.PARAGRAPH) SETEXT_UNDERLINE.find(body) else null
        if (underline != null) {
            val level = if (underline.groupValues[1][0] == '=') SETEXT_H1 else SETEXT_H2
            if (out != null) {
                restyleAsSetextHeading(out, text, start, level)
                out.add(StyleRun(bodyStart, end, HybridStyle.HEADING_MARKER, level))
            }
            return OTHER_LINE
        }
        ATX_HEADING.find(body)?.let { m ->
            if (out != null) styleAtxHeading(text, bodyStart, m, out)
            return inQuote
        }
        if (THEMATIC_BREAK.matches(body)) {
            out?.add(StyleRun(bodyStart, end, HybridStyle.RULE))
            return SET_APART_LINE
        }
        if (body.startsWith('|')) {
            if (out != null) styleTableRow(body, bodyStart, out)
            return inQuote
        }
        val contentStart = styleListMarker(text, body, bodyStart, end, out)
        if (out != null) InlineScanner(text, out).scan(contentStart, end, 0)
        return if (contentStart == bodyStart && !quoted) PARAGRAPH_LINE else SET_APART_LINE
    }

    /** The fence [body] opens, or null. A backtick fence's info string may not hold a backtick (CommonMark). */
    private fun fenceOpening(body: CharSequence): OpenFence? {
        val m = FENCE.find(body) ?: return null
        val marker = m.groupValues[1]
        return if (marker[0] == '~' || !m.groupValues[2].contains('`')) OpenFence(marker[0], marker.length) else null
    }

    private fun styleTableRow(body: CharSequence, bodyStart: Int, out: MutableList<StyleRun>) {
        out.add(StyleRun(bodyStart, bodyStart + body.length, HybridStyle.TABLE))
        body.forEachIndexed { i, ch ->
            if (ch == '|' && !body.escaped(i)) out.add(StyleRun(bodyStart + i, bodyStart + i + 1, HybridStyle.MARKER))
        }
    }

    /** Styles a list marker and its task box, if any; returns where the item's own text starts. */
    private fun styleListMarker(
        text: CharSequence,
        body: CharSequence,
        bodyStart: Int,
        end: Int,
        out: MutableList<StyleRun>?,
    ): Int {
        val marker = LIST_MARKER.find(body) ?: return bodyStart
        out?.add(StyleRun(bodyStart, bodyStart + marker.groupValues[1].length, HybridStyle.LIST_MARKER))
        var contentStart = bodyStart + marker.value.length
        TASK_BOX.find(text.subSequence(contentStart, end))?.let { box ->
            val style = if (box.groupValues[1] == " ") HybridStyle.TASK_UNCHECKED else HybridStyle.TASK_CHECKED
            out?.add(StyleRun(contentStart, contentStart + box.value.length, style))
            contentStart += box.value.length
        }
        return contentStart
    }

    private fun styleAtxHeading(text: CharSequence, bodyStart: Int, m: MatchResult, out: MutableList<StyleRun>) {
        val level = m.groupValues[1].length
        val words = m.groups[2]?.takeIf { it.value.isNotEmpty() }
        // The marker takes the spaces after it, so the whole line is drawn at the heading's size.
        val markerEnd = if (words != null) bodyStart + words.range.first else bodyStart + level
        out.add(StyleRun(bodyStart, markerEnd, HybridStyle.HEADING_MARKER, level))
        if (words != null) {
            val s = bodyStart + words.range.first
            val e = bodyStart + words.range.last + 1
            out.add(StyleRun(s, e, HybridStyle.HEADING_TEXT, level))
            InlineScanner(text, out).scan(s, e, 0)
        }
        val closing = m.groups[ATX_CLOSING_GROUP]
        if (closing != null) {
            val s = bodyStart + closing.range.first
            out.add(StyleRun(s, s + closing.value.length, HybridStyle.HEADING_MARKER, level))
        }
    }

    /** The line above a setext underline becomes the heading: its paragraph runs go, heading runs come. */
    private fun restyleAsSetextHeading(
        out: MutableList<StyleRun>,
        text: CharSequence,
        underlineStart: Int,
        level: Int,
    ) {
        val lineEnd = underlineStart - 1 // the "\n" before the underline
        if (lineEnd < 0) return
        var lineStart = lineEnd
        while (lineStart > 0 && text[lineStart - 1] != '\n') lineStart--
        out.removeAll { it.start >= lineStart && it.end <= lineEnd }
        var s = lineStart
        while (s < lineEnd && (text[s] == ' ' || text[s] == '\t')) s++
        if (s < lineEnd) {
            out.add(StyleRun(s, lineEnd, HybridStyle.HEADING_TEXT, level))
            InlineScanner(text, out).scan(s, lineEnd, 0)
        }
    }

    private fun isClosingFence(text: CharSequence, start: Int, end: Int, fence: OpenFence): Boolean {
        var i = start
        while (i < end && i - start < MAX_FENCE_INDENT && text[i] == ' ') i++
        var count = 0
        while (i < end && text[i] == fence.char) {
            i++
            count++
        }
        if (count < fence.length) return false
        while (i < end) if (text[i] == ' ' || text[i] == '\t') i++ else return false
        return true
    }

    /**
     * Whether the text's first line is a list item, a quote or a thematic break, which the reader
     * pads more than a paragraph as a first block. A front matter line is none of them.
     */
    fun startsSetApart(text: CharSequence, frontMatterEnd: Int = frontMatterEnd(text)): Boolean =
        frontMatterEnd == 0 && styleLine(text, 0, lineEnd(text, 0), null, LineKind.OTHER).setApart

    /** Where the front matter ends (the offset after its closing line's newline), or 0 for none. */
    fun frontMatterEnd(text: CharSequence): Int {
        if (!text.startsWith("---")) return 0
        var i = "---".length
        while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
        if (i >= text.length || text[i] != '\n') return 0
        var lineStart = i + 1
        while (lineStart < text.length) {
            var lineEnd = lineStart
            while (lineEnd < text.length && text[lineEnd] != '\n') lineEnd++
            // The first character decides for nearly every line, without a regex or a copy.
            val first = text[lineStart]
            if ((first == '-' || first == '.') && FRONTMATTER_END.matches(text.subSequence(lineStart, lineEnd))) {
                return if (lineEnd < text.length) lineEnd + 1 else lineEnd
            }
            lineStart = lineEnd + 1
        }
        return 0
    }

    /** Walks a text line by line; [start] and [end] exclude the newline. */
    private class LineReader(private val text: CharSequence, private val from: Int = 0) {
        var start = from
            private set
        var end = -1
            private set

        fun next(): Boolean {
            if (end >= text.length) return false
            start = if (end < 0) from else end + 1
            var e = start
            while (e < text.length && text[e] != '\n') e++
            end = e
            return true
        }
    }
}

/** Whether the character at [i] is preceded by an odd number of backslashes. */
private fun CharSequence.escaped(i: Int): Boolean {
    var backslashes = 0
    var k = i - 1
    while (k >= 0 && this[k] == '\\') {
        backslashes++
        k--
    }
    return backslashes % 2 == 1
}

/** The length of the run of [c]s starting at [at], within [to]. */
private fun CharSequence.runOf(at: Int, to: Int, c: Char): Int {
    var n = 0
    while (at + n < to && this[at + n] == c) n++
    return n
}

/**
 * The inline styles of one line of [text], added to [out]: code spans, emphasis, strikethrough,
 * links, images and autolinks. Left to right, nearest closer wins, a code span hides what is inside
 * it, and emphasis nests to [MAX_DEPTH].
 */
private class InlineScanner(private val text: CharSequence, private val out: MutableList<StyleRun>) {

    /** Inline styles in `[from, to)`. */
    fun scan(from: Int, to: Int, depth: Int) {
        if (depth > MAX_DEPTH) return
        var i = from
        while (i < to) {
            val c = text[i]
            val next = when {
                c == '\\' -> i + 2
                c == '`' -> codeSpan(i, to)
                // A `!` is tried as an image; without a `[` after it, link finds no bracket and styles nothing.
                c == '!' || c == '[' -> link(if (c == '!') i + 1 else i, to, depth)
                c == '<' -> autolink(i, to)
                c == '*' || c == '_' || c == '~' -> emphasis(i, to, depth)
                else -> 0
            }
            i = if (next > i) next else i + 1
        }
    }

    /** A code span opening at [at]: styles it and returns the offset after its closing run, or 0. */
    private fun codeSpan(at: Int, to: Int): Int {
        val close = codeSpanClose(at, to) ?: return 0
        val ticks = text.runOf(at, to, '`')
        out.add(StyleRun(at, at + ticks, HybridStyle.MARKER))
        if (close > at + ticks) out.add(StyleRun(at + ticks, close, HybridStyle.CODE))
        out.add(StyleRun(close, close + ticks, HybridStyle.MARKER))
        return close + ticks
    }

    /** The offset of the run closing the code span that opens at [at], or null. */
    private fun codeSpanClose(at: Int, to: Int): Int? {
        val ticks = text.runOf(at, to, '`')
        var i = at + ticks
        while (i < to) {
            if (text[i] == '`') {
                val n = text.runOf(i, to, '`')
                if (n == ticks) return i
                i += n
            } else {
                i++
            }
        }
        return null
    }

    /**
     * Emphasis opening at [at]: `*`/`_` runs of one (italic), two (bold) or three (both), `~~`
     * (strikethrough). Returns the offset after the closing run, or 0 when there is none.
     */
    @Suppress("ReturnCount")
    private fun emphasis(at: Int, to: Int, depth: Int): Int {
        val c = text[at]
        val length = delimiterLength(c, text.runOf(at, to, c)) ?: return 0
        val open = at + length
        if (open >= to || text[open].isWhitespace()) return 0
        // `_` inside a word (snake_case) is not emphasis.
        if (c == '_' && at > 0 && text[at - 1].isLetterOrDigit()) return 0
        val close = findClosing(open, to, c, length) ?: return 0
        out.add(StyleRun(at, open, HybridStyle.MARKER))
        out.add(StyleRun(open, close, emphasisStyle(c, length)))
        out.add(StyleRun(close, close + length, HybridStyle.MARKER))
        scan(open, close, depth + 1)
        return close + length
    }

    /** How many of a [run] of [c]s open an emphasis, or null when none can. */
    private fun delimiterLength(c: Char, run: Int): Int? = when {
        c == '~' -> if (run == STRIKE_LENGTH) STRIKE_LENGTH else null
        run >= BOLD_ITALIC_LENGTH -> BOLD_ITALIC_LENGTH
        else -> run
    }

    private fun emphasisStyle(c: Char, length: Int): HybridStyle = when {
        c == '~' -> HybridStyle.STRIKETHROUGH
        length == BOLD_ITALIC_LENGTH -> HybridStyle.BOLD_ITALIC
        length == BOLD_LENGTH -> HybridStyle.BOLD
        else -> HybridStyle.ITALIC
    }

    /** The first run of at least [length] [c]s after [from] that follows a non-space, or null. */
    private fun findClosing(from: Int, to: Int, c: Char, length: Int): Int? {
        var i = from
        while (i < to) {
            val ch = text[i]
            when {
                ch == '\\' -> i += 2
                // A code span is skipped whole, so a delimiter inside it never closes anything.
                ch == '`' -> {
                    val close = codeSpanClose(i, to)
                    i = if (close != null) close + text.runOf(close, to, '`') else i + text.runOf(i, to, '`')
                }
                ch == c -> {
                    val n = text.runOf(i, to, c)
                    val wordAfter = i + n < to && text[i + n].isLetterOrDigit()
                    val closes = n >= length && i > from && !text[i - 1].isWhitespace() && (c != '_' || !wordAfter)
                    if (closes) return i
                    i += n
                }
                else -> i++
            }
        }
        return null
    }

    /**
     * `[text](destination)` opening at [at], the `[`; an image when a `!` precedes it. Returns the
     * offset after the `)`, or 0.
     */
    @Suppress("ReturnCount")
    private fun link(at: Int, to: Int, depth: Int): Int {
        val closeBracket = matching(at, to, '[', ']')
        if (closeBracket < 0 || closeBracket + 1 >= to || text[closeBracket + 1] != '(') return 0
        val closeParen = matching(closeBracket + 1, to, '(', ')')
        if (closeParen < 0) return 0
        val imageBang = at > 0 && text[at - 1] == '!' && !text.escaped(at - 1)
        out.add(StyleRun(if (imageBang) at - 1 else at, at + 1, HybridStyle.MARKER))
        if (closeBracket > at + 1) {
            out.add(StyleRun(at + 1, closeBracket, HybridStyle.LINK_TEXT))
            scan(at + 1, closeBracket, depth + 1)
        }
        out.add(StyleRun(closeBracket, closeBracket + 2, HybridStyle.MARKER))
        if (closeParen > closeBracket + 2) out.add(StyleRun(closeBracket + 2, closeParen, HybridStyle.LINK_URL))
        out.add(StyleRun(closeParen, closeParen + 1, HybridStyle.MARKER))
        return closeParen + 1
    }

    /** The offset of the [close] matching the [open] at [at], nesting counted and escapes skipped, or -1. */
    private fun matching(at: Int, to: Int, open: Char, close: Char): Int {
        var depth = 0
        var i = at
        while (i < to) {
            when (text[i]) {
                '\\' -> i++
                open -> depth++
                close -> if (--depth == 0) return i
            }
            i++
        }
        return -1
    }

    /** `<scheme:…>` at [at]. Returns the offset after `>`, or 0. */
    private fun autolink(at: Int, to: Int): Int {
        var i = at + 1
        var sawColon = false
        while (i < to) {
            val ch = text[i]
            when {
                ch == '>' -> {
                    if (!sawColon) return 0
                    out.add(StyleRun(at, at + 1, HybridStyle.MARKER))
                    out.add(StyleRun(at + 1, i, HybridStyle.LINK_TEXT))
                    out.add(StyleRun(i, i + 1, HybridStyle.MARKER))
                    return i + 1
                }
                ch == ':' -> sawColon = true
                ch.isWhitespace() || ch == '<' -> return 0
            }
            i++
        }
        return 0
    }

    private companion object {
        const val MAX_DEPTH = 4
        const val STRIKE_LENGTH = 2
        const val BOLD_LENGTH = 2
        const val BOLD_ITALIC_LENGTH = 3
    }
}

/** The end of the line that starts at [start]: its newline's offset, or the text's length. */
private fun lineEnd(text: CharSequence, start: Int): Int {
    var end = start
    while (end < text.length && text[end] != '\n') end++
    return end
}

/** Whether the line `[start, end)` has text and the line after it is blank and not the text's last. */
private fun endsBlock(text: CharSequence, start: Int, end: Int): Boolean {
    if (end >= text.length || text.subSequence(start, end).isBlank()) return false
    val nextEnd = lineEnd(text, end + 1)
    // Like a blank line itself: the text's last line is no gap.
    return nextEnd < text.length && text.subSequence(end + 1, nextEnd).isBlank()
}
