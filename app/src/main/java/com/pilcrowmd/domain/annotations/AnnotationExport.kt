// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

import com.pilcrowmd.domain.markdown.LineAnchors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * The Markdown file a document's annotations are exported as:
 *
 * ```
 * # Annotations to features.md, 2026-11-24T14:30:05
 *
 * ## [1. Repository tidying, line 226](features.md#L226)
 *
 * > the annotated text
 *
 * the note
 * ```
 *
 * Pure: the caller supplies the clock and the path the links go through.
 */
object AnnotationExport {

    /** The file name pattern unless Settings has another; `.md` is added to it. */
    const val DEFAULT_PATTERN = "{name}_annotations_{datetime}"
    const val NAME = "{name}"
    const val DATETIME = "{datetime}"
    const val EXTENSION = ".md"

    private const val TITLE_HEADING_MAX = 60
    private const val ELLIPSIS = "…"
    private const val ASCII_MAX = 0x7F
    private const val KEPT_IN_PATH = "._~/-"
    private val IN_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    // A colon is not allowed in a file name on most storage.
    private val IN_FILE_NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss")
    private val NOT_IN_FILE_NAME = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val ESCAPED_IN_LINK_TEXT = Regex("[\\\\\\[\\]]")
    private val SPACES = Regex("\\s+")

    /** [pattern] with `{name}` as [sourceName]'s stem and `{datetime}` as [at], plus `.md`. */
    fun fileName(pattern: String, sourceName: String, at: LocalDateTime): String {
        val stem = sourceName.substringBeforeLast('.', sourceName).ifEmpty { sourceName }
        val filled = pattern.ifBlank { DEFAULT_PATTERN }
            .replace(NAME, stem)
            .replace(DATETIME, IN_FILE_NAME.format(at))
        return NOT_IN_FILE_NAME.replace(filled, "-").trim().trim('.').ifEmpty { "annotations" } + EXTENSION
    }

    /**
     * The file's text. [linkPath] is how the file names the source: `features.md` beside it, or
     * `../stuff/features.md`. Annotations are numbered in document order.
     */
    fun markdown(sourceName: String, linkPath: String, annotations: List<Annotation>, at: LocalDateTime): String {
        val path = encodePath(linkPath)
        val sb = StringBuilder("# Annotations to $sourceName, ${IN_TITLE.format(at)}\n")
        annotations.sortedWith(DocumentAnnotations.ORDER).forEachIndexed { index, annotation ->
            sb.append("\n## [").append(escape(title(index + 1, annotation))).append("](").append(path)
            fragment(annotation)?.let { sb.append('#').append(it) }
            sb.append(")\n")
            if (annotation.quote.isNotBlank()) {
                sb.append('\n')
                annotation.quote.lines().forEach { sb.append(if (it.isBlank()) ">" else "> $it").append('\n') }
            }
            if (annotation.note.isNotBlank()) sb.append('\n').append(annotation.note.trim()).append('\n')
        }
        return sb.toString()
    }

    /** "3. Repository tidying, line 226"; on the heading itself "3. Repository tidying"; with none "3. line 226". */
    fun title(number: Int, annotation: Annotation): String {
        val heading = annotation.heading?.text?.trim()?.replace(SPACES, " ")?.takeIf { it.isNotEmpty() }
            ?.let { if (it.length > TITLE_HEADING_MAX) it.take(TITLE_HEADING_MAX).trimEnd() + ELLIPSIS else it }
        val line = annotation.line.takeIf { it > 0 && !(annotation.onHeading && heading != null) }?.let { "line $it" }
        return "$number. " + listOfNotNull(heading, line).joinToString(", ").ifEmpty { "annotation" }
    }

    /** The heading's anchor for an annotation on a heading, else the line; null when neither is known. */
    private fun fragment(annotation: Annotation): String? {
        val anchor = annotation.heading?.anchor
        return when {
            annotation.onHeading && anchor != null -> anchor
            annotation.line > 0 -> LineAnchors.fragment(annotation.line)
            else -> anchor
        }
    }

    /**
     * The path from a file in the folder [fromFolder] to the file [to], both as segments from one
     * shared root: `../stuff/features.md`.
     */
    fun relativePath(fromFolder: List<String>, to: List<String>): String {
        var shared = 0
        while (shared < fromFolder.size && shared < to.size - 1 && fromFolder[shared] == to[shared]) shared++
        return (List(fromFolder.size - shared) { ".." } + to.drop(shared)).joinToString("/")
    }

    private fun escape(text: String): String = ESCAPED_IN_LINK_TEXT.replace(text) { "\\" + it.value }

    /** ASCII that could end or bend the link (a space, a bracket, `#`) percent-encoded; other letters as written. */
    private fun encodePath(path: String): String = buildString {
        for (ch in path) {
            val kept = ch.code > ASCII_MAX || ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch in KEPT_IN_PATH
            if (kept) append(ch) else append('%').append("%02X".format(ch.code))
        }
    }
}
