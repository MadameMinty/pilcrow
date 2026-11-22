// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.usecase

import com.pilcrowmd.domain.markdown.CalloutBlock
import com.pilcrowmd.domain.markdown.FootnoteReference
import com.pilcrowmd.domain.markdown.InlineMathDelimiters
import com.pilcrowmd.domain.markdown.ReaderDocument
import com.pilcrowmd.domain.markdown.TooDeepDocument
import com.pilcrowmd.domain.markdown.isFrontmatter
import com.pilcrowmd.domain.model.DocumentStatistics
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import java.text.BreakIterator
import java.util.Locale

/**
 * Counts a document's [DocumentStatistics] on the text a reader reads, not on its Markdown source.
 * Blocking and CPU-bound: the caller runs it off the main thread.
 *
 * Markdown is parsed with [parse] (production: the TOC's parity parser) and the reader's footnote and
 * callout passes, then walked:
 *  - counted: prose, link text, image alt text, inline code, code block contents, table cells, the
 *    text inside HTML, a callout's own title, formulas included, as the reader paints their source there;
 *  - not counted: the syntax around them (`#`, emphasis markers, list markers, task boxes, fences,
 *    link and image destinations, HTML tags, footnote markers), front matter, and formulas
 *    (`$…$`, `$$…$$`) anywhere else, which the reader draws as pictures. Their characters as parsed,
 *    spaces left out, count toward the reading time ([DocumentStatistics.formulaCharacters]).
 *
 * Plain text, and a document the reader shows as plain text (too large or too deeply nested to
 * render), is counted as it is.
 *
 * Words follow Unicode word boundaries ([BreakIterator], [wordInstance]): a run of letters or digits is
 * one word, punctuation is none. As word processors count them, a hyphenated word is one word (Android's
 * ICU splits it, the JDK's iterator does not always), and each Han, Hiragana or Katakana character is
 * one word, Chinese and Japanese being written without spaces. Characters are
 * user-perceived characters (grapheme clusters), line breaks not included. A paragraph is any block
 * that shows text: a paragraph, a list item, a heading, a code block, a table row. Headings of every
 * level, 1 to 6, count.
 */
