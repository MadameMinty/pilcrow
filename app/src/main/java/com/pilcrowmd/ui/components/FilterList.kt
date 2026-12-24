// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // The open list and what its rows share.

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterControl
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.accentText
import com.pilcrowmd.ui.theme.mdColors

/** What the open list's rows show and do; [controls] are those that work in the tab, the rest are greyed. */
internal class FilterRows(
    val filter: FileFilter,
    val sort: FileSort?,
    val controls: Set<FilterControl>,
    val change: ((FileFilter) -> FileFilter) -> Unit,
    val onSort: (SortBy) -> Unit,
)

/**
 * F64: every filter of [tab], over the bottom bar. On top how many files pass and, while a filter is on,
 * Clear; then name, date and vault, the first two with their sort arrow (F63), and a row of toggles. It
 * leaves more than half of the screen to the rest, and scrolls where that is too little for it.
 */
@Composable
internal fun FilterList(
    filters: PanelFilters,
    tab: FilterTab,
    state: FilePanelState,
    onTyping: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val c = mdColors()
    val ui = filters.ui(tab)
    val filter = filters.filter(tab)
    val rows = FilterRows(filter, ui.sort, ui.controls, { filters.onFilter(tab, it) }, { filters.onSort(tab, it) })
    val title = stringResource(R.string.filter_open)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * MAX_SHARE).dp
    var datesOpen by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .onPull(up = false, onClose)
            .semantics { paneTitle = title },
        shape = RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER),
        color = c.secondarySurface,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.topOutline(c.border).padding(top = 4.dp, bottom = 6.dp)) {
            val count = ui.result?.let { it.rows.size to it.total }
            FilterHeader(count, filter.isOn, onClear = { rows.change { FileFilter() } }, onClose)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                FilterRow(R.string.filter_name, { SortArrow(SortBy.NAME, rows) }) {
                    val onText = { text: String -> rows.change { it.copy(text = text) } }
                    NameField(filter.text, onText, onTyping, corner = FIELD_CORNER)
                }
                FilterRow(R.string.filter_modified, { SortArrow(SortBy.MODIFIED, rows) }) {
                    Selector(
                        icon = Icons.Outlined.CalendarToday,
                        label = R.string.filter_modified,
                        value = modifiedText(filter.modified, filters.today()),
                        on = filter.modified.isOn,
                        enabled = FilterControl.MODIFIED in rows.controls,
                    ) { datesOpen = true }
                }
                FilterRow(R.string.filter_vault, {}) { VaultSelector(rows, state) }
                FilterToggles(rows)
            }
        }
    }
    if (datesOpen) {
        ModifiedDialog(
            range = filter.modified,
            today = filters.today(),
            onChosen = { range -> rows.change { it.copy(modified = range) } },
            onDismiss = { datesOpen = false },
        )
    }
}

/** The sheet's edge, along its top and round its corners. */
private fun Modifier.topOutline(color: Color) = drawWithContent {
    drawContent()
    val line = 1.dp.toPx()
    val corner = SHEET_CORNER.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(-line / 2, line / 2),
        size = Size(size.width + line, size.height + corner * 2),
        cornerRadius = CornerRadius(corner),
        style = Stroke(line),
    )
}

/** "M of N" or "N files" from [count], Clear in the middle while a filter is [on], and the chevron. */
@Composable
private fun FilterHeader(count: Pair<Int, Int>?, on: Boolean, onClear: () -> Unit, onClose: () -> Unit) {
    val c = mdColors()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        val text = when {
            count == null -> ""
            on -> stringResource(R.string.filter_count, count.first, count.second)
            else -> pluralStringResource(R.plurals.file_panel_folder_files, count.second, count.second)
        }
        Text(
            text = text,
            color = c.primaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(start = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (on) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Button, onClick = onClear)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Close, null, Modifier.size(16.dp), c.accentText())
                Text(
                    text = stringResource(R.string.filter_clear),
                    color = c.accentText(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            val close = stringResource(R.string.filter_close)
            ButtonName(close) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.ExpandMore, close, Modifier.size(20.dp), c.secondaryText)
                }
            }
        }
    }
}

