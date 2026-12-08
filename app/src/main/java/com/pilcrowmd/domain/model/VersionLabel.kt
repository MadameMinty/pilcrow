// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** An ISO `YYYY-MM-DD` date as UTC midnight in epoch millis, or null if it does not parse. */
fun utcMidnightMillis(isoDate: String): Long? = runCatching {
    LocalDate.parse(isoDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}.getOrNull()

/**
 * The version as Settings → About shows it, e.g. `1.0.11 · October 2026` (M-174). The month is
 * taken in UTC, so the same build shows the same month in every timezone. Without a date it is the
 * bare version name. The month is named in [locale], the app's current language, in its
 * standalone form (`LLLL`), which Ukrainian needs: `жовтень`, not the genitive `жовтня` (S8-A104).
 */
fun versionLabel(versionName: String, releaseMillis: Long?, locale: Locale = Locale.ENGLISH): String {
    if (versionName.isEmpty() || releaseMillis == null) return versionName
    val month = Instant.ofEpochMilli(releaseMillis).atZone(ZoneOffset.UTC)
        .format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
    return "$versionName · $month"
}
