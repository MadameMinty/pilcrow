// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.repository.AnnotationShares
import com.pilcrowmd.repository.LocalAnnotationExporter
import com.pilcrowmd.ui.components.AnnotationsDrawerActions
import com.pilcrowmd.ui.components.AnnotationsSettings
import com.pilcrowmd.ui.components.AnnotationsTab
import com.pilcrowmd.ui.components.KeptAnnotationsActions
import com.pilcrowmd.ui.components.launchPicker
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.viewmodel.AnnotationsViewModel
import com.pilcrowmd.viewmodel.MarkdownViewModel
import com.pilcrowmd.viewmodel.PendingAnnotationSave
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** A selection waiting for its note: the annotation dialog is open for it. */
private data class NewAnnotation(val range: ReaderSelectionRange, val quote: String)

/** What a Close waits for while the annotations prompt is up: [close] carries on with closing. */
private class ClosePrompt(val count: Int, val close: () -> Unit)

/**
 * The screen side of annotations: what the reader is given and tells, the dialog a note is typed
 * in, the drawer actions, and exporting (from the drawer, on Close, and from Settings). Made by
 * [rememberAnnotationsUi]; null there means the feature is off (tests).
 */
@Stable
@Suppress("TooManyFunctions") // One per thing the reader, the drawer, Close and Settings ask for.
class AnnotationsUi internal constructor(
    private val annotations: AnnotationsViewModel,
    private val viewModel: MarkdownViewModel,
    private val scope: CoroutineScope,
    private val context: Context,
    /** False when no picker opened. */
    private val launchSave: (mimeType: String, name: String) -> Boolean,
) {
    private var adding by mutableStateOf<NewAnnotation?>(null)
    private var editingId by mutableStateOf<String?>(null)
    private var closePrompt by mutableStateOf<ClosePrompt?>(null)

    // What to do once a save started from the Close prompt is written; dropped if the picker is left.
    private var afterSave: (() -> Unit)? = null

    /** Annotate in the selection menu of the reader. */
    fun onAnnotate(range: ReaderSelectionRange, quote: String) {
        adding = NewAnnotation(range, quote)
    }

    /** A tap on an annotated stretch, or Edit on a row of the list. */
    fun onEdit(id: String) {
        editingId = id
    }

    fun onPlaced(uri: Uri?, places: Map<String, ReaderSelectionRange?>) = annotations.onPlaced(uri, places)

    /** The drawer actions; [jumpTo] shows the text of an annotation and closes the drawer. */
    fun drawerActions(jumpTo: (Annotation) -> Unit) = AnnotationsDrawerActions(
        onSelected = { if (it.id in annotations.unanchored.value) onEdit(it.id) else jumpTo(it) },
        onEdit = ::onEdit,
        onDelete = { annotations.delete(it) },
        onSave = { saveOpen() },
        onShare = { shareOpen() },
    )

    // ---- export ---------------------------------------------------------------------------------

    /** The open document, its annotations given their lines and headings from the text as it is now. */
    private suspend fun openDocumentRefreshed(): List<String> {
        annotations.refreshPlaces(viewModel::annotationPlace)
        return listOfNotNull(annotations.current.value?.uri)
    }

    private fun saveOpen() {
        scope.launch { save(openDocumentRefreshed()) }
    }

    private fun shareOpen() {
        scope.launch { share(openDocumentRefreshed()) }
    }

    /** Save from Settings: the annotations of [uris], one file or a zip of several. */
    fun saveStored(uris: List<String>) {
        scope.launch { save(uris) }
    }

    fun shareStored(uris: List<String>) {
        scope.launch { share(uris) }
    }

    fun discard(uris: List<String>) = annotations.discard(uris)

    /** Opens the system picker for where to save; [onSavePicked] writes the file. */
    private suspend fun save(uris: List<String>) {
        val documents = annotations.documents(uris)
        val at = LocalDateTime.now()
        val name = annotations.suggestedName(documents, annotations.filePattern.value, at)
        val mimeType = annotations.mimeType(documents)
        if (documents.isEmpty() || name == null || mimeType == null) return
        annotations.pendingSave = PendingAnnotationSave(documents.map { it.uri }, at)
        if (!launchSave(mimeType, name)) onSavePicked(null)
    }

    internal fun onSavePicked(target: Uri?) {
        val pending = annotations.pendingSave
        annotations.pendingSave = null
        val then = afterSave
        afterSave = null
        if (target == null || pending == null) return
        scope.launch {
            val saved = annotations.save(target, pending.uris, annotations.filePattern.value, pending.at)
            when {
                saved == null -> toast(R.string.annotations_export_failed)
                // One file, and the provider does not tell where it or its source is.
                !saved.relativeLinks && pending.uris.size == 1 -> toast(R.string.annotations_links_by_name)
            }
            if (saved != null) then?.invoke()
        }
    }

    private suspend fun share(uris: List<String>) {
        val share = annotations.share(uris, annotations.filePattern.value, LocalDateTime.now())
        if (share == null) {
            if (uris.isNotEmpty()) toast(R.string.annotations_export_failed)
            return
        }
        try {
            context.startActivity(AnnotationShares.chooser(context, share.file, share.token))
        } catch (ignored: ActivityNotFoundException) {
            toast(R.string.annotations_export_failed)
        }
    }

    private fun toast(@StringRes message: Int) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    // ---- close ----------------------------------------------------------------------------------

    /**
     * Close was asked for. With annotations on the document the prompt comes first and [close] runs
     * after the choice made there; with none, [close] runs now.
     */
    fun closeAsking(close: () -> Unit) {
        val count = annotations.current.value?.annotations?.size ?: 0
        if (count == 0) close() else closePrompt = ClosePrompt(count, close)
    }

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
        closePrompt?.let { prompt -> CloseDialog(prompt) }
    }

    /** The Annotations section of Settings. */
    @Composable
    internal fun Settings() {
        AnnotationsSettings(
            filePattern = annotations.filePattern.collectAsStateWithLifecycle().value,
            onFilePatternChanged = annotations::setFilePattern,
        )
    }

    /**
     * The file panel's Annotations tab: every document with kept annotations. [onOpen] opens one;
     * [onPickAgain] asks for the file of one the app can no longer open.
     */
    @Composable
    internal fun Tab(modifier: Modifier, onOpen: (String) -> Unit, onPickAgain: (String) -> Unit) {
        val documents = annotations.all.collectAsStateWithLifecycle().value
        val withoutAccess = remember(documents) {
            documents.map { it.uri }.filterNot { viewModel.hasAccess(Uri.parse(it)) }.toSet()
        }
        AnnotationsTab(
            documents = documents,
            modifier = modifier,
            withoutAccess = withoutAccess,
            actions = KeptAnnotationsActions(
                onOpen = onOpen,
                onPickAgain = onPickAgain,
                onSave = ::saveStored,
                onShare = ::shareStored,
                onDiscard = ::discard,
            ),
        )
    }

    /** The file picked for the document [from] is [to]: its annotations go with it. */
    fun movedTo(from: String, to: Uri) = annotations.moveTo(from, to.toString())

    @Composable
    private fun CloseDialog(prompt: ClosePrompt) {
        AnnotationsCloseDialog(
            count = prompt.count,
            choices = AnnotationsCloseChoices(
                onSave = {
                    closePrompt = null
                    afterSave = prompt.close
                    saveOpen()
                },
                onShare = {
                    closePrompt = null
                    scope.launch {
                        share(openDocumentRefreshed())
                        prompt.close()
                    }
                },
                onKeep = {
                    closePrompt = null
                    prompt.close()
                },
                onDiscard = {
                    closePrompt = null
                    annotations.discard(listOfNotNull(annotations.current.value?.uri))
                    prompt.close()
                },
            ),
            onDismiss = { closePrompt = null },
        )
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
    val context = LocalContext.current
    LaunchedEffect(annotations, documentUri, displayName) { annotations?.onDocumentShown(documentUri, displayName) }
    // What an Undo would bring back stays openable while it is offered.
    val cleared = annotations?.cleared?.collectAsStateWithLifecycle()?.value.orEmpty()
    LaunchedEffect(cleared) { viewModel.setClearedAnnotations(cleared.mapTo(HashSet()) { Uri.parse(it.uri) }) }
    // The text changed (an edit, a reload): once the reader has placed the annotations in it, their
    // lines and headings are worked out again, so what is kept on Close is right without a wait there.
    val shownText = viewModel.readerModel.collectAsStateWithLifecycle().value?.content
    val starts = annotations?.current?.collectAsStateWithLifecycle()?.value?.annotations.orEmpty().map { it.start }
    LaunchedEffect(annotations, documentUri, shownText, starts) {
        if (annotations != null && shownText != null && starts.isNotEmpty()) {
            delay(PLACES_REFRESH_DELAY_MILLIS)
            annotations.refreshPlaces(viewModel::annotationPlace)
        }
    }
    val holder = remember { mutableStateOf<AnnotationsUi?>(null) }
    // One picker per file type: the type is part of the contract. Both open where the document is.
    val saveMarkdown = rememberLauncherForActivityResult(
        remember(viewModel) { CreateDocumentFrom(LocalAnnotationExporter.MARKDOWN_MIME, viewModel::pickerStartUri) },
    ) { holder.value?.onSavePicked(it) }
    val saveZip = rememberLauncherForActivityResult(
        remember(viewModel) { CreateDocumentFrom(LocalAnnotationExporter.ZIP_MIME, viewModel::pickerStartUri) },
    ) { holder.value?.onSavePicked(it) }
    val ui = remember(annotations, viewModel, context) {
        annotations?.let {
            AnnotationsUi(it, viewModel, scope, context) { mimeType, name ->
                val picker = if (mimeType == LocalAnnotationExporter.ZIP_MIME) saveZip else saveMarkdown
                picker.launchPicker(context, name)
            }
        }
    }
    holder.value = ui
    return ui
}