class CountStatisticsUseCase(
    private val parse: (String) -> Node,
    private val wordInstance: () -> BreakIterator = { BreakIterator.getWordInstance(Locale.ROOT) },
) {

    /**
     * [content]'s statistics; [plain] counts it as plain text. [ensureActive] is called once per block
     * or line, so a caller can stop a count nobody waits for by throwing from it.
     * Null when the count ran out of memory.
     */
    @Suppress("SwallowedException") // out of memory is reported as null, not as an error
    fun count(content: String, plain: Boolean, ensureActive: () -> Unit = {}): DocumentStatistics? = try {
        val tree = if (plain) null else markdownTree(markEscapedDollars(content))
        val tally = Tally(wordInstance(), ensureActive)
        if (tree == null) tally.plain(content) else tally.block(tree)
        tally.statistics(lines = lineCount(content), headings = tree?.let { tally.headings })
    } catch (e: OutOfMemoryError) {
        // Sound for the same reason as the reader's own parse: everything allocated here is unreachable now.
        null
    }

    /** The reader's tree for [content], or null when the reader shows it as plain text. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException") // the reader shows it as plain text too
    private fun markdownTree(content: String): Node? = try {
        parse(content).takeUnless { it is TooDeepDocument }
            ?.let { ReaderDocument.transform(it, splitLongParagraphs = false) }
    } catch (e: Exception) {
        null
    }

    /** Running totals over one document; reuses its iterators and buffers for every block. */
    @Suppress("TooManyFunctions") // one per kind of text a document holds, and one per thing counted
    private class Tally(private val wordBreaks: BreakIterator, private val ensureActive: () -> Unit) {
        private var words = 0
        private var characters = 0
        private var nonSpaceCharacters = 0
        private var paragraphs = 0
        private var formulaCharacters = 0
        var headings = 0
            private set

        private val characterBreaks = BreakIterator.getCharacterInstance(Locale.ROOT)

        // One block's inline text, with each code span as CODE and each soft line break as SOFT_BREAK.
        private val inline = StringBuilder()
        private val codeSpans = ArrayList<String>()

        fun statistics(lines: Int, headings: Int?) = DocumentStatistics(
            words = words,
            characters = characters,
            charactersWithoutSpaces = nonSpaceCharacters,
            paragraphs = paragraphs,
            lines = lines,
            headings = headings,
            formulaCharacters = formulaCharacters,
        )

        /** Plain text: a paragraph is a run of lines with text, ended by a blank line. */
        fun plain(content: String) {
            var inParagraph = false
            var start = 0
            while (start <= content.length) {
                ensureActive()
                val end = content.indexOf('\n', start).let { if (it < 0) content.length else it }
                val shows = add(content.substring(start, end))
                if (shows && !inParagraph) paragraphs++
                inParagraph = shows
                start = end + 1
            }
        }

        fun block(node: Node) {
            ensureActive()
            when (node) {
                is Heading -> {
                    headings++
                    paragraph(inlineText(node))
                }
                is Paragraph -> paragraph(inlineText(node))
                is FencedCodeBlock -> if (!node.isFrontmatter()) paragraph(asWritten(node.literal))
                is IndentedCodeBlock -> paragraph(asWritten(node.literal))
                is HtmlBlock -> paragraph(htmlText(asWritten(node.literal)))
                is TableRow -> {
                    var shows = false
                    forEachChild(node) { cell -> shows = add(inlineText(cell)) || shows }
                    if (shows) paragraphs++
                }
                is CalloutBlock -> {
                    node.title?.let { paragraph(it.replace(ESCAPED_DOLLAR, '$')) }
                    forEachChild(node, ::block)
                }
                // Documents, quotes, lists, footnote bodies, a table's head and body: their blocks count.
                else -> forEachChild(node, ::block)
            }
        }

        private fun paragraph(text: String) {
            if (add(text)) paragraphs++
        }

        /** Adds [text]'s words and characters; true when it shows anything but spaces. */
        private fun add(text: String): Boolean {
            if (text.isEmpty()) return false
            words += wordsIn(text)
            val before = nonSpaceCharacters
            characterBreaks.setText(text)
            var start = characterBreaks.first()
            var end = characterBreaks.next()
            while (end != BreakIterator.DONE) {
                val first = text.codePointAt(start)
                if (first != '\n'.code && first != '\r'.code) {
                    characters++
                    if (!isSpace(first)) nonSpaceCharacters++
                }
                start = end
                end = characterBreaks.next()
            }
            return nonSpaceCharacters > before
        }

        /** [text]'s words; a word, a hyphen and a word with nothing between them are one word. */
        private fun wordsIn(text: String): Int {
            var count = 0
            var afterWord = false
            var hyphenAfterWord = false
            wordBreaks.setText(text)
            var start = wordBreaks.first()
            var end = wordBreaks.next()
            while (end != BreakIterator.DONE) {
                val first = text.codePointAt(start)
                val word = Character.isLetterOrDigit(first) && !isCjk(first)
                if (word && hyphenAfterWord) count--
                count += wordsInSegment(text, start, end)
                hyphenAfterWord = afterWord && end - start == 1 && text[start] in HYPHENS
                afterWord = word
                start = end
                end = wordBreaks.next()
            }
            return count
        }

        /** One word for a segment with letters or digits, plus one per Han, Hiragana or Katakana character. */
        private fun wordsInSegment(text: String, start: Int, end: Int): Int {
            var cjk = 0
            var other = false
            var i = start
            while (i < end) {
                val codePoint = text.codePointAt(i)
                when {
                    isCjk(codePoint) -> cjk++
                    Character.isLetterOrDigit(codePoint) -> other = true
                }
                i += Character.charCount(codePoint)
            }
            return cjk + if (other) 1 else 0
        }

        /**
         * [node]'s inline text as the reader shows it: soft breaks as spaces, without task boxes,
         * footnote markers, HTML tags and formulas.
         */
        private fun inlineText(node: Node): String {
            inline.setLength(0)
            codeSpans.clear()
            forEachChild(node, ::appendInline)
            if (node is Paragraph && node.parent is ListItem && node.previous == null) dropTaskBox()
            return withoutFormulas()
        }

        private fun appendInline(node: Node) {
            when (node) {
                is Text -> inline.append(node.literal)
                is Code -> {
                    codeSpans.add(asWritten(node.literal))
                    inline.append(CODE)
                }
                is SoftLineBreak -> inline.append(SOFT_BREAK)
                is HardLineBreak -> inline.append('\n')
                is HtmlInline -> if (node.literal.orEmpty().startsWith("<br", ignoreCase = true)) inline.append('\n')
                is FootnoteReference -> Unit
                // Emphasis, links, images (their alt text), strikethrough, highlight.
                else -> forEachChild(node, ::appendInline)
            }
        }

        private fun dropTaskBox() {
            TASK_BOXES.firstOrNull { inline.startsWith(it) }?.let { inline.delete(0, it.length) }
        }

        /**
         * [inline] with its formulas left out, its code spans put back, its soft breaks as spaces and its
         * escaped dollars as `$`.
         */
        private fun withoutFormulas(): String {
            val formulas = if (inline.indexOf("$") < 0) emptyList() else InlineMathDelimiters.mathRanges(mathSource())
            for (range in formulas) formulaCharacters += formulaLength(range)
            val out = StringBuilder(inline.length)
            var formula = 0
            var code = 0
            for (i in inline.indices) {
                while (formula < formulas.size && formulas[formula].last < i) formula++
                val inFormula = formula < formulas.size && i in formulas[formula]
                when (val c = inline[i]) {
                    CODE -> {
                        val literal = codeSpans.getOrNull(code++)
                        if (!inFormula) out.append(literal ?: c)
                    }
                    else -> if (!inFormula) out.append(shown(c))
                }
            }
            return out.toString()
        }

        /** The formula at [range] of [inline]: its parsed text without delimiters and spaces; a code span is one. */
        private fun formulaLength(range: IntRange): Int {
            val delimiter = if (inline[range.first + 1] == '$') 2 else 1
            var length = 0
            for (i in range.first + delimiter..range.last - delimiter) {
                val c = inline[i]
                if (c != SOFT_BREAK && !isSpace(c.code)) length++
            }
            return length
        }

        private fun shown(c: Char): Char = when (c) {
            SOFT_BREAK -> ' '
            ESCAPED_DOLLAR -> '$'
            else -> c
        }

        /**
         * [inline] as the formula scan reads it. Its backslashes and backticks are already unescaped
         * text, so they become plain letters: they neither escape a `$` nor open a code span here.
         */
        private fun mathSource(): String {
            val source = StringBuilder(inline.length)
            for (c in inline) {
                source.append(
                    when (c) {
                        SOFT_BREAK -> '\n'
                        '\\', '`' -> 'x'
                        else -> c
                    },
                )
            }
            return source.toString()
        }

        /** Code or HTML as written: an escaped dollar keeps its backslash. */
        private fun asWritten(literal: String?): String = literal.orEmpty().replace(ESCAPED_DOLLAR.toString(), "\\$")

        /** An HTML block's text without its tags, its white space collapsed as a browser does. */
        private fun htmlText(literal: String): String =
            literal.replace(HTML_TAG, " ").replace(WHITE_SPACE_RUN, " ").trim()

        private inline fun forEachChild(node: Node, action: (Node) -> Unit) {
            var child = node.firstChild
            while (child != null) {
                action(child)
                child = child.next
            }
        }
    }

    private companion object {
        // Private-use characters that stand for a code span and a soft line break in a block's inline text.
        val CODE = Char(0xE000)
        val SOFT_BREAK = Char(0xE001)

        // Stands for an escaped `\$` in the parsed text: never a formula delimiter. A punctuation mark
        // (U+2E3C), as `\` and `$` are, so emphasis next to it parses as next to `\$`.
        val ESCAPED_DOLLAR = Char(0x2E3C)

        /** [content] with each escaped `\$` as [ESCAPED_DOLLAR]; as it is when it holds that mark already. */
        fun markEscapedDollars(content: String): String {
            if (!content.contains("\\$") || content.indexOf(ESCAPED_DOLLAR) >= 0) return content
            val marked = StringBuilder(content.length)
            var backslashes = 0
            for (c in content) {
                if (c == '$' && backslashes % 2 == 1) {
                    marked.setLength(marked.length - 1)
                    marked.append(ESCAPED_DOLLAR)
                } else {
                    marked.append(c)
                }
                backslashes = if (c == '\\') backslashes + 1 else 0
            }
            return marked.toString()
        }

        // Hyphen-minus, hyphen, non-breaking hyphen.
        const val HYPHENS = "-\u2010\u2011"

        // What the reader draws as a checkbox at the start of a list item.
        val TASK_BOXES = listOf("[ ] ", "[x] ", "[X] ")
        val HTML_TAG = Regex("""<!--[\s\S]*?-->|<[^>]*>""")
        val WHITE_SPACE_RUN = Regex("""\s+""")

        // Katakana's long vowel mark is in the Common script, but is written as part of a Katakana word.
        const val KATAKANA_LONG_VOWEL = 0x30FC
        const val FIRST_CJK = 0x2E80

        fun isCjk(codePoint: Int): Boolean = codePoint >= FIRST_CJK &&
            (codePoint == KATAKANA_LONG_VOWEL || Character.UnicodeScript.of(codePoint) in CJK_SCRIPTS)

        val CJK_SCRIPTS = setOf(
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
        )

        fun isSpace(codePoint: Int): Boolean = Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)

        /** The file's lines: none when empty, and a final line break does not start another. */
        fun lineCount(content: String): Int {
            if (content.isEmpty()) return 0
            var lines = 1
            for (c in content) if (c == '\n') lines++
            return if (content.endsWith('\n')) lines - 1 else lines
        }
    }
}
