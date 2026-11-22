// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.DocumentStatistics
import com.pilcrowmd.domain.model.RenderMode
import com.pilcrowmd.ui.theme.mdColors
import kotlinx.coroutines.delay
import java.text.NumberFormat

/**
 * [StatisticsDialog] for what [count] counts off Main, counted again when [text] or [renderMode] change.
 * Leaving the dialog cancels a count still running.
 */
@Composable
internal fun CountedStatisticsDialog(
    text: String?,
    renderMode: RenderMode,
    count: suspend () -> DocumentStatistics?,
    onDismiss: () -> Unit,
) {
    val state by produceState<StatisticsState>(StatisticsState.Counting, text, renderMode) {
        value = count()?.let { StatisticsState.Counted(it) } ?: StatisticsState.OutOfMemory
    }
    StatisticsDialog(state, onDismiss)
}

/**
 * The open document's statistics, built like [PdfColorsDialog]. Each row is one TalkBack item, read
 * as "Words, 1,234". Numbers are grouped as the app's language groups them. A count that takes longer
 * than a few frames shows a progress row until it is done, and TalkBack then reads the result as it comes.
 */
@Composable
internal fun StatisticsDialog(state: StatisticsState, onDismiss: () -> Unit) {
    val c = mdColors()
    var showedProgress by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.secondarySurface,
        titleContentColor = c.primaryText,
        textContentColor = c.secondaryText,
        title = { Text(stringResource(R.string.toolbar_statistics)) },
        text = {
            val announced = if (showedProgress) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
            Box(announced) {
                when (state) {
                    StatisticsState.Counting -> CountingRow(onShown = { showedProgress = true })
                    is StatisticsState.Counted -> StatisticsRows(state.statistics)
                    StatisticsState.OutOfMemory -> Text(stringResource(R.string.statistics_out_of_memory))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.main_action_close), color = c.primaryText)
            }
        },
    )
}

/** A progress row after [PROGRESS_DELAY_MS], one TalkBack item; [onShown] when it appears. */
@Composable
private fun CountingRow(onShown: () -> Unit) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(PROGRESS_DELAY_MS)
        slow = true
        onShown()
    }
    if (!slow) return
    val counting = stringResource(R.string.statistics_counting)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clearAndSetSemantics {
                text = AnnotatedString(counting)
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = mdColors().accent, strokeWidth = 2.dp)
        Text(counting)
    }
}

@Composable
private fun StatisticsRows(statistics: DocumentStatistics) {
    val locale = LocalConfiguration.current.locales[0]
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    fun number(value: Int) = numbers.format(value)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        StatisticsRow(stringResource(R.string.statistics_words), number(statistics.words))
        StatisticsRow(stringResource(R.string.statistics_characters), number(statistics.characters))
        StatisticsRow(
            stringResource(R.string.statistics_characters_without_spaces),
            number(statistics.charactersWithoutSpaces),
        )
        StatisticsRow(stringResource(R.string.statistics_paragraphs), number(statistics.paragraphs))
        StatisticsRow(stringResource(R.string.statistics_lines), number(statistics.lines))
        statistics.headings?.let { StatisticsRow(stringResource(R.string.statistics_headings), number(it)) }
        StatisticsRow(
            label = stringResource(R.string.statistics_reading_time),
            value = readingTime(statistics.readingMinutes, ::number, spoken = false),
            spoken = readingTime(statistics.readingMinutes, ::number, spoken = true),
        )
        // Headings are null when the text was counted as plain text, Markdown syntax and formulas included.
        Text(
            text = if (statistics.headings == null) {
                stringResource(R.string.statistics_footnote_plain, DocumentStatistics.WORDS_PER_MINUTE)
            } else {
                stringResource(
                    R.string.statistics_footnote,
                    DocumentStatistics.WORDS_PER_MINUTE,
                    DocumentStatistics.FORMULA_CHARACTERS_PER_WORD,
                )
            },
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** One label and its value, read by TalkBack as one item: the label, then [spoken]. */
@Composable
private fun StatisticsRow(label: String, value: String, spoken: String = value) {
    val c = mdColors()
    val description = stringResource(R.string.statistics_row_spoken, label, spoken)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = c.secondaryText, modifier = Modifier.weight(1f))
        Text(text = value, color = c.primaryText, textAlign = TextAlign.End)
    }
}

/** "< 1 min", "45 min" or "2 h 5 min"; in full words when [spoken], for TalkBack. */
@Composable
private fun readingTime(minutes: Int, number: (Int) -> String, spoken: Boolean): String {
    if (minutes == 0) {
        return stringResource(
            if (spoken) {
                R.string.statistics_reading_time_under_a_minute_long
            } else {
                R.string.statistics_reading_time_under_a_minute
            },
        )
    }
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    val minutesText = pluralStringResource(
        if (spoken) R.plurals.statistics_minutes_long else R.plurals.statistics_minutes_short,
        rest,
        number(rest),
    )
    if (hours == 0) return minutesText
    val hoursText = pluralStringResource(
        if (spoken) R.plurals.statistics_hours_long else R.plurals.statistics_hours_short,
        hours,
        number(hours),
    )
    return if (rest == 0) hoursText else stringResource(R.string.statistics_hours_and_minutes, hoursText, minutesText)
}

private const val MINUTES_PER_HOUR = 60

// About three frames: a count that is done by then shows its rows without a progress row first.
private const val PROGRESS_DELAY_MS = 50L
private val ROW_HEIGHT = 32.dp
