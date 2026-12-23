// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import com.pilcrowmd.domain.folders.Mark
import com.pilcrowmd.domain.reading.ReadingStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** F63, F64: which rows pass a tab's filters, and in what order. */
class FilterFilesTest {

    private fun row(name: String, modified: Long? = null, id: String = name) =
        FilterRow(id, name, lastModified = modified)

    private fun List<FilterRow>.by(filter: FileFilter = FileFilter(), sort: FileSort? = null) =
        filterFiles(this, FilterNames(this), filter, sort, ZoneOffset.UTC)

    private fun List<FilteredRow>.ids() = map { it.row.id }

    private val nameUp = FileSort(SortBy.NAME, descending = false)
    private val nameDown = FileSort(SortBy.NAME, descending = true)
    private val newest = FileSort(SortBy.MODIFIED, descending = true)
    private val oldest = FileSort(SortBy.MODIFIED, descending = false)

    @Test
    fun `with no filter and no sort every file is there in the tab's own order`() {
        val rows = listOf(row("b.md"), row("a.md"), row("c.md"))
        assertEquals(listOf("b.md", "a.md", "c.md"), rows.by().ids())
    }

    @Test
    fun `each filter picks its rows`() {
        val plain = row("plain")
        val rows = listOf(
            plain,
            plain.copy(id = "broken", cantOpen = true),
            plain.copy(id = "updated", mark = Mark.UPDATED),
            plain.copy(id = "new", mark = Mark.NEW),
            plain.copy(id = "starred", starred = true),
            plain.copy(id = "annotated", annotated = true),
            plain.copy(id = "done", reading = ReadingStatus.DONE),
            plain.copy(id = "in A", vaults = setOf("A")),
            plain.copy(id = "in both", vaults = setOf("A", "B")),
        )
        val all = rows.map { it.id }

        assertEquals(listOf("broken"), rows.by(FileFilter(mark = FileMark.CANT_OPEN)).ids())
        assertEquals(listOf("updated"), rows.by(FileFilter(mark = FileMark.UPDATED)).ids())
        assertEquals(listOf("new"), rows.by(FileFilter(mark = FileMark.NEW)).ids())
        assertEquals(listOf("starred"), rows.by(FileFilter(starred = Toggle.ONLY)).ids())
        assertEquals(all - "starred", rows.by(FileFilter(starred = Toggle.NOT)).ids())
        assertEquals(listOf("annotated"), rows.by(FileFilter(annotated = Toggle.ONLY)).ids())
        assertEquals(all - "annotated", rows.by(FileFilter(annotated = Toggle.NOT)).ids())
        assertEquals(listOf("done"), rows.by(FileFilter(reading = ReadingStatus.DONE)).ids())
        assertEquals(all - "done", rows.by(FileFilter(reading = ReadingStatus.NOT_STARTED)).ids())
        assertEquals(listOf("in A", "in both"), rows.by(FileFilter(vault = VaultFilter.In("A"))).ids())
        assertEquals(listOf("in both"), rows.by(FileFilter(vault = VaultFilter.In("B"))).ids())
        assertEquals(all - "in A" - "in both", rows.by(FileFilter(vault = VaultFilter.NotInVault)).ids())
    }

    @Test
    fun `several filters narrow together`() {
        val day = LocalDate.of(2026, 12, 16)
        val match = FilterRow(
            id = "match",
            name = "plan.md",
            lastModified = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            annotated = true,
            reading = ReadingStatus.STARTED,
            vaults = setOf("A"),
        )
        val rows = listOf(
            match,
            match.copy(id = "name", name = "trip.md"),
            match.copy(id = "date", lastModified = 1L),
            match.copy(id = "annotated", annotated = false),
            match.copy(id = "starred", starred = true),
            match.copy(id = "reading", reading = ReadingStatus.DONE),
            match.copy(id = "vault", vaults = setOf("B")),
        )
        val filter = FileFilter(
            text = "plan",
            modified = ModifiedRange(from = day),
            vault = VaultFilter.In("A"),
            annotated = Toggle.ONLY,
            starred = Toggle.NOT,
            reading = ReadingStatus.STARTED,
        )
        assertEquals(listOf("match"), rows.by(filter).ids())
    }

    @Test
    fun `a file without a date is hidden while a date filter is on`() {
        val rows = listOf(row("none"), row("zero", 0), row("minus", -1), row("known", 1))
        val until = FileFilter(modified = ModifiedRange(to = LocalDate.of(2026, 1, 1)))
        assertEquals(listOf("known"), rows.by(until).ids())
    }

    @Test
    fun `sorting by date puts unknown dates last in both directions`() {
        val rows = listOf(row("none"), row("old", 1), row("zero", 0), row("new", 2), row("old too", 1))
        assertEquals(listOf("new", "old", "old too", "none", "zero"), rows.by(sort = newest).ids())
        assertEquals(listOf("old", "old too", "new", "none", "zero"), rows.by(sort = oldest).ids())
    }

    @Test
    fun `sorting by name is natural, without case or extension`() {
        val rows = listOf("note 10.md", "plan B.md", "Note 2.md", "plan.md").map { row(it) }
        val up = listOf("Note 2.md", "note 10.md", "plan.md", "plan B.md")
        assertEquals(up, rows.by(sort = nameUp).ids())
        assertEquals(up.reversed(), rows.by(sort = nameDown).ids())
    }

    @Test
    fun `a search puts the best match first, then keeps the tab's own order`() {
        val rows = listOf("my plan.md", "plan z.md", "trip.md", "plan a.md").map { row(it) }
        val hits = rows.by(FileFilter(text = "PLÁN"))
        assertEquals(listOf("plan z.md", "plan a.md", "my plan.md"), hits.ids())
        assertEquals(listOf(0..3, 0..3, 3..6), hits.map { it.match })
    }

    @Test
    fun `sorted by name a search still puts the best match first`() {
        val rows = listOf("a plan.md", "plan z.md", "b plan.md", "plan a.md").map { row(it) }
        val plan = FileFilter(text = "plan")
        assertEquals(listOf("plan a.md", "plan z.md", "a plan.md", "b plan.md"), rows.by(plan, nameUp).ids())
        assertEquals(listOf("plan z.md", "plan a.md", "b plan.md", "a plan.md"), rows.by(plan, nameDown).ids())
    }

    @Test
    fun `sorted by date the date wins over the match`() {
        val rows = listOf(row("plan.md", 1), row("my plan.md", 2), row("trip.md", 3))
        val hits = rows.by(FileFilter(text = "plan"), newest)
        assertEquals(listOf("my plan.md", "plan.md"), hits.ids())
        assertEquals(listOf(3..6, 0..3), hits.map { it.match })
    }

    @Test
    fun `a file listed in two folders comes once, where it matched best`() {
        val rows = listOf("Archive", "Projects").map { row("plan.md", id = "1").copy(folders = listOf(it)) }
        assertEquals(listOf("Archive"), rows.by().single().row.folders)
        assertEquals(listOf("Projects"), rows.by(FileFilter(text = "projects plan")).single().row.folders)
    }
}
