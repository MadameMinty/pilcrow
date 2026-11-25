// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** The theme on screen: the chosen one, or Dark and Light after the system when following it. */
class EffectiveThemeTest {

    @Test
    fun `a chosen theme ignores the system`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, effectiveTheme(mode, followSystem = false, systemDark = true))
            assertEquals(mode, effectiveTheme(mode, followSystem = false, systemDark = false))
        }
    }

    @Test
    fun `following the system with AMOLED as its night gives AMOLED at night and Light by day`() {
        assertEquals(
            ThemeMode.AMOLED,
            effectiveTheme(ThemeMode.DARK, true, systemDark = true, night = ThemeMode.AMOLED),
        )
        assertEquals(
            ThemeMode.LIGHT,
            effectiveTheme(ThemeMode.DARK, true, systemDark = false, night = ThemeMode.AMOLED),
        )
    }

    @Test
    fun `following the system gives Dark at night and Light by day, whatever was chosen`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(ThemeMode.DARK, effectiveTheme(mode, followSystem = true, systemDark = true))
            assertEquals(ThemeMode.LIGHT, effectiveTheme(mode, followSystem = true, systemDark = false))
        }
    }
}
