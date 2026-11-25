// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint

/** The heading an annotation sits under: its [text], and its [anchor] when a link can name it. */
data class AnnotationHeading(val text: String, val anchor: String?)

/**
 * A reader's note on a stretch of a document. The document itself is never changed: [start] and
 * [end] are places in the text the reader shows, and [quote] is that text, by which the annotation
 * is found again after the document changed ([AnnotationPlacement]).
 *
 * [line] (1-based, 0 = unknown) and [heading] say where it is in the source, as worked out when the
 * document was last on screen; they are what an export links to. [onHeading]: the selection lies
 * inside [heading] itself, so the link names the heading, not a line.
 */
data class Annotation(
    val id: String,
    val start: TextPoint,
    val end: TextPoint,
    val quote: String,
    val note: String,
    val line: Int = 0,
    val heading: AnnotationHeading? = null,
    val onHeading: Boolean = false,
) {
    val range: ReaderSelectionRange get() = ReaderSelectionRange(start, end)
}

/** One document's annotations. [uri] is the document; [name] its file name. */
data class DocumentAnnotations(val uri: String, val name: String, val annotations: List<Annotation>) {
    companion object {
        /** Document order: by where each starts, then where it ends. */
        val ORDER: Comparator<Annotation> = compareBy<Annotation> { it.start }.thenBy { it.end }
    }
}

/** Where an annotation is in the source: see [Annotation.line], [Annotation.heading], [Annotation.onHeading]. */
data class AnnotationPlace(val line: Int, val heading: AnnotationHeading?, val onHeading: Boolean)
