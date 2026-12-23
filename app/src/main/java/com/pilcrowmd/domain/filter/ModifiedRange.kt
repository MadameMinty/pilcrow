// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Files changed from the day [from] to the day [to], both included; null leaves that side open.
 * [shortcut] is the one tapped, where another gives the same days.
 */
data class ModifiedRange(
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val shortcut: ModifiedShortcut? = null,
) {
    val isOn: Boolean get() = from != null || to != null

    /** Whether [millis] falls on one of the days, as [zone] counts them. An unknown date never does. */
    fun holds(millis: Long?, zone: ZoneId): Boolean {
        val known = knownDate(millis) ?: return false
        val day = Instant.ofEpochMilli(known).atZone(zone).toLocalDate()
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
    }
}

private const val DAYS_IN_WEEK = 7L
private const val DAYS_IN_MONTH = 30L

/** The one-tap ranges: each sets only the first day. */
enum class ModifiedShortcut(private val firstDay: (LocalDate) -> LocalDate) {
    TODAY({ it }),
    LAST_7_DAYS({ it.minusDays(DAYS_IN_WEEK) }),
    LAST_30_DAYS({ it.minusDays(DAYS_IN_MONTH) }),
    THIS_YEAR({ it.withDayOfYear(1) }),
    ;

    fun range(today: LocalDate): ModifiedRange {
        val days = ModifiedRange(from = firstDay(today))
        return if (of(days, today) == this) days else days.copy(shortcut = this)
    }

    private fun gives(range: ModifiedRange, today: LocalDate) = range.to == null && range.from == firstDay(today)

    companion object {
        /** The shortcut that gives [range] on [today], if any: the one tapped, else the first. */
        fun of(range: ModifiedRange, today: LocalDate): ModifiedShortcut? =
            (listOfNotNull(range.shortcut) + entries).firstOrNull { it.gives(range, today) }
    }
}

/** A provider's date, or null when it gave none: some answer 0 or less for unknown. */
internal fun knownDate(millis: Long?): Long? = millis?.takeIf { it > 0 }
