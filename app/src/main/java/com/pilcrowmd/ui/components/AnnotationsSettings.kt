// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // the Settings section, and the small class of its actions

package com.pilcrowmd.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.AnnotationExport
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.ui.theme.mdColors
import java.time.LocalDateTime

/** What the Settings section does with kept annotations, each for the documents with the given URIs. */
class AnnotationsSettingsActions(
    val onSave: (List<String>) -> Unit = {},
    val onShare: (List<String>) -> Unit = {},
    val onDiscard: (List<String>) -> Unit = {},
)

/**
 * The Annotations section of Settings: the file name pattern for exports, and every document whose
 * annotations are still kept in the app, each to save, share or discard as a whole; with two or
 * more, all of them at once (as one zip).
 */
@Composable
fun AnnotationsSettings(
    documents: List<DocumentAnnotations>,
    filePattern: String,
    onFilePatternChanged: (String) -> Unit,
    actions: AnnotationsSettingsActions,
) {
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
    Spacer(Modifier.height(8.dp))
    SettingsCard {
        SettingsCardTitle(stringResource(R.string.settings_annotations_kept))
        if (documents.isEmpty()) {
            Text(stringResource(R.string.settings_annotations_none), color = c.secondaryText, fontSize = 12.sp)
        }
        if (documents.size > 1) {
            KeptRow(
                label = stringResource(R.string.settings_annotations_all),
                count = documents.sumOf { it.annotations.size },
                uris = documents.map { it.uri },
                actions = actions,
            )
        }
        for (document in documents) {
            KeptRow(document.name, document.annotations.size, listOf(document.uri), actions)
        }
    }
}

/** One document (or all of them): its name, how many annotations, and Save, Share, Discard. */
@Composable
private fun KeptRow(label: String, count: Int, uris: List<String>, actions: AnnotationsSettingsActions) {
    val c = mdColors()
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = c.primaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count.toString(), color = c.secondaryText, fontSize = 12.sp)
        }
        RowAction(Icons.Outlined.Save, stringResource(R.string.settings_annotations_save_of, label)) {
            actions.onSave(uris)
        }
        RowAction(Icons.Outlined.Share, stringResource(R.string.settings_annotations_share_of, label)) {
            actions.onShare(uris)
        }
        RowAction(Icons.Outlined.DeleteOutline, stringResource(R.string.settings_annotations_discard_of, label)) {
            actions.onDiscard(uris)
        }
    }
}

@Composable
private fun RowAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) {
        Icon(icon, contentDescription = description, tint = mdColors().primaryText, modifier = Modifier.size(22.dp))
    }
}

private const val EXAMPLE_SOURCE = "features.md"
private val EXAMPLE_TIME: LocalDateTime = LocalDateTime.of(2026, 11, 24, 14, 30, 5)
