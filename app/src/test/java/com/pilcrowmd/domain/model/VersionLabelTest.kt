// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/** The version line of Settings → About: its month is the release-prep date's, in UTC. */
class VersionLabelTest {

    private val defaultZone: TimeZone = TimeZone.getDefault()

    @After
    fun restoreZone() = TimeZone.setDefault(defaultZone)

    @Test
    fun `the About month is taken in UTC, not the device timezone`() {
        // 1 October at UTC midnight is still 30 September in Los Angeles: a label computed in the
        // device's zone would say September.
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        assertEquals("1.0.11 · October 2026", versionLabel("1.0.11", utcMidnightMillis("2026-10-01")))
    }

    @Test
    fun `the About month is named in the app language`() {
        val oct = utcMidnightMillis("2026-10-01")
        fun label(locale: Locale) = versionLabel("1.1.5", oct) { standaloneMonthYear(it, locale) }
        assertEquals("1.1.5 · ottobre 2026", label(Locale.ITALIAN))
        assertEquals("1.1.5 · October 2026", label(Locale.ENGLISH))
        assertEquals("1.1.5 · жовтень 2026", label(Locale.forLanguageTag("uk")))
    }

    @Test
    fun `without a date About shows the bare version`() {
        assertEquals("1.0.11", versionLabel("1.0.11", null))
        assertEquals("", versionLabel("", utcMidnightMillis("2026-10-01")))
    }

    @Test
    fun `the prep date parses as UTC midnight, and a malformed one is null`() {
        assertEquals(1_790_726_400_000L, utcMidnightMillis("2026-09-30"))
        assertNull(utcMidnightMillis("2026-9-30"))
        assertNull(utcMidnightMillis("TBD"))
    }
}
