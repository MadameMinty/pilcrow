// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.usecase

import com.pilcrowmd.domain.model.DocumentStatistics
import com.pilcrowmd.largefile.LargeMarkdownFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

/** The Statistics dialog's counts: on the text a reader reads, not on the Markdown source. */
class CountStatisticsUseCaseTest {

    private val useCase = CountStatisticsUseCase(ParseMarkdownHeadingsUseCase()::parseTree)

    private fun markdown(content: String): DocumentStatistics = requireNotNull(useCase.count(content, plain = false))

    private fun plain(content: String): DocumentStatistics = requireNotNull(useCase.count(content, plain = true))

    @Test
    fun markdownSyntaxIsNotCounted() {
        val stats = markdown(
            "# Title\n\n" +
                "Some **bold** and *italic* text with a [link](https://example.com/a/long/path) " +
                "and ![alt words](pictures/photo.png).\n\n" +
                "- one\n- two\n\n" +
                "Inline <span class=\"note\">tagged</span> text.\n",
        )
        // Title | Some bold and italic text with a link and alt words | one | two | Inline tagged text
        assertEquals(1 + 11 + 1 + 1 + 3, stats.words)
        assertEquals(1, stats.headings)
        assertEquals(5, stats.paragraphs)
    }

    @Test
    fun charactersAreTheShownTextWithASpaceForEachSoftBreak() {
        val stats = markdown("**Hi** there,\n_you_.\n")
        // "Hi there, you."
        assertEquals(14, stats.characters)
        assertEquals(12, stats.charactersWithoutSpaces)
    }

    @Test
    fun polishWordsAndLetters() {
        val stats = markdown("Zażółć gęślą jaźń.\n")
        assertEquals(3, stats.words)
        assertEquals(18, stats.characters)
        assertEquals(16, stats.charactersWithoutSpaces)
    }

    @Test
    fun ukrainianWords() {
        assertEquals(4, markdown("Привіт, світе! Як справи?\n").words)
    }

    @Test
    fun chineseCountsEachCharacterAsAWord() {
        val stats = markdown("我爱读书。\n")
        assertEquals(4, stats.words)
        assertEquals(5, stats.characters)
    }

    @Test
    fun japaneseCountsEachKanjiAndKanaAsAWord() {
        // 日本語 (3) の (1) テキスト (4); コーヒー keeps its long vowel mark (4).
        assertEquals(8, markdown("日本語のテキスト\n").words)
        assertEquals(4, markdown("コーヒー\n").words)
    }

    @Test
    fun latinNextToChineseIsAWordOfItsOwn() {
        assertEquals(1 + 5, markdown("Kotlin是一种语言\n").words)
    }

    @Test
    fun numbersAreWordsAndPunctuationIsNot() {
        assertEquals(8, markdown("Version 2.5 has 1,234 users and 3 bugs.\n").words)
        assertEquals(0, markdown("— … !!! ? -- * ;\n").words)
    }

    @Test
    fun aHyphenatedWordIsOneWord() {
        // The JDK's iterator splits "COVID-19" and "3-4", and keeps "well-known" whole.
        assertEquals(5, markdown("COVID-19 and 3-4 well-known x\u2010y\n").words)
        // Spaced or leading hyphens join nothing.
        assertEquals(3, markdown("Pages 3 - 4\n").words)
        assertEquals(2, markdown("a -5\n").words)
    }

    @Test
    fun anEmojiIsOneCharacter() {
        val stats = markdown("👍🏽 ok\n")
        assertEquals(4, stats.characters)
        assertEquals(1, stats.words)
    }

    @Test
    fun anEmptyDocumentHasNothing() {
        assertEquals(DocumentStatistics(0, 0, 0, 0, 0, 0), markdown(""))
        assertEquals(DocumentStatistics(0, 0, 0, 0, 0, null), plain(""))
        assertEquals(0, markdown("").readingMinutes)
    }

    @Test
    fun frontMatterIsNotCounted() {
        val stats = markdown("---\ntitle: A Long Title Here\ntags: one, two\n---\n\nBody text here.\n")
        assertEquals(3, stats.words)
        assertEquals(1, stats.paragraphs)
        assertEquals(6, stats.lines)
    }

    @Test
    fun codeIsCountedButNotItsFences() {
        val stats = markdown("```kotlin\nval x = 1\n```\n\nUse `val` here.\n")
        // val x 1 | Use val here
        assertEquals(6, stats.words)
        assertEquals(9 + 13, stats.characters)
        assertEquals(2, stats.paragraphs)
    }

