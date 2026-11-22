// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import com.pilcrowmd.ui.theme.mdColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A long press on [content], or a mouse resting on it, shows [text] beside it: the word for a control
 * that draws only a glyph, the same string TalkBack reads as its label, or a detail of a labeled
 * control that TalkBack does not read. A tap still goes to [content].
 *
 * The wrapper adds no long-press action and no second node with the label, and the tooltip takes no
 * focus. [modifier] places the wrapper where [content] alone would sit: it goes on a plain [Box], the
 * wrapper's outermost layout, because [TooltipBox] does not pass a parent's placement (such as
 * `align` in a Box) on to its anchor in a release build.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = mdColors()
    val state = rememberTooltipState()
    val scope = rememberCoroutineScope()
    Box(modifier) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = {
                PlainTooltip(containerColor = c.secondarySurface, contentColor = c.primaryText) { Text(text) }
            },
            state = state,
            modifier = Modifier.showOnLongPress(state, scope).showOnHover(state, scope),
            focusable = false,
            // Its own handling would add a long-press action on a node of the wrapper's, a second stop for TalkBack.
            enableUserInput = false,
            content = content,
        )
    }
}

/**
 * Watches a finger or stylus from the pass that runs before [Tooltip]'s content, and keeps the release
 * of a long press from it. Moves are not consumed.
 */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.showOnLongPress(state: TooltipState, scope: CoroutineScope) = pointerInput(state) {
    awaitEachGesture {
        val pass = PointerEventPass.Initial
        val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
        // A mouse has hover for this; its held click stays a click.
        if (down.type != PointerType.Touch && down.type != PointerType.Stylus) return@awaitEachGesture
        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            waitForUpOrCancellation(pass)
            true
        }
        if (ended == null) {
            scope.launch { state.show(MutatePriority.UserInput) }
            // Moves pass on, so a parent can still scroll.
            waitForUpOrCancellation(pass)?.consume()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.showOnHover(state: TooltipState, scope: CoroutineScope) = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.firstOrNull()?.type == PointerType.Mouse) {
                when (event.type) {
                    PointerEventType.Enter -> scope.launch { state.show(MutatePriority.UserInput) }
                    PointerEventType.Exit -> state.dismiss()
                }
            }
        }
    }
}
