// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

/**
 * Undo and redo for a document's text, whichever editor shows it (Edit and Hybrid share one). The
 * editor reports every change as it happens ([record]) and applies what [undo] and [redo] hand back.
 * Offsets are the file text's. [DocumentHistory] decides which document the steps belong to.
 *
 * Steps are merged the way a writer expects: letters typed one after another make one step up to
 * the next space, the keyboard's rewrite of the word being composed stays one step, and a run of
 * single-character deletions is one step. Anything else is a step of its own. [group] merges the
 * changes made inside it into one step, for an edit that is one tap (a formatting button, Enter
 * continuing a list). The history holds at most [limit] steps.
 */
@Suppress("TooManyFunctions") // One small API (record, group, undo, redo) and the merge rules behind it.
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

    /** [canUndo] or [canRedo] may have a different answer. */
    var onChanged: (() -> Unit)? = null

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
            // Inside a group the oldest step stays: the group's start is counted from it.
            if (undos.size > limit && groupStart < 0) undos.removeFirst()
        }
        onChanged?.invoke()
    }

    /**
     * [before] became [after] by a change this history did not see (a task box ticked in the reader):
     * one step of its own, from the first character that differs to the last.
     */
    fun recordWhole(before: String, after: String) {
        if (before == after) return
        val shortest = minOf(before.length, after.length)
        var prefix = 0
        while (prefix < shortest && before[prefix] == after[prefix]) prefix++
        var suffix = 0
        while (suffix < shortest - prefix && before[before.length - 1 - suffix] == after[after.length - 1 - suffix]) {
            suffix++
        }
        // Never between the halves of a surrogate pair.
        if (prefix > 0 && before[prefix - 1].isHighSurrogate()) prefix--
        if (suffix > 0 && before[before.length - suffix].isLowSurrogate()) suffix--
        redos.clear()
        undos.addLast(
            Change(
                prefix,
                before.substring(prefix, before.length - suffix),
                after.substring(
                    prefix,
                    after.length - suffix,
                ),
            ),
        )
        if (undos.size > limit && groupStart < 0) undos.removeFirst()
        onChanged?.invoke()
    }

    /**
     * Runs [edits], then merges every change they recorded into one step; with [withLast], the step
     * recorded just before joins it too (Enter, then the list marker it brings). [slice] reads a range
     * of the text after the edits. Groups do not nest: an inner group is part of the outer one.
     */
    fun group(slice: (Int, Int) -> String, withLast: Boolean = false, edits: () -> Unit) {
        val opened = beginGroup(withLast)
        try {
            edits()
        } finally {
            if (opened) endGroup(slice)
        }
    }

    /** Opens a group, as [group] does; false when one is open already, and then nothing changed. */
    fun beginGroup(withLast: Boolean = false): Boolean {
        if (groupStart >= 0) return false
        groupStart = if (withLast) (undos.size - 1).coerceAtLeast(0) else undos.size
        return true
    }

    /**
     * Closes the group [beginGroup] opened: its changes become one step. With [mergeWithPrevious] that
     * step may then join the one before it, as a change recorded outside a group does (typing).
     */
    fun endGroup(slice: (Int, Int) -> String, mergeWithPrevious: Boolean = false) {
        val first = groupStart
        if (first < 0) return
        groupStart = -1
        while (undos.size > first + 1) {
            val second = undos.removeLast()
            val firstChange = undos.removeLast()
            undos.addLast(compose(firstChange, second, slice))
        }
        if (mergeWithPrevious && first >= 1 && undos.size == first + 1) {
            val step = undos.removeLast()
            val merged = merge(undos.last(), step)
            if (merged != null) undos.removeLast()
            undos.addLast(merged ?: step)
        }
        while (undos.size > limit) undos.removeFirst()
        onChanged?.invoke()
    }

    /** The change to apply to take the last step back, or null with nothing to undo. */
    fun undo(): Change? {
        val change = undos.removeLastOrNull() ?: return null
        redos.addLast(change)
        onChanged?.invoke()
        return change.inverse()
    }

    /** The change to apply to do the last undone step again, or null with nothing to redo. */
    fun redo(): Change? {
        val change = redos.removeLastOrNull() ?: return null
        undos.addLast(change)
        onChanged?.invoke()
        return change
    }

    /** Forgets everything: the text is another document's. */
    fun clear() {
        undos.clear()
        redos.clear()
        groupStart = -1
        onChanged?.invoke()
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
     * [slice] reads the text after both.
     */
    private fun compose(first: Change, second: Change, slice: (Int, Int) -> String): Change {
        val lo = minOf(first.start, second.start)
        // The span both touched, in the text between the two changes.
        val hiBetween = maxOf(first.start + first.after.length, second.start + second.before.length)
        val hiNow = hiBetween - second.before.length + second.after.length
        val after = slice(lo, hiNow)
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
