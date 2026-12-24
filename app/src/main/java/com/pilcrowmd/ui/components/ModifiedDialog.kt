// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("TooManyFunctions") // One small composable per part of the dialog.

package com.pilcrowmd.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.ModifiedRange
import com.pilcrowmd.domain.filter.ModifiedShortcut
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.accentText
import com.pilcrowmd.ui.theme.mdColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What the Modified row says of [range]: its shortcut's name if it is one [today], else its days. */
@Composable
internal fun modifiedText(range: ModifiedRange, today: LocalDate): String {
    val shortcut = ModifiedShortcut.of(range, today)
    val from = range.from?.let { shortDate(it) }
    val to = range.to?.let { shortDate(it) }
    return when {
        shortcut != null -> stringResource(shortcut.labelRes())
        from != null && to != null -> stringResource(R.string.filter_between, from, to)
        from != null -> stringResource(R.string.filter_since, from)
        to != null -> stringResource(R.string.filter_until, to)
        else -> stringResource(R.string.filter_any_time)
    }
}

/** F64: the dialog that picks a period. What is picked reaches [onChosen] with OK only. */
@Composable
internal fun ModifiedDialog(
    range: ModifiedRange,
    today: LocalDate,
    onChosen: (ModifiedRange) -> Unit,
    onDismiss: () -> Unit,
) {
    // Wider than the platform's dialogs: Material's calendar takes 360 dp.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(vertical = 16.dp).widthIn(max = DIALOG_WIDTH),
            shape = RoundedCornerShape(24.dp),
            color = mdColors().secondarySurface,
        ) {
            ModifiedForm(range, today, onDismiss) {
                onChosen(it)
                onDismiss()
            }
        }
    }
}

/**
 * The dialog's content: the shortcuts, the first and the last day, and under them the calendar for the
 * one of the two chosen. With no date in [range] it starts as Last 7 days. Days after [today] are off,
 * as are those past the other field. A day picked for one field moves on to the other.
 */
