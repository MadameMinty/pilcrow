// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.pilcrowmd.R
import com.pilcrowmd.domain.folders.OpenFileLine
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.rendering.HeadingScalePlugin
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import com.pilcrowmd.ui.theme.PilcrowTypography
import com.pilcrowmd.ui.theme.PreviewLineHeightMultiplier
import com.pilcrowmd.ui.theme.hybridColors
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.viewmodel.DocumentId

private const val PAGE_MARGIN_DP = 20f
private const val TOP_PADDING_DP = 12f

/** Room under the last line, so the end of the text can be brought up from the bottom edge. */
private const val BOTTOM_PADDING_DP = 96f

/**
 * Hybrid mode's surface: a [HybridEditText] in the reading font at the reading size, under the open
 * file's caption and over the formatting bar (M-217). The instance is hoisted by the screen, like the
 * source editor's, so its undo history survives a switch to Read and back; the same rules keep its
 * text when the document is unchanged (issue #15 / M-340) and detach it before a re-attach.
 */
@Composable
@Suppress("LongParameterList") // One per thing the screen hands the surface, as MarkdownEditor.
fun HybridEditor(
    modifier: Modifier = Modifier,
    content: String,
    onContentChange: (String) -> Unit,
    editor: HybridEditText,
    fontScale: Float = 1.0f,
    fontSet: FontSet = FontSets.DEFAULT,
    themeMode: ThemeMode = ThemeMode.DARK,
    initialCursor: Int = 0,
    documentId: DocumentId? = null,
    onCursorChange: (Int) -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    undoRedo: UndoRedoState = UndoRedoState(canUndo = true, canRedo = true),
    formattingBarEnabled: Boolean = false,
    openFile: OpenFileLine? = null,
) {
    val context = LocalContext.current
    val c = mdColors()
    val look = remember(fontSet, themeMode, c) { hybridLook(context, c, themeMode, fontSet) }
    val currentOnContentChange by rememberUpdatedState(onContentChange)
    val currentOnCursorChange by rememberUpdatedState(onCursorChange)

    DisposableEffect(editor) {
        editor.onFileTextChanged = { currentOnContentChange(it) }
        editor.onCaretChanged = { currentOnCursorChange(it) }
        onDispose {
            editor.onFileTextChanged = null
            editor.onCaretChanged = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.primaryBackground)
            .imePadding(),
    ) {
        if (openFile != null) OpenFileCaption(openFile)
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                // Detach before attach, for the same reason MarkdownEditor does (a hoisted view outlives
                // its holder); one Hybrid surface is ever active, so this never steals from another.
                (editor.parent as? ViewGroup)?.removeView(editor)
                editor.look = look
                configure(editor, ctx, c, fontScale)
                val keepsText = documentId != null &&
                    editor.getTag(R.id.editor_document) == documentId &&
                    editor.holdsFileText(content)
                if (!keepsText) editor.setFileText(content)
                editor.setTag(R.id.editor_document, documentId)
                val caret = initialCursor.coerceIn(0, editor.length())
                if (!keepsText || editor.selectionStart != caret) editor.revealInMiddle(caret)
                // The box is as tall as its text and the ScrollView does the scrolling: a bounded
                // EditText scrolls by drag alone, with no fling, and a wrap-content one asks its
                // scroller for the caret the way every form does.
                ScrollView(ctx).apply {
                    isFillViewport = true
                    setBackgroundColor(c.primaryBackground.toArgb())
                    val params = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                    addView(editor, params)
                }
            },
            update = {
                editor.look = look
                editor.setBodySize(PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * fontScale)
                if (!editor.holdsFileText(content)) {
                    editor.setFileText(content)
                    val caret = initialCursor.coerceIn(0, editor.length())
                    editor.setSelection(caret)
                    onCursorChange(caret)
                }
            },
        )
        if (formattingBarEnabled) {
            FormattingBar(
                onAction = { action -> editor.applyFormat(action) },
                onUndo = onUndo,
                onRedo = onRedo,
                undoRedo = undoRedo,
            )
        }
    }
}

private fun configure(editor: HybridEditText, context: Context, c: PilcrowColorScheme, fontScale: Float) {
    val density = context.resources.displayMetrics.density
    editor.setBackgroundColor(c.primaryBackground.toArgb())
    editor.setTextColor(c.primaryText.toArgb())
    editor.highlightColor = c.searchHighlight.toArgb()
    editor.setBodySize(PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * fontScale)
    editor.setLineSpacing(0f, PreviewLineHeightMultiplier)
    editor.gravity = Gravity.TOP or Gravity.START
    editor.inputType = InputType.TYPE_CLASS_TEXT or
        InputType.TYPE_TEXT_FLAG_MULTI_LINE or
        InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    editor.isVerticalScrollBarEnabled = false
    editor.setPaddingRelative(
        (PAGE_MARGIN_DP * density).toInt(),
        (TOP_PADDING_DP * density).toInt(),
        (PAGE_MARGIN_DP * density).toInt(),
        (BOTTOM_PADDING_DP * density).toInt(),
    )
    editor.setHint(R.string.editor_accessibility_name)
    editor.setHintTextColor(c.secondaryText.toArgb())
}

/** The typefaces and colours Hybrid draws with, from the reader's font set and the active scheme. */
internal fun hybridLook(context: Context, c: PilcrowColorScheme, themeMode: ThemeMode, fontSet: FontSet): HybridLook {
    fun font(res: Int, fallback: Typeface): Typeface = ResourcesCompat.getFont(context, res) ?: fallback
    val reading = font(fontSet.readingRegular, Typeface.SERIF)
    return HybridLook(
        colors = hybridColors(c, themeMode),
        textColor = c.primaryText.toArgb(),
        codeTextColor = c.editorText.toArgb(),
        inlineCodeBackground = c.inlineCodeBg.toArgb(),
        codeBlockBackground = c.codeBlockBg.toArgb(),
        reading = reading,
        readingBold = font(fontSet.readingBold, Typeface.create(reading, Typeface.BOLD)),
        mono = font(fontSet.monoRegular, Typeface.MONOSPACE),
        headingScale = HeadingScalePlugin.HEADING_SIZE_MULTIPLIERS,
    )
}

/** Follows [editor]'s history, so Undo and Redo can be greyed out while there is no step (GitHub #19). */
@Composable
fun rememberHybridUndoRedoState(editor: HybridEditText): State<UndoRedoState> {
    val state = remember(editor) { mutableStateOf(UndoRedoState(editor.canUndo, editor.canRedo)) }
    DisposableEffect(editor) {
        editor.onHistoryChanged = { state.value = UndoRedoState(editor.canUndo, editor.canRedo) }
        onDispose { editor.onHistoryChanged = null }
    }
    return state
}
