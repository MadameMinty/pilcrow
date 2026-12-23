// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** F64: the days of the Modified filter, both included, as the phone's time zone counts them. */
class ModifiedRangeTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")
    private val day = LocalDate.of(2026, 12, 16)

    private fun at(text: String): Long = ZonedDateTime.parse(text).toInstant().toEpochMilli()

    @Test
    fun `both days count from their first to their last millisecond`() {
        val range = ModifiedRange(day, day.plusDays(1))
        val start = at("2026-12-16T00:00+01:00[Europe/Warsaw]")
        val end = at("2026-12-18T00:00+01:00[Europe/Warsaw]")
        assertTrue(range.holds(start, warsaw))
        assertTrue(range.holds(end - 1, warsaw))
        assertFalse(range.holds(start - 1, warsaw))
        assertFalse(range.holds(end, warsaw))
    }

    @Test
    fun `one moment is another day in another zone`() {
        val lateInUtc = at("2026-12-16T23:30Z[UTC]")
        val range = ModifiedRange(day, day)
        assertTrue(range.holds(lateInUtc, ZoneId.of("UTC")))
        assertFalse(range.holds(lateInUtc, warsaw))
        assertTrue(range.holds(lateInUtc, ZoneId.of("America/Los_Angeles")))
    }

    @Test
    fun `days with a clock change are whole days`() {
        val short = LocalDate.of(2026, 3, 29)
        val long = LocalDate.of(2026, 10, 25)
        assertTrue(ModifiedRange(short, short).holds(at("2026-03-29T23:59+02:00[Europe/Warsaw]"), warsaw))
        assertFalse(ModifiedRange(short, short).holds(at("2026-03-30T00:00+02:00[Europe/Warsaw]"), warsaw))
        assertTrue(ModifiedRange(long, long).holds(at("2026-10-25T00:00+02:00[Europe/Warsaw]"), warsaw))
        assertTrue(ModifiedRange(long, long).holds(at("2026-10-25T23:59+01:00[Europe/Warsaw]"), warsaw))
    }

    @Test
    fun `a side left empty is open`() {
        val before = at("2020-01-01T12:00Z[UTC]")
        val after = at("2030-01-01T12:00Z[UTC]")
        assertTrue(ModifiedRange(from = day).holds(after, warsaw))
        assertFalse(ModifiedRange(from = day).holds(before, warsaw))
        assertTrue(ModifiedRange(to = day).holds(before, warsaw))
        assertFalse(ModifiedRange(to = day).holds(after, warsaw))
        assertFalse(ModifiedRange().isOn)
    }

    @Test
    fun `an unknown date is never in a range`() {
        for (unknown in listOf(null, 0L, -1L)) assertFalse(ModifiedRange(to = day).holds(unknown, warsaw))
    }

    @Test
    fun `shortcuts set only the first day`() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals(
            listOf(today, day, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 1, 1)),
            ModifiedShortcut.entries.map { it.range(today).from },
        )
        assertTrue(ModifiedShortcut.entries.all { it.range(today).to == null })
    }

    @Test
    fun `a range is known by the shortcut tapped when two give the same days`() {
        for (today in listOf(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 8), LocalDate.of(2026, 1, 31))) {
            for (tapped in ModifiedShortcut.entries) {
                assertEquals("$today", tapped, ModifiedShortcut.of(tapped.range(today), today))
            }
        }
        val year = ModifiedShortcut.THIS_YEAR.range(LocalDate.of(2026, 1, 8))
        assertNull(ModifiedShortcut.of(year.copy(from = LocalDate.of(2026, 1, 2)), LocalDate.of(2026, 1, 8)))
    }

    @Test
    fun `a range is known by its shortcut only on the same day and with no end`() {
        val today = LocalDate.of(2026, 12, 23)
        val week = ModifiedShortcut.LAST_7_DAYS.range(today)
        assertEquals(ModifiedShortcut.LAST_7_DAYS, ModifiedShortcut.of(week, today))
        assertNull(ModifiedShortcut.of(week, today.plusDays(1)))
        assertNull(ModifiedShortcut.of(week.copy(to = today), today))
        assertNull(ModifiedShortcut.of(ModifiedRange(), today))
    }
}
