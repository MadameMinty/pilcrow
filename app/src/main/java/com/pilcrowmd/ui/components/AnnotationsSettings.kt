// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // the Settings section, and the small class of its actions

package com.pilcrowmd.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.ui.theme.mdColors
import java.time.LocalDateTime

/**
 * The Annotations section of Settings: the file name pattern for exports. The kept annotations
 * themselves are on the file panel's Annotations tab ([AnnotationsTab]).
 */
@Composable
fun AnnotationsSettings(filePattern: String, onFilePatternChanged: (String) -> Unit) {
    val c = mdColors()
    SettingsSectionLabel(stringResource(R.string.settings_section_annotations))
    SettingsCard {
        SettingsCardTitle(stringResource(R.string.settings_annotations_file_name))
        Text(
            text = stringResource(
                R.string.settings_annotations_file_name_summary,
                AnnotationExport.NAME,
                AnnotationExport.DATETIME,
                AnnotationExport.EXTENSION,
            ),
            color = c.secondaryText,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        // Typed text is kept here, so clearing the field shows it empty while the default applies.
        var typed by rememberSaveable { mutableStateOf(filePattern) }
        OutlinedTextField(
            value = typed,
            onValueChange = {
                typed = it
                onFilePatternChanged(it)
            },
            singleLine = true,
            placeholder = { Text(AnnotationExport.DEFAULT_PATTERN, color = c.secondaryText) },
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = c.primaryText,
                unfocusedTextColor = c.primaryText,
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.toolbarBorder,
                cursorColor = c.accent,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = AnnotationExport.fileName(typed, EXAMPLE_SOURCE, EXAMPLE_TIME),
            color = c.secondaryText,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val EXAMPLE_SOURCE = "features.md"
private val EXAMPLE_TIME: LocalDateTime = LocalDateTime.of(2026, 11, 24, 14, 30, 5)
