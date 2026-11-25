// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint
import kotlin.math.abs

/**
 * Where each annotation is in the text the reader shows now. An annotation whose quote is still at
 * its stored place stays there. Otherwise the document changed, and the quote is looked for in the
 * blocks around: first at the same offsets (blocks were added or removed above it), then, for a
 * quote within one block, anywhere in a block. An annotation not found has no place: it keeps its
 * stored one, and is shown as unanchored.
 *
 * Pure: `textOf` gives a block's shown text, null for none.
 */
object AnnotationPlacement {

    /** How many blocks up and down from its stored place an annotation is looked for. */
    const val SEARCH_RADIUS = 100

    /** By annotation id: the range it is at, or null when its quote was not found. */
    fun place(
        annotations: List<Annotation>,
        blockCount: Int,
        textOf: (Int) -> CharSequence?,
    ): Map<String, ReaderSelectionRange?> = annotations.associate { it.id to placeOf(it, blockCount, textOf) }

    private fun placeOf(
        annotation: Annotation,
        blockCount: Int,
        textOf: (Int) -> CharSequence?,
    ): ReaderSelectionRange? {
        val stored = annotation.range
        // Nothing to search by (a picture): it stays while its block exists.
        if (annotation.quote.isEmpty()) return stored.takeIf { it.end.block < blockCount }
        val span = stored.end.block - stored.start.block
        for (step in 0..2 * SEARCH_RADIUS) {
            // 0, +1, -1, +2, -2, ...: the nearest place first.
            val delta = if (step % 2 == 1) (step + 1) / 2 else -step / 2
            val block = stored.start.block + delta
            if (block < 0 || block + span >= blockCount) continue
            val shifted = ReaderSelectionRange(
                TextPoint(block, stored.start.offset),
                TextPoint(block + span, stored.end.offset),
            )
            if (shifted.text(textOf) == annotation.quote) return shifted
            if (span == 0) within(block, annotation.quote, stored.start.offset, textOf)?.let { return it }
        }
        return null
    }

    /** The occurrence of [quote] in [block] nearest [nearOffset] that reads back as the quote. */
    private fun within(
        block: Int,
        quote: String,
        nearOffset: Int,
        textOf: (Int) -> CharSequence?,
    ): ReaderSelectionRange? {
        val text = textOf(block)?.toString() ?: return null
        var best: ReaderSelectionRange? = null
        var at = text.indexOf(quote)
        while (at >= 0) {
            val found = ReaderSelectionRange(TextPoint(block, at), TextPoint(block, at + quote.length))
            val nearer = best == null || abs(at - nearOffset) < abs(best.start.offset - nearOffset)
            if (nearer && found.text(textOf) == quote) best = found
            at = text.indexOf(quote, at + 1)
        }
        return best
    }
}
