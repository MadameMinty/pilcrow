// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/** How far a finger pulls before it counts. */
private val PULL = 32.dp

/** Adds up one drag and calls [onPulled] once, when it has gone [distance] px [up] or down. */
private class PullCounter(private val up: Boolean, private val distance: Float, private val onPulled: () -> Unit) {
    private var pulled = 0f
    private var told = false

    fun start() {
        pulled = 0f
        told = false
    }

    fun move(delta: Float) {
        // Turning back starts over, so only a pull all one way counts.
        pulled = (pulled + if (up) -delta else delta).coerceAtLeast(0f)
        if (told || pulled < distance) return
        told = true
        onPulled()
    }
}

/**
 * Calls [onPulled] when a finger is pulled [up] (or down) on it. A scrolling list in it scrolls first:
 * only what is left of the drag at the list's end is a pull.
 */
@Composable
internal fun Modifier.onPull(up: Boolean, onPulled: () -> Unit): Modifier {
    val act by rememberUpdatedState(onPulled)
    val distance = with(LocalDensity.current) { PULL.toPx() }
    val pull = remember(up, distance) { PullCounter(up, distance) { act() } }
    val rest = remember(pull) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) pull.move(available.y)
                return Offset.Zero
            }

            // The finger is off the list.
            override suspend fun onPreFling(available: Velocity): Velocity {
                pull.start()
                return Velocity.Zero
            }
        }
    }
    return nestedScroll(rest).draggable(
        state = rememberDraggableState(pull::move),
        orientation = Orientation.Vertical,
        onDragStarted = { pull.start() },
    )
}
