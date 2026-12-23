// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.FileMark
import com.pilcrowmd.domain.filter.FilterControl
import com.pilcrowmd.domain.filter.Toggle
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.mdColors

/** F64: two groups of three buttons, one on at most in each, and between them two toggles of three states. */
@Composable
internal fun FilterToggles(rows: FilterRows) {
    val filter = rows.filter
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PartGroup(FileMark.entries) { mark, shape ->
            Part(
                label = stringResource(mark.labelRes()),
                on = filter.mark == mark,
                enabled = mark.control in rows.controls,
                shape = shape,
                onClick = { rows.change { it.tapped(mark) } },
            ) { FileMarkIcon(mark, it, TOGGLE_ICON) }
        }
        ThreeStates(
            R.string.filter_annotated,
            Icons.AutoMirrored.Outlined.Comment,
            filter.annotated,
            enabled = FilterControl.ANNOTATED in rows.controls,
        ) { rows.change { it.copy(annotated = it.annotated.next()) } }
        ThreeStates(
            R.string.filter_starred,
            Icons.Filled.Star,
            filter.starred,
            enabled = FilterControl.STARRED in rows.controls,
        ) { rows.change { it.copy(starred = it.starred.next()) } }
        PartGroup(ReadingStatus.entries) { status, shape ->
            Part(
                label = stringResource(status.labelRes()),
                on = filter.reading == status,
                enabled = FilterControl.READING in rows.controls,
                shape = shape,
                onClick = { rows.change { it.tapped(status) } },
            ) { Icon(status.icon, null, Modifier.size(TOGGLE_ICON), it) }
        }
    }
}

/** One button in as many [parts], split by lines; [part] draws one in its shape. */
@Composable
private fun <T> RowScope.PartGroup(parts: List<T>, part: @Composable RowScope.(T, Shape) -> Unit) {
    val c = mdColors()
    val outline = RoundedCornerShape(FIELD_CORNER)
    val drawn = Modifier.padding(vertical = TOGGLE_INSET)
    Box(Modifier.weight(1f).height(48.dp)) {
        Box(Modifier.matchParentSize().then(drawn).background(c.primaryBackground, outline))
        Row(Modifier.matchParentSize()) {
            parts.forEachIndexed { i, value ->
                val start = if (i == 0) FIELD_CORNER else 0.dp
                val end = if (i == parts.lastIndex) FIELD_CORNER else 0.dp
                part(value, RoundedCornerShape(start, end, end, start))
                if (i < parts.lastIndex) Spacer(drawn.width(1.dp).fillMaxHeight().background(c.border))
            }
        }
        Box(Modifier.matchParentSize().then(drawn).border(1.dp, c.border, outline))
    }
}

/** A part of a group: filled with the accent while [on]. [icon] is given its color. */
@Suppress("LongParameterList") // The part's look and state, each a plain value.
@Composable
private fun RowScope.Part(
    label: String,
    on: Boolean,
    enabled: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val c = mdColors()
    ButtonName(label, Modifier.weight(1f)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .toggleable(value = on, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
                .semantics { contentDescription = label },
        ) {
            Face(if (on) c.accent else Color.Transparent, Color.Transparent, shape, enabled) {
                icon(if (on) c.onAccent else c.secondaryText)
            }
        }
    }
}

/** A filter that goes from any to only, filled, to not, struck through, and back. */
@Composable
private fun ThreeStates(
    @StringRes label: Int,
    icon: ImageVector,
    toggle: Toggle,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = mdColors()
    val name = stringResource(label)
    val told = stringResource(toggle.stateRes())
    ButtonName(name) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 48.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = name
                    stateDescription = told
                },
        ) {
            val (face, content) = when (toggle) {
                Toggle.ANY -> c.primaryBackground to c.secondaryText
                Toggle.ONLY -> c.accent to c.onAccent
                Toggle.NOT -> c.accent.copy(alpha = SOFT_ACCENT).compositeOver(c.secondarySurface) to c.accent
            }
            val outline = if (toggle == Toggle.ANY) c.border else c.accent
            Face(face, outline, RoundedCornerShape(FIELD_CORNER), enabled) {
                Box(if (toggle == Toggle.NOT) Modifier.struckThrough(content, face) else Modifier) {
                    Icon(icon, null, Modifier.size(TOGGLE_ICON), content)
                }
            }
        }
    }
}

/** A toggle's drawn part, 40 dp high in its 48 dp of touch. */
@Composable
private fun BoxScope.Face(fill: Color, outline: Color, shape: Shape, enabled: Boolean, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .matchParentSize()
            .padding(vertical = TOGGLE_INSET)
            .background(fill, shape)
            .border(1.dp, outline, shape)
            .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/** What TalkBack says of a toggle's state. */
@StringRes
internal fun Toggle.stateRes(): Int = when (this) {
    Toggle.ANY -> R.string.filter_state_any
    Toggle.ONLY -> R.string.filter_state_only
    Toggle.NOT -> R.string.filter_state_not
}

/** The soft fill of something chosen: the accent at this alpha. */
internal const val SOFT_ACCENT = 0.14f

private val TOGGLE_ICON = 20.dp
private val TOGGLE_INSET = 4.dp
