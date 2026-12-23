// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.reading

/** F66: how far a file was read. */
enum class ReadingStatus { NOT_STARTED, STARTED, DONE }

/** The task-list boxes of a text: how many are not ticked, and how many there are. */
data class TaskCount(val open: Int = 0, val total: Int = 0) {
    val ticked: Int get() = total - open
}

/** What a screen shows of a document, in px. [distance] is how far the last line is below the screen. */
data class ReadingView(val distance: Int, val viewport: Int, val fits: Boolean) {
    /** The last line is on the screen. */
    val endShown: Boolean get() = distance <= 0

    /** The end is at most one screen away. */
    val nearEnd: Boolean get() = distance <= viewport

    companion object {
        /** A [distance] nobody could measure: far from the end. */
        const val FAR = Int.MAX_VALUE
    }
}

/**
 * What is known about reading one file.
 *
 * [byRules] is the status the rules gave last. [byHand] is the one the user set, which holds until the
 * file is modified: until its text no longer has the fingerprint [print] (null: not taken yet).
 */
data class Reading(
    val byRules: ReadingStatus = ReadingStatus.NOT_STARTED,
    val byHand: ReadingStatus? = null,
    val print: String? = null,
    val scrolled: Boolean = false,
    val endShown: Boolean = false,
    val tasks: TaskCount = TaskCount(),
) {
    val status: ReadingStatus get() = byHand ?: byRules

    /**
     * The user set [status]. Not started forgets what was read; Started forgets that it was read to the
     * end; Done counts as read, so a new open task makes it Started.
     */
    fun marked(status: ReadingStatus): Reading = when (status) {
        ReadingStatus.NOT_STARTED -> Reading(byHand = status, tasks = tasks)
        ReadingStatus.STARTED ->
            copy(byRules = status, byHand = status, print = null, scrolled = true, endShown = false)
        ReadingStatus.DONE -> copy(byHand = status, print = null, scrolled = true)
    }

    /** The rules decide again. */
    fun withoutHand(): Reading = copy(byHand = null, print = null)
}

/** What one look at an open file adds to its [Reading]. */
data class Seen(
    /** The user scrolled it. */
    val scrolled: Boolean = false,
    /** Its last line was on the screen. */
    val endShown: Boolean = false,
    /** It was left at most one screen from its end. */
    val leftNearEnd: Boolean = false,
    /** It was opened and left, and fits on one screen. */
    val readWhole: Boolean = false,
    val tasks: TaskCount = TaskCount(),
    /** The fingerprint of its text; needed only while a status set by hand holds. */
    val print: String? = null,
)

/** F66: the rules for [ReadingStatus]. */
object ReadingRules {

    fun next(before: Reading, seen: Seen): Reading {
        val from = if (handEnds(before, seen)) before.withoutHand() else before
        val print = from.byHand?.let { from.print ?: seen.print }
        if (from.byHand == ReadingStatus.NOT_STARTED) return from.copy(print = print, tasks = seen.tasks)
        val endShown = from.endShown || seen.endShown
        val status = decide(from, seen, endShown)
        // A note once done has been read: with a new open task it stays Started, also after the next open.
        val reopened = from.byRules == ReadingStatus.DONE && status != ReadingStatus.DONE
        return from.copy(
            byRules = status,
            print = print,
            scrolled = from.scrolled || seen.scrolled || reopened,
            endShown = endShown,
            tasks = seen.tasks,
        )
    }

    /** The file was modified; or it was set to Not started and is now being read again. */
    private fun handEnds(before: Reading, seen: Seen): Boolean {
        if (before.byHand == null) return false
        val modified = before.print != null && seen.print != null && before.print != seen.print
        val readAgain = before.byHand == ReadingStatus.NOT_STARTED && (seen.scrolled || seen.readWhole)
        return modified || readAgain
    }

    private fun decide(from: Reading, seen: Seen, endShown: Boolean): ReadingStatus {
        val scrolled = from.scrolled || seen.scrolled
        val wasDone = from.byRules == ReadingStatus.DONE
        val hasTasks = seen.tasks.total > 0
        val done = if (hasTasks) seen.tasks.open == 0 else wasDone || (endShown && seen.leftNearEnd)
        return when {
            done -> ReadingStatus.DONE
            scrolled || wasDone || seen.tasks.ticked > 0 -> ReadingStatus.STARTED
            else -> ReadingStatus.NOT_STARTED
        }
    }
}
