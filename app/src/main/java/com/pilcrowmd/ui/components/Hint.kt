// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.mdColors

/** A one-time hint shown beside the control it explains. Stored by [id] once seen. */
enum class Hint(val id: String) {
    /** Under the toolbar's mode button, the first time a document shows in Read or Edit. */
    HYBRID_LONG_PRESS("hybrid_long_press"),

    /** Under the Vaults square, the first time the start screen shows. */
    VAULTS("vaults"),

    /** Under the Save and Share buttons, the first time the annotations panel opens. */
    ANNOTATIONS_EXPORT("annotations_export"),

    /**
     * Under the toolbar's greyed-out annotations button, whenever it is tapped: how to make the first
     * annotation. An answer to that tap, so it is never stored as seen.
     */
    HOW_TO_ANNOTATE("how_to_annotate"),
}

private val ARROW_HEIGHT = 8.dp
private val ARROW_HALF_WIDTH = 8.dp

/** How far the arrow's tip sits from the bubble's edge: the middle of a 42 to 48 dp button there. */
private val ARROW_INSET = 22.dp

/**
 * A bubble with an arrow on its top edge, pointing at the control above it: at the start of that
 * edge, or at its end with [arrowAtEnd]. [onDismiss] runs on a tap on the bubble; whoever shows it
 * also closes it on a tap anywhere else. TalkBack reads [text] when the bubble appears.
 */
@Composable
fun HintBubble(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, arrowAtEnd: Boolean = false) {
    val c = mdColors()
    Column(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = if (arrowAtEnd) Alignment.End else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .padding(top = ARROW_HEIGHT)
                .drawBehind {
                    val tipX = if (arrowAtEnd) size.width - ARROW_INSET.toPx() else ARROW_INSET.toPx()
                    val half = ARROW_HALF_WIDTH.toPx()
                    val arrow = Path().apply {
                        moveTo(tipX - half, 1f)
                        lineTo(tipX, -ARROW_HEIGHT.toPx())
                        lineTo(tipX + half, 1f)
                        close()
                    }
                    drawPath(arrow, c.accent)
                    // Keeps the arrow's base joined to the bubble where its corner is rounded.
                    drawCircle(c.accent, radius = 0f, center = Offset(tipX, 0f))
                }
                .clip(RoundedCornerShape(12.dp))
                .drawBehind { drawRect(c.accent) }
                .clickable(onClick = onDismiss)
                .widthIn(max = 280.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(text = text, color = c.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * [HintBubble] in a window of its own, right under the control this is composed beside (put both in
 * one Box). The arrow points at that control's middle: from the bubble's start, or from its end for a
 * control in the far half of the screen, so the bubble always opens toward the screen's middle.
 * It takes no touches but those on itself.
 */
@Composable
fun HintPopup(text: String, onDismiss: () -> Unit) {
    var arrowAtEnd by remember { mutableStateOf(false) }
    val inset = with(LocalDensity.current) { ARROW_INSET.roundToPx() }
    val position = remember(inset) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val middle = anchorBounds.left + anchorBounds.width / 2
                val atEnd = middle > windowSize.width / 2
                arrowAtEnd = atEnd
                val x = if (atEnd) middle + inset - popupContentSize.width else middle - inset
                val furthest = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                return IntOffset(x.coerceIn(0, furthest), anchorBounds.bottom)
            }
        }
    }
    Popup(popupPositionProvider = position) {
        HintBubble(text = text, onDismiss = onDismiss, arrowAtEnd = arrowAtEnd)
    }
}

/**
 * The one-time hint to show now, if any: the Vaults one on the start screen; the annotations one
 * while their panel is open; else the Hybrid one while a document that can be edited shows in Read or
 * Edit with the mode button on screen. None while [seen] is not read yet (null).
 */
@Suppress("LongParameterList") // Each input is one condition of a hint.
fun hintToShow(
    enabled: Boolean,
    seen: Set<String>?,
    startScreenShown: Boolean,
    annotationsPanelOpen: Boolean,
    modeButtonShown: Boolean,
    mode: ViewMode,
    canEdit: Boolean,
): Hint? = when {
    !enabled || seen == null -> null
    startScreenShown -> Hint.VAULTS.takeIf { it.id !in seen }
    annotationsPanelOpen -> Hint.ANNOTATIONS_EXPORT.takeIf { it.id !in seen }
    modeButtonShown && canEdit && mode != ViewMode.HYBRID -> Hint.HYBRID_LONG_PRESS.takeIf { it.id !in seen }
    else -> null
}
