// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.BreakIterator
import java.text.CharacterIterator
import java.util.Locale

/**
 * Word counts with ICU's word boundaries, which a phone's [BreakIterator] uses, next to the JDK's, which
 * the other JVM tests use. Robolectric brings ICU as `android.icu`.
 */
@RunWith(RobolectricTestRunner::class)
class CountStatisticsIcuTest {

    private val parse = ParseMarkdownHeadingsUseCase()::parseTree
    private val icu = CountStatisticsUseCase(parse) { IcuWordBreaks() }
    private val jdk = CountStatisticsUseCase(parse)

    private fun words(useCase: CountStatisticsUseCase, content: String): Int =
        requireNotNull(useCase.count(content, plain = false)).words

    @Test
    fun aHyphenatedWordIsOneWordWithIcuToo() {
        // ICU splits each of these at its hyphen.
        assertEquals(1, words(icu, "well-known\n"))
        assertEquals(5, words(icu, "COVID-19 and 3-4 well-known x\u2010y\n"))
    }

    @Test
    fun icuAndTheJdkCountTheSame() {
        val sentence = "A well-known, state-of-the-art tool, e.g. don't; 3.14 and 1,234 COVID-19 wi-fi.\n"
        assertEquals(11, words(icu, sentence))
        assertEquals(11, words(jdk, sentence))
    }

    @Test
    fun icuFindsThaiWordsWithoutSpaces() {
        // "Hello" and the polite particle; the JDK's iterator has no Thai dictionary and sees one word.
        assertEquals(2, words(icu, "สวัสดีครับ\n"))
    }

    /** ICU's word iterator as a [BreakIterator]. */
    private class IcuWordBreaks : BreakIterator() {
        private val icu = android.icu.text.BreakIterator.getWordInstance(Locale.ROOT)

        override fun first(): Int = icu.first()

        override fun last(): Int = icu.last()

        override fun next(n: Int): Int = icu.next(n)

        override fun next(): Int = icu.next()

        override fun previous(): Int = icu.previous()

        override fun following(offset: Int): Int = icu.following(offset)

        override fun current(): Int = icu.current()

        override fun getText(): CharacterIterator = icu.text

        override fun setText(newText: CharacterIterator) = icu.setText(newText)
    }
}
