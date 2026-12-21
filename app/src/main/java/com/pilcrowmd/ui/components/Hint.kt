// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.mdColors
import kotlin.math.roundToInt

/** A one-time hint shown beside the control it explains. Stored by [id] once seen. */
enum class Hint(val id: String) {
    /** Under the toolbar's mode button, the first time a document shows in Read or Edit. */
    HYBRID_LONG_PRESS("hybrid_long_press"),

    /** Over the file panel's Vaults tab, the first time the start screen shows. */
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
 * edge, or at its end with [arrowAtEnd]. With [above], the arrow is on its bottom edge instead, for a
 * control under it (a bottom bar). [onDismiss] runs on a tap on the bubble; whoever shows it also
 * closes it on a tap anywhere else. TalkBack reads [text] when the bubble appears.
 */
@Composable
fun HintBubble(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    arrowAtEnd: Boolean = false,
    above: Boolean = false,
) {
    val c = mdColors()
    Column(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = if (arrowAtEnd) Alignment.End else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .padding(top = if (above) 0.dp else ARROW_HEIGHT, bottom = if (above) ARROW_HEIGHT else 0.dp)
                .drawBehind {
                    val tipX = if (arrowAtEnd) size.width - ARROW_INSET.toPx() else ARROW_INSET.toPx()
                    val half = ARROW_HALF_WIDTH.toPx()
                    // The base 1 px inside the bubble's edge, the tip ARROW_HEIGHT outside it.
                    val base = if (above) size.height - 1f else 1f
                    val tip = if (above) size.height + ARROW_HEIGHT.toPx() else -ARROW_HEIGHT.toPx()
                    val arrow = Path().apply {
                        moveTo(tipX - half, base)
                        lineTo(tipX, tip)
                        lineTo(tipX + half, base)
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
 * A hint a [HintPopup] asked for: the bounds of the control it points at, in the root, and its text;
 * [above]: drawn over the control rather than under it.
 */
internal class ShownHint(
    val anchor: Rect,
    val text: String,
    val onDismiss: () -> Unit,
    val owner: Any,
    val above: Boolean = false,
) {
    fun sameAs(other: ShownHint) =
        owner === other.owner && anchor == other.anchor && text == other.text && above == other.above
}

/** Where [HintPopup]s hand their hint over to be drawn. At most one shows: the last one asked for. */
class HintHostState {
    private var shown by mutableStateOf<ShownHint?>(null)

    internal val current: ShownHint? get() = shown

    internal fun show(hint: ShownHint) {
        if (shown?.sameAs(hint) != true) shown = hint
    }

    internal fun clear(owner: Any) {
        if (shown?.owner === owner) shown = null
    }
}

private val LocalHintHost = staticCompositionLocalOf<HintHostState?> { null }

/**
 * Draws [content], and over it the bubble of the [HintPopup] inside it that is showing. The bubble is
 * part of this layout: no window of its own, and it takes no touches but those on itself.
 */
@Composable
fun HintHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { HintHostState() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    CompositionLocalProvider(LocalHintHost provides state) {
        Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
            content()
            state.current?.let { hint -> HintOverlay(hint, origin) }
        }
    }
}

/** [hint]'s bubble right under its control (over it, if [ShownHint.above]), the arrow at the control's middle. */
@Composable
private fun BoxScope.HintOverlay(hint: ShownHint, origin: Offset) {
    val inset = with(LocalDensity.current) { ARROW_INSET.roundToPx() }
    BoxWithConstraints(Modifier.matchParentSize()) {
        val width = constraints.maxWidth
        val middle = (hint.anchor.center.x - origin.x).roundToInt()
        val under = (hint.anchor.bottom - origin.y).roundToInt()
        val over = (hint.anchor.top - origin.y).roundToInt()
        // From the bubble's start, or from its end for a control in the far half: it opens toward the middle.
        val atEnd = middle > width / 2
        HintBubble(
            text = hint.text,
            onDismiss = hint.onDismiss,
            arrowAtEnd = atEnd,
            above = hint.above,
            modifier = Modifier.layout { measurable, constraints ->
                val bubble = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val x = if (atEnd) middle + inset - bubble.width else middle - inset
                val y = if (hint.above) over - bubble.height else under
                layout(constraints.maxWidth, constraints.maxHeight) {
                    bubble.place(x.coerceIn(0, (width - bubble.width).coerceAtLeast(0)), y)
                }
            },
        )
    }
}

/**
 * A hint under the control this is composed beside (put both in one Box or Column): the nearest
 * [HintHost] draws the [HintBubble] there. Takes no room. Without a host nothing shows.
 */
@Composable
fun HintPopup(text: String, onDismiss: () -> Unit) = HintAnchor(text, onDismiss, above = false)

/** As [HintPopup], over the control instead of under it: for one at the foot of the screen (a bottom bar). */
@Composable
fun HintPopupAbove(text: String, onDismiss: () -> Unit) = HintAnchor(text, onDismiss, above = true)

@Composable
private fun HintAnchor(text: String, onDismiss: () -> Unit, above: Boolean) {
    val host = LocalHintHost.current ?: return
    val owner = remember { Any() }
    val dismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(host, owner) { onDispose { host.clear(owner) } }
    Spacer(
        Modifier.size(0.dp).onGloballyPositioned { coordinates ->
            coordinates.parentLayoutCoordinates?.let { parent ->
                host.show(ShownHint(parent.boundsInRoot(), text, { dismiss() }, owner, above))
            }
        },
    )
}

/** The start screen's hints, in the order they show: one at a time, the next at the following touch. */
private val START_SCREEN_HINTS = listOf(Hint.VAULTS)

/**
 * The one-time hint to show now, if any: on the start screen the Vaults one; the annotations one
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
    startScreenShown -> START_SCREEN_HINTS.firstOrNull { it.id !in seen }
    annotationsPanelOpen -> Hint.ANNOTATIONS_EXPORT.takeIf { it.id !in seen }
    modeButtonShown && canEdit && mode != ViewMode.HYBRID -> Hint.HYBRID_LONG_PRESS.takeIf { it.id !in seen }
    else -> null
}
