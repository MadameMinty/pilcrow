// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import com.pilcrowmd.domain.folders.NOTE_NAME_ORDER

/** The rows with a sort arrow. [descendingFirst]: the direction the first tap gives. */
enum class SortBy(val control: FilterControl, val descendingFirst: Boolean) {
    NAME(FilterControl.NAME, descendingFirst = false),
    MODIFIED(FilterControl.MODIFIED, descendingFirst = true),
}

/** F63: the arrow that is on. No arrow on, a null sort, is the tab's own order. */
data class FileSort(val by: SortBy, val descending: Boolean = by.descendingFirst)

/** The sort after a tap on the arrow of [by]: on, then turned around, then off. */
fun FileSort?.tapped(by: SortBy): FileSort? = when {
    this == null || this.by != by -> FileSort(by)
    descending == by.descendingFirst -> copy(descending = !descending)
    else -> null
}

/** This list by [sort]. Equal ones keep their order; unknown dates come last in both directions. */
fun <T> List<T>.ordered(sort: FileSort?, name: (T) -> String, lastModified: (T) -> Long?): List<T> = when (sort?.by) {
    null -> this
    SortBy.NAME -> sortedWith(compareBy(if (sort.descending) NOTE_NAME_ORDER.reversed() else NOTE_NAME_ORDER, name))
    SortBy.MODIFIED -> {
        val (known, unknown) = partition { knownDate(lastModified(it)) != null }
        val sorted = if (sort.descending) known.sortedByDescending(lastModified) else known.sortedBy(lastModified)
        sorted + unknown
    }
}
