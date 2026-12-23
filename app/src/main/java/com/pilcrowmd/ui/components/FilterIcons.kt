// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileMark
import com.pilcrowmd.domain.filter.FilterControl
import com.pilcrowmd.domain.filter.Toggle
import com.pilcrowmd.domain.reading.ReadingStatus

/** The name of a part of the marks group. */
@StringRes
internal fun FileMark.labelRes(): Int = when (this) {
    FileMark.CANT_OPEN -> R.string.filter_cant_open
    FileMark.UPDATED -> R.string.filter_updated
    FileMark.NEW -> R.string.filter_new
}

@Composable
internal fun FileMarkIcon(mark: FileMark, tint: Color, size: Dp) = when (mark) {
    FileMark.CANT_OPEN -> Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(size), tint)
    FileMark.UPDATED -> LetterMark(R.string.files_mark_updated_letter, tint, size)
    FileMark.NEW -> LetterMark(R.string.files_mark_new_letter, tint, size)
}

/** A mark's letter in a ring; sized in dp, as the ring does not grow with the font. */
@Composable
private fun LetterMark(@StringRes letter: Int, tint: Color, size: Dp) {
    val letterSize = with(LocalDensity.current) { (size * LETTER_SHARE).toSp() }
    Box(
        modifier = Modifier.size(size).border(1.5.dp, tint, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(letter),
            style = TextStyle(
                color = tint,
                fontSize = letterSize,
                lineHeight = letterSize,
                fontWeight = FontWeight.Bold,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            ),
        )
    }
}

/** F66: a reading status as a square: empty, half filled, or filled with a check. */
internal val ReadingStatus.icon: ImageVector
    get() = when (this) {
        ReadingStatus.NOT_STARTED -> Icons.Outlined.CheckBoxOutlineBlank
        ReadingStatus.STARTED -> HalfSquare
        ReadingStatus.DONE -> Icons.Filled.CheckBox
    }

private val HalfSquare: ImageVector by lazy {
    ImageVector.Builder(
        name = "HalfSquare",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zM19 5V19H5z",
        ),
        fill = SolidColor(Color.Black),
    ).build()
}

/** The filters of [filter] that are on, small, in the order of the open list; the search shows in its field. */
@Composable
internal fun ActiveFilterIcons(filter: FileFilter, tint: Color, surface: Color) {
    val icon: @Composable (ImageVector) -> Unit = { Icon(it, null, Modifier.size(ACTIVE_ICON), tint) }
    val on = filter.on
    if (FilterControl.MODIFIED in on) icon(Icons.Outlined.CalendarToday)
    if (FilterControl.VAULT in on) icon(Icons.Outlined.Folder)
    filter.mark?.let { FileMarkIcon(it, tint, ACTIVE_ICON) }
    if (FilterControl.ANNOTATED in on) {
        Box(if (filter.annotated == Toggle.NOT) Modifier.struckThrough(tint, surface) else Modifier) {
            icon(Icons.AutoMirrored.Outlined.Comment)
        }
    }
    if (FilterControl.STARRED in on) {
        icon(if (filter.starred == Toggle.NOT) Icons.Outlined.StarOutline else Icons.Filled.Star)
    }
    filter.reading?.let { icon(it.icon) }
}

/** A line across the content from top left to bottom right, set off from it by a line of [surface]. */
internal fun Modifier.struckThrough(line: Color, surface: Color): Modifier = drawWithContent {
    drawContent()
    val width = STRIKE_WIDTH.toPx()
    val over = STRIKE_OVER.toPx()
    fun strike(color: Color, right: Float) = drawLine(
        color = color,
        start = Offset(right - over, -over),
        end = Offset(size.width + over + right, size.height + over),
        strokeWidth = width,
    )
    strike(surface, width * GAP_SHIFT)
    strike(line, 0f)
}

private const val LETTER_SHARE = 0.55f
private const val GAP_SHIFT = 1.4f
private val ACTIVE_ICON = 18.dp
private val STRIKE_WIDTH = 2.dp
private val STRIKE_OVER = 1.dp
