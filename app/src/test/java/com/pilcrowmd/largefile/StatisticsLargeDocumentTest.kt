// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.largefile

import com.pilcrowmd.domain.usecase.CountStatisticsUseCase
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.testing.LargeDocumentSuite
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category

/**
 * The Statistics dialog counts a 5 MB Markdown document with a phone-sized heap while the reader's
 * own tree of it is still held, as it is in Read mode: the count parses a second tree.
 */
@Category(LargeDocumentSuite::class)
class StatisticsLargeDocumentTest {

    @Test
    fun aFiveMegabyteDocumentIsCountedNextToTheReadersTree() {
        val parse = ParseMarkdownHeadingsUseCase()
        val content = LargeMarkdownFixture.generate(SIZE_CHARS)
        val readerTree = parse.parseTree(content)

        val started = System.nanoTime()
        val stats = CountStatisticsUseCase(parse::parseTree).count(content, plain = false)
        val ms = (System.nanoTime() - started) / NANOS_PER_MS
        println("Statistics of $SIZE_CHARS chars next to a held tree: $ms ms; $stats")

        assertNotNull("ran out of memory", stats)
        assertTrue("words: $stats", stats!!.words > SIZE_CHARS / CHARS_PER_WORD_AT_MOST)
        assertNotNull(readerTree.firstChild)
    }

    private companion object {
        const val SIZE_CHARS = 5 * LargeMarkdownFixture.MB
        const val CHARS_PER_WORD_AT_MOST = 10
        const val NANOS_PER_MS = 1_000_000L
    }
}
