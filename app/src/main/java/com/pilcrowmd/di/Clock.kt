// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.di

/**
 * Wall-clock time, injected so date-gated behaviour can be tested at an exact boundary.
 *
 * Provided by [AppContainer]. Only the rating card (M-177) reads it; the other
 * `System.currentTimeMillis()` call sites are deliberately left alone.
 */
fun interface Clock {
    /** Milliseconds since the epoch, by the device clock. */
    fun nowMillis(): Long
}