/** The open document's annotations as the reader needs them; empty with the feature off. */
@Composable
internal fun annotationsOf(annotations: AnnotationsViewModel?): List<Annotation> =
    annotations?.current?.collectAsStateWithLifecycle()?.value?.annotations.orEmpty()

/**
 * "Annotations cleared · Undo", at the bottom of the window for a few seconds after an export or a
 * discard cleared some, from the reader or from Settings.
 */
@Composable
internal fun AnnotationsClearedNotice(annotations: AnnotationsViewModel?) {
    val cleared = annotations?.cleared?.collectAsStateWithLifecycle()?.value.orEmpty()
    if (annotations == null || cleared.isEmpty()) return
    LaunchedEffect(cleared) {
        delay(CLEARED_NOTICE_MILLIS)
        annotations.dismissCleared()
    }
    val c = mdColors()
    Popup(alignment = Alignment.BottomCenter) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(16.dp)
                .background(c.secondarySurface, RoundedCornerShape(8.dp))
                .border(1.dp, c.toolbarBorder, RoundedCornerShape(8.dp))
                .padding(start = 16.dp, end = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.annotations_cleared), color = c.primaryText)
            TextButton(onClick = { annotations.undoClear() }) {
                Text(stringResource(R.string.annotations_undo), color = c.accent)
            }
        }
    }
}

