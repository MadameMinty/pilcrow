// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // the drawer, and the small class of its actions

package com.pilcrowmd.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.PilcrowSpacing
import com.pilcrowmd.ui.theme.mdColors

/** What the annotations drawer can do; [onSave] and [onShare] export the whole list. */
class AnnotationsDrawerActions(
    val onSelected: (Annotation) -> Unit = {},
    val onEdit: (String) -> Unit = {},
    val onDelete: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onShare: () -> Unit = {},
)

/**
 * Slide-in drawer listing the open document's annotations in document order, in the place of the
 * Contents drawer and as wide. A tap jumps to the annotated text; a long press offers Edit and
 * Delete. The title row holds the export controls. [unanchored]: annotations whose text is gone.
 */
@Suppress("LongParameterList") // A panel: what it lists, its actions, and two switches of its own.
@Composable
fun AnnotationsDrawer(
    modifier: Modifier = Modifier,
    annotations: List<Annotation> = emptyList(),
    unanchored: Set<String> = emptySet(),
    actions: AnnotationsDrawerActions = AnnotationsDrawerActions(),
    // As in HeadingsDrawer (M-307): a closed drawer's rows are no Tab stops.
    rowsFocusable: () -> Boolean = { true },
    // The one-time hint under Save and Share: exporting clears the annotations. Null: not shown.
    onExportHintDismissed: (() -> Unit)? = null,
) {
    val c = mdColors()
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(280.dp)
            .background(c.primaryBackground)
            .systemBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
            .padding(PilcrowSpacing.sm)
            .focusGroup(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = PilcrowSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.annotations_title),
                color = c.primaryText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val canExport = annotations.isNotEmpty()
            IconButton(
                onClick = actions.onSave,
                enabled = canExport,
                modifier = Modifier.size(42.dp).focusProperties { canFocus = rowsFocusable() },
            ) {
                Icon(
                    Icons.Outlined.Save,
                    contentDescription = stringResource(R.string.annotations_save),
                    tint = c.primaryText.copy(alpha = if (canExport) 1f else DISABLED_ACTION_ALPHA),
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(
                onClick = actions.onShare,
                enabled = canExport,
                modifier = Modifier.size(42.dp).focusProperties { canFocus = rowsFocusable() },
            ) {
                Icon(
                    Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.annotations_share),
                    tint = c.primaryText.copy(alpha = if (canExport) 1f else DISABLED_ACTION_ALPHA),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (onExportHintDismissed != null) {
            HintBubble(
                text = stringResource(R.string.hint_annotations_export),
                onDismiss = onExportHintDismissed,
                modifier = Modifier.fillMaxWidth().padding(bottom = PilcrowSpacing.sm),
                arrowAtEnd = true,
            )
        }
        if (annotations.isEmpty()) {
            Text(stringResource(R.string.annotations_empty), color = c.secondaryText, fontSize = 14.sp)
        }
        LazyColumn {
            itemsIndexed(annotations, key = { _, annotation -> annotation.id }) { index, annotation ->
                AnnotationRow(
                    number = index + 1,
                    annotation = annotation,
                    anchored = annotation.id !in unanchored,
                    actions = actions,
                    focusable = rowsFocusable,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnnotationRow(
    number: Int,
    annotation: Annotation,
    anchored: Boolean,
    actions: AnnotationsDrawerActions,
    focusable: () -> Boolean,
) {
    val c = mdColors()
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { canFocus = focusable() }
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.annotation_row_actions),
                    onLongClick = { menuOpen = true },
                    onClick = { actions.onSelected(annotation) },
                )
                .padding(horizontal = PilcrowSpacing.xs, vertical = PilcrowSpacing.sm),
        ) {
            val quote = annotation.quote.replace('\n', ' ').trim()
            Text(
                text = if (quote.isEmpty()) {
                    stringResource(R.string.annotation_row_number, number)
                } else {
                    stringResource(R.string.annotation_row_quote, number, quote)
                },
                color = c.secondaryText,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (annotation.note.isNotEmpty()) {
                Text(
                    text = annotation.note,
                    color = c.primaryText,
                    fontSize = 15.sp,
                    maxLines = NOTE_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!anchored) {
                Text(stringResource(R.string.annotation_unanchored), color = c.accent, fontSize = 12.sp)
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = c.secondarySurface,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.annotation_edit), color = c.primaryText) },
                onClick = {
                    menuOpen = false
                    actions.onEdit(annotation.id)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.annotation_delete), color = c.primaryText) },
                onClick = {
                    menuOpen = false
                    actions.onDelete(annotation.id)
                },
            )
        }
    }
}

private const val NOTE_LINES = 4
