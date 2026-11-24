// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.viewmodel.AnnotationsViewModel
import com.pilcrowmd.viewmodel.MarkdownViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A selection waiting for its note: the annotation dialog is open for it. */
private data class NewAnnotation(val range: ReaderSelectionRange, val quote: String)

/**
 * The screen's side of annotations: what the reader is given and tells, and the dialog a note is
 * typed in. Made by [rememberAnnotationsUi]; null there means the feature is off (tests).
 */
@Stable
class AnnotationsUi internal constructor(
    private val annotations: AnnotationsViewModel,
    private val viewModel: MarkdownViewModel,
    private val scope: CoroutineScope,
) {
    private var adding by mutableStateOf<NewAnnotation?>(null)
    internal var editingId by mutableStateOf<String?>(null)

    /** Annotate in the reader's selection menu. */
    fun onAnnotate(range: ReaderSelectionRange, quote: String) {
        adding = NewAnnotation(range, quote)
    }

    /** A tap on an annotated stretch, or Edit on a row of the list. */
    fun onEdit(id: String) {
        editingId = id
    }

    fun onPlaced(uri: Uri?, places: Map<String, ReaderSelectionRange?>) = annotations.onPlaced(uri, places)

    @Composable
    internal fun Dialogs(list: List<Annotation>) {
        adding?.let { new ->
            AnnotationDialog(
                title = stringResource(R.string.annotation_dialog_new_title),
                quote = new.quote,
                note = "",
                onSave = { note ->
                    adding = null
                    scope.launch {
                        val place = viewModel.annotationPlace(new.range.start, new.range.end.block)
                        annotations.add(new.range, new.quote, note, place)
                    }
                },
                onDismiss = { adding = null },
            )
        }
        list.firstOrNull { it.id == editingId }?.let { editing ->
            AnnotationDialog(
                title = stringResource(R.string.annotation_dialog_edit_title),
                quote = editing.quote,
                note = editing.note,
                onSave = { note ->
                    editingId = null
                    annotations.setNote(editing.id, note)
                },
                onDismiss = { editingId = null },
                onDelete = {
                    editingId = null
                    annotations.delete(editing.id)
                },
            )
        }
    }
}

/** Tells [annotations] which document is shown, and gives the screen its [AnnotationsUi]. */
@Composable
internal fun rememberAnnotationsUi(
    annotations: AnnotationsViewModel?,
    viewModel: MarkdownViewModel,
    documentUri: Uri?,
    displayName: String,
): AnnotationsUi? {
    val scope = rememberCoroutineScope()
    LaunchedEffect(annotations, documentUri, displayName) { annotations?.onDocumentShown(documentUri, displayName) }
    return remember(annotations, viewModel) { annotations?.let { AnnotationsUi(it, viewModel, scope) } }
}

/** The open document's annotations as the reader needs them; empty with the feature off. */
@Composable
internal fun annotationsOf(annotations: AnnotationsViewModel?): List<Annotation> =
    annotations?.current?.collectAsStateWithLifecycle()?.value?.annotations.orEmpty()

/** The note of one annotation, under the text it is about. [onDelete] null: a new one, with nothing to delete. */
@Suppress("LongParameterList") // the text shown and one callback per button
@Composable
private fun AnnotationDialog(
    title: String,
    quote: String,
    note: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val c = mdColors()
    var text by rememberSaveable(quote, note) { mutableStateOf(note) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.secondarySurface,
        titleContentColor = c.primaryText,
        textContentColor = c.secondaryText,
        title = { Text(title) },
        text = {
            Column {
                if (quote.isNotBlank()) {
                    Text(quote, maxLines = QUOTE_LINES, overflow = TextOverflow.Ellipsis, fontStyle = FontStyle.Italic)
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.annotation_note_label)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 240.dp).focusRequester(focus),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.primaryText,
                        unfocusedTextColor = c.primaryText,
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.toolbarBorder,
                        focusedLabelColor = c.accent,
                        unfocusedLabelColor = c.secondaryText,
                        cursorColor = c.accent,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text(stringResource(R.string.main_action_save), color = c.primaryText)
            }
        },
        dismissButton = {
            if (onDelete != null) {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.annotation_delete), color = c.primaryText)
                }
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.main_dialog_reload_cancel), color = c.secondaryText)
            }
        },
    )
}

private const val QUOTE_LINES = 4
