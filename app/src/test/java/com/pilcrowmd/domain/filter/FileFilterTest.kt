// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import com.pilcrowmd.domain.reading.ReadingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

/** F63, F64: what a tap does to a filter or a sort, and which controls each tab has. */
class FileFilterTest {

    private val everything = FileFilter(
        text = "a",
        modified = ModifiedRange(from = LocalDate.of(2026, 1, 1)),
        vault = VaultFilter.NotInVault,
        mark = FileMark.CANT_OPEN,
        annotated = Toggle.ONLY,
        starred = Toggle.NOT,
        reading = ReadingStatus.DONE,
    )

    @Test
    fun `a toggle goes from any to only to not and back`() {
        assertEquals(listOf(Toggle.ONLY, Toggle.NOT, Toggle.ANY), Toggle.entries.map { it.next() })
    }

    @Test
    fun `parts of a group exclude each other and a second tap turns one off`() {
        val updated = FileFilter().tapped(FileMark.UPDATED)
        assertEquals(FileMark.UPDATED, updated.mark)
        assertEquals(FileMark.NEW, updated.tapped(FileMark.NEW).mark)
        assertEquals(null, updated.tapped(FileMark.UPDATED).mark)

        val done = FileFilter().tapped(ReadingStatus.DONE)
        assertEquals(ReadingStatus.STARTED, done.tapped(ReadingStatus.STARTED).reading)
        assertEquals(null, done.tapped(ReadingStatus.DONE).reading)
    }

    @Test
    fun `the controls that are on are named`() {
        assertFalse(FileFilter(text = "  ").isOn)
        assertEquals(FilterControl.entries.toSet() - FilterControl.NEW - FilterControl.UPDATED, everything.on)
    }

    @Test
    fun `a tab keeps only the filters it has a control for`() {
        for (tab in FilterTab.entries) {
            val on = FileMark.entries.flatMap { everything.copy(mark = it).only(tab.controls).on }
            assertEquals(tab.controls, on.toSet())
        }
    }

    @Test
    fun `each tab has the controls that can change its list`() {
        val all = FilterControl.entries.toSet()
        fun greyed(tab: FilterTab) = all - tab.controls
        assertEquals(setOf(FilterControl.VAULT, FilterControl.CANT_OPEN), greyed(FilterTab.VAULTS))
        assertEquals(setOf(FilterControl.UPDATED, FilterControl.NEW), greyed(FilterTab.RECENT))
        assertEquals(
            setOf(FilterControl.UPDATED, FilterControl.NEW, FilterControl.STARRED),
            greyed(FilterTab.FAVORITES),
        )
        assertEquals(
            setOf(FilterControl.NAME, FilterControl.VAULT, FilterControl.READING),
            FilterTab.ANNOTATIONS.controls,
        )
    }

    @Test
    fun `an arrow turns on, then around, then off`() {
        for ((by, descendingFirst) in listOf(SortBy.NAME to false, SortBy.MODIFIED to true)) {
            val first = null.tapped(by)
            assertEquals(FileSort(by, descendingFirst), first)
            assertEquals(FileSort(by, !descendingFirst), first.tapped(by))
            assertEquals(null, first.tapped(by).tapped(by))
        }
    }

    @Test
    fun `an arrow turns the other one off and starts in its own direction`() {
        val reversed = FileSort(SortBy.NAME, descending = true)
        assertEquals(FileSort(SortBy.MODIFIED, descending = true), reversed.tapped(SortBy.MODIFIED))
    }
}