    @Test
    fun tableCellsAreCountedAndEachRowIsAParagraph() {
        val stats = markdown("| Name | Age |\n|---|---|\n| Ann | 30 |\n| Bob | 41 |\n")
        assertEquals(6, stats.words)
        assertEquals(3, stats.paragraphs)
    }

    @Test
    fun formulasAreNotCounted() {
        val stats = markdown("The area is \$\\pi r^2\$ here.\n\n\$\$\nE = mc^2\n\$\$\n")
        assertEquals(4, stats.words)
        assertEquals(1, stats.paragraphs)
        // "\pi r^2" and "E = mc^2", spaces and delimiters left out.
        assertEquals(6 + 6, stats.formulaCharacters)
    }

    @Test
    fun aFormulaAloneHasNoWordsButTakesReadingTime() {
        val stats = markdown("\$\$\n\\frac{a}{b}\n\$\$\n")
        assertEquals(0, stats.words)
        assertEquals(11, stats.formulaCharacters)
        assertTrue("reading words: ${stats.readingWords}", stats.readingWords > 0)
    }

    @Test
    fun aFormulaIsMeasuredAsParsedWithEscapesAndEmphasisMarkersGone() {
        // Source "a\\b\{c\}" (9 characters) parses as "a\b{c}" (6); "a*b*c" parses as emphasis, "abc" (3).
        val stats = markdown("\$\$\na\\\\b\\{c\\}\n\$\$\n\n\$a*b*c\$\n")
        assertEquals(6 + 3, stats.formulaCharacters)
    }

    @Test
    fun aLongerFormulaTakesLonger() {
        fun formula(length: Int) = markdown("\$\$\n" + "x".repeat(length) + "\n\$\$\n")
        val perMinute = DocumentStatistics.WORDS_PER_MINUTE * DocumentStatistics.FORMULA_CHARACTERS_PER_WORD
        assertTrue(formula(20).readingWords > formula(10).readingWords)
        assertEquals(0, formula(perMinute - 1).readingMinutes)
        assertEquals(1, formula(perMinute).readingMinutes)
        assertEquals(2, formula(perMinute + 1).readingMinutes)
    }

    @Test
    fun escapedDollarsAreTextAsTheReaderShowsThem() {
        // "Write $x$ here."
        val stats = markdown("Write \\\$x\\\$ here.\n")
        assertEquals(3, stats.words)
        assertEquals(15, stats.characters)
        // "Use $PATH and $HOME$ vars."
        assertEquals(5, markdown("Use \\\$PATH and \\\$HOME\\\$ vars.\n").words)
        // "a $5 b": the emphasis around an escaped dollar still parses.
        assertEquals(6, markdown("a *\\\$5* b\n").characters)
    }

    @Test
    fun escapedDollarsInCodeKeepTheirBackslash() {
        // "Run \$HOME now." | "echo \$x"
        val stats = markdown("Run `\\\$HOME` now.\n\n```\necho \\\$x\n```\n")
        assertEquals(15 + 8, stats.characters)
    }

    @Test
    fun anEscapedBackslashOrBacktickBeforeAFormulaLeavesItAFormula() {
        // "a \ b" and "a `` b": the reader draws x as a formula.
        assertEquals(2, markdown("a \\\\\$x\$ b\n").words)
        assertEquals(2, markdown("a \\`\$x\$\\` b\n").words)
    }

    @Test
    fun footnoteMarkersAreNotCountedButTheirNotesAre() {
        assertEquals(3, markdown("Text[^1].\n\n[^1]: Note body.\n").words)
    }

    @Test
    fun aCalloutCountsItsOwnTitleButNotItsMarker() {
        assertEquals(2, markdown("> [!NOTE]\n> Be careful.\n").words)
        assertEquals(3, markdown("> [!TIP] Quick tip\n> Body.\n").words)
    }

    @Test
    fun aFormulaInACalloutTitleCountsAsTheSourceTheReaderPaints() {
        // "Sum $x$ here" | "Body."
        val stats = markdown("> [!NOTE] Sum \$x\$ here\n> Body.\n")
        assertEquals(4, stats.words)
        assertEquals(12 + 5, stats.characters)
        assertEquals(0, stats.formulaCharacters)
    }

    @Test
    fun taskBoxesAreNotCounted() {
        val stats = markdown("- [ ] buy milk\n- [x] done\n")
        assertEquals(3, stats.words)
        assertEquals(8 + 4, stats.characters)
    }