@Composable
internal fun ModifiedForm(
    range: ModifiedRange,
    today: LocalDate,
    onCancel: () -> Unit,
    onOk: (ModifiedRange) -> Unit,
) {
    val c = mdColors()
    var draft by rememberSaveable(stateSaver = RangeSaver) {
        mutableStateOf(range.takeIf { it.isOn } ?: ModifiedShortcut.LAST_7_DAYS.range(today))
    }
    var editsTo by rememberSaveable { mutableStateOf(range.from == null && range.to != null) }
    // Counts the changes made outside the calendar, each of which has it start over at the new day.
    var changes by remember { mutableIntStateOf(0) }
    Column(Modifier.padding(top = 20.dp, bottom = 12.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = stringResource(R.string.filter_modified),
                    color = c.primaryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 6.dp).semantics { heading() },
                )
                Shortcuts(ModifiedShortcut.of(draft, today)) {
                    draft = it.range(today)
                    editsTo = false
                    changes++
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField(
                        label = R.string.filter_from,
                        none = R.string.filter_no_start,
                        date = draft.from,
                        chosen = !editsTo,
                        onChoose = { editsTo = false },
                    ) {
                        draft = draft.copy(from = null)
                        changes++
                    }
                    DateField(
                        label = R.string.filter_to,
                        none = R.string.filter_no_end,
                        date = draft.to,
                        chosen = editsTo,
                        onChoose = { editsTo = true },
                    ) {
                        draft = draft.copy(to = null)
                        changes++
                    }
                }
            }
            key(editsTo, changes) {
                DayPicker(
                    day = if (editsTo) draft.to else draft.from,
                    month = draft.from.takeIf { editsTo },
                    days = if (editsTo) {
                        (draft.from ?: FIRST_DAY)..today
                    } else {
                        FIRST_DAY..minOf(
                            draft.to ?: today,
                            today,
                        )
                    },
                    today = today,
                ) {
                    draft = if (editsTo) draft.copy(to = it) else draft.copy(from = it)
                    editsTo = !editsTo
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.file_panel_cancel), color = c.secondaryText) }
            TextButton(onClick = { onOk(draft) }) { Text(stringResource(R.string.banner_ok), color = c.accentText()) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shortcuts(chosen: ModifiedShortcut?, onChoose: (ModifiedShortcut) -> Unit) {
    val c = mdColors()
    val shape = RoundedCornerShape(8.dp)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ModifiedShortcut.entries.forEach { shortcut ->
            val on = shortcut == chosen
            Box(
                modifier = Modifier
                    .selectable(selected = on, role = Role.RadioButton) { onChoose(shortcut) }
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(shortcut.labelRes()),
                    color = if (on) c.primaryText else c.secondaryText,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .background(if (on) c.accent.copy(alpha = SOFT_ACCENT) else c.secondarySurface, shape)
                        .border(1.dp, if (on) c.accent else c.border, shape)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** One of the two days, or that there is [none]. A tap has the calendar pick it, the X empties it. */
@Suppress("LongParameterList") // The field's parts, each a plain value.
@Composable
private fun RowScope.DateField(
    @StringRes label: Int,
    @StringRes none: Int,
    date: LocalDate?,
    chosen: Boolean,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = mdColors()
    val name = stringResource(label)
    val value = if (date == null) stringResource(none) else shortDate(date)
    val shape = RoundedCornerShape(FIELD_CORNER)
    Column(Modifier.weight(1f)) {
        Text(name, color = c.secondaryText, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(c.primaryBackground, shape)
                .border(1.dp, if (chosen) c.accent else c.border, shape)
                .selectable(selected = chosen, role = Role.Tab, onClick = onChoose)
                .semantics {
                    contentDescription = name
                    stateDescription = value
                }
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value,
                color = if (date == null) c.secondaryText else c.primaryText,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (date != null) {
                val remove = stringResource(R.string.filter_remove_date)
                ButtonName(remove) {
                    IconButton(onClick = onRemove, modifier = Modifier.width(40.dp)) {
                        Icon(Icons.Outlined.Close, remove, Modifier.size(16.dp), c.primaryText)
                    }
                }
            }
        }
    }
}

/**
 * Material's calendar at [day], or without one at the month of [month] or of the last of [days], the only
 * days to pick from. [onPick] is told of every tap on a day, the one already chosen included.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(
    day: LocalDate?,
    month: LocalDate?,
    days: ClosedRange<LocalDate>,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val pick by rememberUpdatedState(onPick)
    val state = remember {
        val calendar = DatePickerState(
            locale = locale,
            initialSelectedDateMillis = day?.utcMillis(),
            initialDisplayedMonthMillis = (day ?: month ?: days.endInclusive).utcMillis(),
            yearRange = FIRST_DAY.year..maxOf(today.year, day?.year ?: 0),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcDay(utcTimeMillis) in days
                override fun isSelectableYear(year: Int) = year in days.start.year..days.endInclusive.year
            },
        )
        object : DatePickerState by calendar {
            override var selectedDateMillis: Long?
                get() = calendar.selectedDateMillis
                set(value) {
                    calendar.selectedDateMillis = value
                    if (value != null) pick(utcDay(value))
                }
        }
    }
    DatePicker(state = state, title = null, headline = null, showModeToggle = false, colors = dayPickerColors())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun dayPickerColors(): DatePickerColors {
    val c = mdColors()
    val off = c.secondaryText.copy(alpha = DISABLED_ACTION_ALPHA)
    return DatePickerDefaults.colors(
        containerColor = c.secondarySurface,
        weekdayContentColor = c.secondaryText,
        subheadContentColor = c.primaryText,
        navigationContentColor = c.primaryText,
        yearContentColor = c.primaryText,
        disabledYearContentColor = off,
        currentYearContentColor = c.accentText(),
        selectedYearContentColor = c.onAccent,
        selectedYearContainerColor = c.accent,
        dayContentColor = c.primaryText,
        disabledDayContentColor = off,
        selectedDayContentColor = c.onAccent,
        selectedDayContainerColor = c.accent,
        todayContentColor = c.accentText(),
        todayDateBorderColor = c.accent,
        dividerColor = c.border,
    )
}

/** The calendar's days are midnights in UTC, whatever the phone's time zone. */
private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun utcDay(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun shortDate(date: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    return remember(date, locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)
    }
}

@StringRes
private fun ModifiedShortcut.labelRes(): Int = when (this) {
    ModifiedShortcut.TODAY -> R.string.filter_today
    ModifiedShortcut.LAST_7_DAYS -> R.string.filter_last_7_days
    ModifiedShortcut.LAST_30_DAYS -> R.string.filter_last_30_days
    ModifiedShortcut.THIS_YEAR -> R.string.filter_this_year
}

/** A period as its two days and its shortcut, each a text, empty for an open side or none. */
private val RangeSaver = Saver<ModifiedRange, List<String>>(
    save = { listOf(it.from?.toString().orEmpty(), it.to?.toString().orEmpty(), it.shortcut?.name.orEmpty()) },
    restore = { (from, to, shortcut) ->
        fun day(text: String) = text.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
        ModifiedRange(day(from), day(to), ModifiedShortcut.entries.firstOrNull { it.name == shortcut })
    },
)

private val FIRST_DAY: LocalDate = LocalDate.of(1970, 1, 1)
private val DIALOG_WIDTH = 360.dp
