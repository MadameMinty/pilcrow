// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.model

/** Hedera: the "Tab selected at start" setting, for the file panel. Persisted by name, like [ReadingWidth]. */
enum class StartTab {
    RECENT, // The default.
    FAVORITES,
    ANNOTATIONS,
    LAST_USED, // The tab selected when the app was last used, whichever it was.
}