    @Test
    fun htmlBlocksCountTheirTextOnly() {
        val stats = markdown("<div>\n<p>Hello <b>world</b></p>\n<!-- a comment -->\n</div>\n")
        assertEquals(2, stats.words)
        assertEquals(11, stats.characters)
    }

    @Test
    fun paragraphsAreTheBlocksThatShowText() {
        val stats = markdown("One.\n\nTwo\nstill two.\n\n> Quote.\n\n```\ncode\n```\n\n---\n\n## Heading\n")
        assertEquals(5, stats.paragraphs)
        assertEquals(1, stats.headings)
    }

    @Test
    fun headingsOfEveryLevelCount() {
        val atx = (1..6).joinToString("") { "#".repeat(it) + " Level $it\n\n" }
        val setext = "Setext one\n===\n\nSetext two\n---\n\n"
        val nested = "> ### In a quote\n\n- #### In a list\n"
        assertEquals(6 + 2 + 2, markdown(atx + setext + nested).headings)
    }

    @Test
    fun plainTextIsCountedAsItIs() {
        val stats = plain("# Title\n\n**bold**\nsame paragraph\n")
        assertEquals(4, stats.words)
        assertEquals(7 + 8 + 14, stats.characters)
        assertEquals(2, stats.paragraphs)
        assertEquals(4, stats.lines)
        assertNull(stats.headings)
    }

    @Test
    fun linesAreTheFilesLines() {
        assertEquals(2, plain("a\nb\n").lines)
        assertEquals(2, plain("a\nb").lines)
        assertEquals(3, plain("a\n\nb").lines)
        assertEquals(2, plain("a\r\nb\r\n").lines)
        assertEquals(2, plain("a\r\nb\r\n").characters)
    }

    @Test
    fun readingTimeIsWholeMinutesAt230WordsRoundedUp() {
        fun minutes(words: Int) = DocumentStatistics(words, 0, 0, 0, 0, null).readingMinutes
        assertEquals(0, minutes(0))
        assertEquals(0, minutes(229))
        assertEquals(1, minutes(230))
        assertEquals(2, minutes(231))
        assertEquals(240, minutes(230 * 240))
    }

    @Test
    fun formulaSourceReadsAsAWordPerFiveCharacters() {
        fun statistics(words: Int, formulaCharacters: Int) =
            DocumentStatistics(words, 0, 0, 0, 0, null, formulaCharacters = formulaCharacters)
        assertEquals(0.0, statistics(0, 0).readingWords, 0.0)
        assertEquals(1.0, statistics(0, 5).readingWords, 0.0)
        assertEquals(229.2, statistics(229, 1).readingWords, 1e-9)
        assertEquals(0, statistics(229, 4).readingMinutes)
        assertEquals(1, statistics(225, 25).readingMinutes)
        assertEquals(2, statistics(230, 1).readingMinutes)
    }

    @Test
    fun aCancelledCountStops() {
        var calls = 0
        val stop = { if (++calls > 3) throw CancellationException("dialog closed") }
        assertThrows(CancellationException::class.java) {
            useCase.count("# a\n\nb\n\nc\n\nd\n\ne\n", plain = false, ensureActive = stop)
        }
        calls = 0
        assertThrows(CancellationException::class.java) {
            useCase.count("a\nb\nc\nd\ne\n", plain = true, ensureActive = stop)
        }
    }

    @Test
    fun aMillionCharacterDocumentIsCountedInGoodTime() {
        val content = LargeMarkdownFixture.generate(LargeMarkdownFixture.MB)
        val started = System.nanoTime()
        val stats = markdown(content)
        val markdownMs = (System.nanoTime() - started) / NANOS_PER_MS
        val plainStarted = System.nanoTime()
        val plainStats = plain(content)
        val plainMs = (System.nanoTime() - plainStarted) / NANOS_PER_MS
        println("Statistics of 1,000,000 chars: Markdown $markdownMs ms, plain $plainMs ms; $stats")
        assertTrue("words: $stats", stats.words > 100_000)
        assertTrue("Markdown took $markdownMs ms", markdownMs < TIME_BOUND_MS)
        assertTrue("plain took $plainMs ms", plainMs < TIME_BOUND_MS)
        assertTrue("plain counts the syntax too", plainStats.characters > stats.characters)
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L

        // Generous: a loaded build machine, not a phone. The measured time is printed.
        const val TIME_BOUND_MS = 15_000L
    }
}
