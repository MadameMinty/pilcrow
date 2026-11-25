// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

enum class ThemeMode {
    DARK,
    AMOLED, // M-92: a true-black page for OLED screens. Persisted by name, like the others.
    LIGHT,
}

/**
 * The theme on screen: [chosen], or with [followSystem] the one that matches the system's dark
 * setting ([systemDark]): Dark or Light.
 */
fun effectiveTheme(chosen: ThemeMode, followSystem: Boolean, systemDark: Boolean): ThemeMode = when {
    !followSystem -> chosen
    systemDark -> ThemeMode.DARK
    else -> ThemeMode.LIGHT
}
