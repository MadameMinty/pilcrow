// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.reading

import com.pilcrowmd.domain.reading.ReadingStatus.DONE
import com.pilcrowmd.domain.reading.ReadingStatus.NOT_STARTED
import com.pilcrowmd.domain.reading.ReadingStatus.STARTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** F66: the table of rules, and what a status set by hand does to them. */
class ReadingRulesTest {

    private val none = Reading()
    private val readToEnd = Seen(scrolled = true, endShown = true, leftNearEnd = true)
    private val someOpen = TaskCount(open = 1, total = 2)
    private val allTicked = TaskCount(open = 0, total = 2)
    private val noneTicked = TaskCount(open = 2, total = 2)

    private fun status(before: Reading, seen: Seen) = ReadingRules.next(before, seen).status

    @Test
    fun withoutTasksScrollingAndTheEndDecide() {
        assertEquals(NOT_STARTED, status(none, Seen()))
        assertEquals(STARTED, status(none, Seen(scrolled = true)))
        assertEquals("not left near the end", STARTED, status(none, Seen(scrolled = true, endShown = true)))
        assertEquals("never saw the end", STARTED, status(none, Seen(scrolled = true, leftNearEnd = true)))
        assertEquals(DONE, status(none, readToEnd))
    }

    @Test
    fun aNoteThatFitsIsDoneWhenLeft() {
        assertEquals(DONE, status(none, Seen(endShown = true, leftNearEnd = true, readWhole = true)))
    }

    @Test
    fun theEndSeenInAnEarlierVisitCounts() {
        val looked = ReadingRules.next(none, Seen(scrolled = true, endShown = true))
        assertEquals(DONE, status(looked, Seen(leftNearEnd = true)))
    }

    @Test
    fun withTasksOnlyTheyMakeItDone() {
        assertEquals(NOT_STARTED, status(none, Seen(tasks = noneTicked)))
        assertEquals(STARTED, status(none, Seen(tasks = someOpen)))
        assertEquals(STARTED, status(none, Seen(scrolled = true, tasks = noneTicked)))
        assertEquals("read to its end", STARTED, status(none, readToEnd.copy(tasks = someOpen)))
        assertEquals("never scrolled", DONE, status(none, Seen(tasks = allTicked)))
    }

    @Test
    fun doneStaysWhenOpenedAgainAndLeftAtTheTop() {
        val done = ReadingRules.next(none, readToEnd)
        assertEquals(DONE, status(done, Seen()))
        assertEquals(DONE, status(done, Seen(scrolled = true, endShown = true)))
    }

    @Test
    fun aNewOpenTaskMakesADoneNoteStartedForGood() {
        val done = ReadingRules.next(none, Seen(endShown = true, leftNearEnd = true, readWhole = true))
        val started = ReadingRules.next(done, Seen(tasks = noneTicked))
        assertEquals(STARTED, started.status)
        assertEquals("still so at the next open", STARTED, status(started, Seen(tasks = noneTicked)))
    }

    @Test
    fun aStatusSetByHandStaysUntilTheTextChanges() {
        val seen = readToEnd.copy(tasks = someOpen, print = "a")
        val done = ReadingRules.next(none.marked(DONE), seen)
        assertEquals(DONE, done.status)
        assertEquals("the first text seen is the one it holds for", "a", done.print)
        assertEquals(DONE, status(done, seen))

        val modified = ReadingRules.next(done, seen.copy(print = "b"))
        assertEquals(STARTED, modified.status)
        assertNull(modified.byHand)
        assertNull(modified.print)
    }

    @Test
    fun startedByHandStaysThroughAReadToTheEnd() {
        val started = ReadingRules.next(none, readToEnd).marked(STARTED)
        assertEquals(STARTED, status(started, readToEnd.copy(print = "a")))
        // Modified: the earlier reading to the end is forgotten, a new one counts.
        val stamped = started.copy(print = "a")
        assertEquals(STARTED, status(stamped, Seen(leftNearEnd = true, print = "b")))
        assertEquals(DONE, status(stamped, readToEnd.copy(print = "b")))
    }

    @Test
    fun doneByHandCountsAsReadOnceModified() {
        val done = none.marked(DONE).copy(print = "a")
        assertEquals(STARTED, status(done, Seen(tasks = noneTicked, print = "b")))
    }

    @Test
    fun notStartedForgetsWhatWasRead() {
        val cleared = ReadingRules.next(none, readToEnd).marked(NOT_STARTED)
        assertEquals(NOT_STARTED, cleared.status)
        assertFalse(cleared.scrolled)
        assertFalse(cleared.endShown)
    }

    @Test
    fun notStartedWaitsUntilTheNoteIsReadAgain() {
        val cleared = none.marked(NOT_STARTED).copy(print = "a")
        // Opened at its old place, near its end, and left there.
        val old = Seen(endShown = true, leftNearEnd = true, print = "a")
        assertEquals(NOT_STARTED, status(cleared, old))
        assertEquals(NOT_STARTED, status(cleared, Seen(tasks = allTicked, print = "a")))

        assertEquals(STARTED, status(cleared, Seen(scrolled = true, print = "a")))
        assertEquals(DONE, status(cleared, old.copy(readWhole = true)))
        assertEquals(STARTED, status(cleared, Seen(tasks = someOpen, print = "b")))
    }

    @Test
    fun aViewIsNearTheEndWithinOneScreen() {
        assertTrue(ReadingView(distance = -5, viewport = 100, fits = false).endShown)
        assertFalse(ReadingView(distance = 1, viewport = 100, fits = false).endShown)
        assertTrue(ReadingView(distance = 100, viewport = 100, fits = false).nearEnd)
        assertFalse(ReadingView(distance = 101, viewport = 100, fits = false).nearEnd)
    }
}
