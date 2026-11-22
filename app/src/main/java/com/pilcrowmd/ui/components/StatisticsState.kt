// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import com.pilcrowmd.domain.model.DocumentStatistics

/** What the Statistics dialog shows: the count still running, its result, or that memory ran out. */
sealed interface StatisticsState {
    data object Counting : StatisticsState

    data class Counted(val statistics: DocumentStatistics) : StatisticsState

    data object OutOfMemory : StatisticsState
}