/** One row: its [arrow], its name, which the control beside it says to TalkBack, and that [control]. */
@Composable
private fun FilterRow(@StringRes label: Int, arrow: @Composable () -> Unit, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp)) { arrow() }
        // Wider with the font, up to where the field would be too narrow.
        val width = LABEL_WIDTH * LocalDensity.current.fontScale.coerceIn(1f, LABEL_MAX_SCALE)
        Text(
            text = stringResource(label),
            color = mdColors().primaryText,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp).width(width).padding(end = 8.dp).clearAndSetSemantics {},
        )
        Box(Modifier.weight(1f)) { control() }
    }
}

/** F63: off shows the direction the first tap gives; on, its own, on a disc of the accent. */
@Composable
private fun SortArrow(by: SortBy, rows: FilterRows) {
    val c = mdColors()
    val sort = rows.sort?.takeIf { it.by == by }
    val descending = sort?.descending ?: by.descendingFirst
    val enabled = by.control in rows.controls
    val label = stringResource(if (by == SortBy.NAME) R.string.filter_sort_name else R.string.filter_sort_modified)
    val told = stringResource(
        when (sort?.descending) {
            null -> R.string.filter_sort_off
            true -> R.string.filter_sort_descending
            false -> R.string.filter_sort_ascending
        },
    )
    ButtonName(label) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button) { rows.onSort(by) }
                .semantics {
                    contentDescription = label
                    stateDescription = told
                }
                .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(30.dp).background(if (sort != null) c.accent else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (descending) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                    contentDescription = null,
                    tint = if (sort != null) c.onAccent else c.secondaryText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** A field that opens a choice: its [value], in the accent while [on]. TalkBack reads [label] first. */
@Suppress("LongParameterList") // The field's parts, each a plain value.
@Composable
private fun Selector(
    icon: ImageVector,
    @StringRes label: Int,
    value: String,
    on: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = mdColors()
    val name = stringResource(label)
    FieldBox(
        icon = icon,
        on = on,
        corner = FIELD_CORNER,
        modifier = Modifier
            .clip(RoundedCornerShape(FIELD_CORNER))
            .clickable(enabled = enabled, role = Role.DropdownList, onClick = onClick)
            .semantics {
                contentDescription = name
                stateDescription = value
            }
            .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA),
    ) {
        Text(
            text = value,
            color = if (on) c.primaryText else c.secondaryText,
            fontSize = FIELD_TEXT,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Filled.ArrowDropDown, null, Modifier.padding(horizontal = 8.dp).size(20.dp), c.secondaryText)
    }
}

/** Any vault, each of [state]'s vaults, or Not in a vault. */
@Composable
private fun VaultSelector(rows: FilterRows, state: FilePanelState) {
    val c = mdColors()
    val picked = rows.filter.vault
    val any = stringResource(R.string.filter_any_vault)
    val none = stringResource(R.string.filter_no_vault)
    val choices = buildList<Pair<VaultFilter, String>> {
        add(VaultFilter.Any to any)
        for (vault in state.folderRows) {
            val name = listOfNotNull(vault.name, vault.suffix).joinToString(" · ")
            add(VaultFilter.In(vault.treeUri.toString()) to name)
        }
        add(VaultFilter.NotInVault to none)
    }
    var open by remember { mutableStateOf(false) }
    Box {
        Selector(
            icon = Icons.Outlined.Folder,
            label = R.string.filter_vault,
            value = choices.firstOrNull { it.first == picked }?.second ?: any,
            on = picked != VaultFilter.Any,
            enabled = FilterControl.VAULT in rows.controls,
        ) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.secondarySurface) {
            choices.forEach { (choice, name) ->
                DropdownMenuItem(
                    text = { Text(name, color = if (choice == picked) c.accentText() else c.primaryText) },
                    onClick = {
                        open = false
                        rows.change { it.copy(vault = choice) }
                    },
                    modifier = Modifier.semantics { selected = choice == picked },
                )
            }
        }
    }
}

/** The most of the screen's height the open list takes. */
private const val MAX_SHARE = 0.45f
private const val LABEL_MAX_SCALE = 1.2f
private val LABEL_WIDTH = 104.dp
private val SHEET_CORNER = 16.dp
internal val FIELD_CORNER = 9.dp