/** The four ways out of the Close prompt. */
private class AnnotationsCloseChoices(
    val onSave: () -> Unit,
    val onShare: () -> Unit,
    val onKeep: () -> Unit,
    val onDiscard: () -> Unit,
)

/** Close with annotations on the document: save or share them as a file, keep them, or discard them. */
@Composable
private fun AnnotationsCloseDialog(count: Int, choices: AnnotationsCloseChoices, onDismiss: () -> Unit) {
    val c = mdColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.secondarySurface,
        titleContentColor = c.primaryText,
        textContentColor = c.secondaryText,
        title = { Text(stringResource(R.string.annotations_title)) },
        text = {
            Column {
                Text(stringResource(R.string.annotations_close_text, count))
                Spacer(Modifier.height(8.dp))
                val actions = listOf(
                    R.string.main_action_save to choices.onSave,
                    R.string.annotations_share_button to choices.onShare,
                    R.string.main_action_discard to choices.onDiscard,
                )
                for ((label, action) in actions) {
                    TextButton(onClick = action, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(label), color = c.primaryText, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = choices.onKeep) {
                Text(stringResource(R.string.annotations_keep), color = c.accent)
            }
        },
    )
}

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
private const val CLEARED_NOTICE_MILLIS = 8_000L
private const val PLACES_REFRESH_DELAY_MILLIS = 500L
