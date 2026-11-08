// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

/**
 * Undo and redo for a text box that has none of its own (the Hybrid editor's). The owner reports
 * every change as it happens ([record]) and applies what [undo] and [redo] hand back.
 *
 * Steps are merged the way a writer expects: letters typed one after another make one step up to
 * the next space, the keyboard's rewrite of the word being composed stays one step, and a run of
 * single-character deletions is one step. Anything else is a step of its own. [group] merges the
 * changes made inside it into one step, for an edit that is one tap (a formatting button, Enter
 * continuing a list). The history holds at most [limit] steps.
 */
class TextHistory(private val limit: Int = DEFAULT_LIMIT) {

    /** `[start, start + before.length)` of the text was replaced with [after]. */
    data class Change(val start: Int, val before: String, val after: String) {
        /** The change that takes this one back. */
        fun inverse(): Change = Change(start, after, before)
    }

    private val undos = ArrayDeque<Change>()
    private val redos = ArrayDeque<Change>()
    private var groupStart = -1

    val canUndo: Boolean get() = undos.isNotEmpty()
    val canRedo: Boolean get() = redos.isNotEmpty()

    /** A change the user made (never one [undo] or [redo] handed back). */
    fun record(start: Int, before: CharSequence, after: CharSequence) {
        val change = Change(start, before.toString(), after.toString())
        if (change.before == change.after) return
        redos.clear()
        val last = undos.lastOrNull()
        val merged = if (last != null && groupStart < 0) merge(last, change) else null
        if (merged != null) {
            undos.removeLast()
            undos.addLast(merged)
        } else {
            undos.addLast(change)
            if (undos.size > limit) undos.removeFirst()
        }
    }

    /**
     * Runs [edits], then merges every change they recorded into one step; with [withLast], the step
     * recorded just before joins it too (Enter, then the list marker it brings). [text] is the text
     * after the edits. Groups do not nest: an inner group is part of the outer one.
     */
    fun group(text: () -> CharSequence, withLast: Boolean = false, edits: () -> Unit) {
        val outer = groupStart >= 0
        if (!outer) groupStart = if (withLast) (undos.size - 1).coerceAtLeast(0) else undos.size
        try {
            edits()
        } finally {
            if (!outer) {
                val first = groupStart
                groupStart = -1
                val current = text()
                while (undos.size > first + 1) {
                    val second = undos.removeLast()
                    val firstChange = undos.removeLast()
                    undos.addLast(compose(firstChange, second, current))
                }
            }
        }
    }

    /** The change to apply to take the last step back, or null with nothing to undo. */
    fun undo(): Change? {
        val change = undos.removeLastOrNull() ?: return null
        redos.addLast(change)
        return change.inverse()
    }

    /** The change to apply to do the last undone step again, or null with nothing to redo. */
    fun redo(): Change? {
        val change = redos.removeLastOrNull() ?: return null
        undos.addLast(change)
        return change
    }

    /** Forgets everything, as a text box does when it is given another text. */
    fun clear() {
        undos.clear()
        redos.clear()
        groupStart = -1
    }

    /** One step that does [last] and then [next], or null when they stay two. */
    private fun merge(last: Change, next: Change): Change? =
        mergeComposition(last, next) ?: mergeTyping(last, next) ?: mergeDeletion(last, next)

    /** The keyboard rewriting the word it is composing: the same place, the old text replaced. */
    private fun mergeComposition(last: Change, next: Change): Change? {
        val rewrites = next.start == last.start && next.before == last.after && last.after.isNotEmpty()
        if (!rewrites || next.after.contains('\n') || last.after.contains('\n')) return null
        return Change(last.start, last.before, next.after)
    }

    /** Letters typed one after another; a space after a word starts a new step, so undo takes one word back. */
    private fun mergeTyping(last: Change, next: Change): Change? {
        val typing = last.before.isEmpty() && next.before.isEmpty() && next.start == last.start + last.after.length
        if (!typing || next.after.length > TYPING_RUN) return null
        if (next.after.contains('\n') || last.after.contains('\n')) return null
        val boundary = next.after.isBlank() && !last.after.last().isWhitespace()
        return if (boundary) null else Change(last.start, "", last.after + next.after)
    }

    /** Single characters deleted one after another, backwards (Backspace) or forwards (Delete). */
    private fun mergeDeletion(last: Change, next: Change): Change? {
        val deleting = last.after.isEmpty() && next.after.isEmpty() && next.before.length == 1
        if (!deleting || last.before.length > MAX_MERGED_DELETION) return null
        return when (next.start) {
            last.start - 1 -> Change(next.start, next.before + last.before, "")
            last.start -> Change(last.start, last.before + next.before, "")
            else -> null
        }
    }

    /**
     * The one change equal to [first] then [second] ([second] in the coordinates after [first]).
     * [current] is the text after both.
     */
    private fun compose(first: Change, second: Change, current: CharSequence): Change {
        val lo = minOf(first.start, second.start)
        // The span both touched, in the text between the two changes.
        val hiBetween = maxOf(first.start + first.after.length, second.start + second.before.length)
        val hiNow = hiBetween - second.before.length + second.after.length
        val after = current.subSequence(lo, hiNow).toString()
        val between = after.replaceRange(second.start - lo, second.start - lo + second.after.length, second.before)
        val before = between.replaceRange(first.start - lo, first.start - lo + first.after.length, first.before)
        return Change(lo, before, after)
    }

    private companion object {
        const val DEFAULT_LIMIT = 500

        /** The most characters one keystroke adds and still counts as typing (a letter, an emoji). */
        const val TYPING_RUN = 2

        /** A run of deletions stops merging past this many characters, so one undo never swallows a page. */
        const val MAX_MERGED_DELETION = 4
    }
}
