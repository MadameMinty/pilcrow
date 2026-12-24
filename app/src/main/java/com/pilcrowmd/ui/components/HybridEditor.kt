// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.pilcrowmd.R
import com.pilcrowmd.domain.editor.DocumentHistory
import com.pilcrowmd.domain.folders.OpenFileLine
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.rendering.HeadingScalePlugin
import com.pilcrowmd.rendering.ProseBlockEntry
import com.pilcrowmd.ui.theme.FontSet
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.PilcrowColorScheme
import com.pilcrowmd.ui.theme.PilcrowTypography
import com.pilcrowmd.ui.theme.PreviewLineHeightMultiplier
import com.pilcrowmd.ui.theme.codeFontFeatures
import com.pilcrowmd.ui.theme.hybridColors
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.viewmodel.DocumentId
import com.pilcrowmd.viewmodel.ReadingReporter
import kotlin.math.roundToInt

private const val PAGE_MARGIN_DP = 20f

// Any size will do: the face's metrics are read per px of it.
private const val METRICS_PROBE_PX = 100f

// Markwon's heading rule: the text colour at 75 of 255.
private const val HEADING_RULE_ALPHA = 75f / 255f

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
    // GitHub #53: false draws code as typed. The caller passes what the font set allows (drawsCodeLigatures).
    codeLigatures: Boolean = true,
    themeMode: ThemeMode = ThemeMode.DARK,
    initialCursor: Int = 0,
    documentId: DocumentId? = null,
    // The document's undo history, shared with Edit mode. Null (tests, previews): the box's own.
    history: DocumentHistory? = null,
    onCursorChange: (Int) -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    undoRedo: UndoRedoState = UndoRedoState(canUndo = true, canRedo = true),
    formattingBarEnabled: Boolean = false,
    openFile: OpenFileLine? = null,
    // A pinch ended on a new Reading text size (as the reader's pinch does).
    onFontScaleChange: (Float) -> Unit = {},
    // F51: a paragraph's first line indented, as in Read mode.
    indentFirstLine: Boolean = false,
    // S8-A159: the reader's text column on a tablet, in dp; null for the full width.
    maxTextWidthDp: Int? = null,
    // F66: told what the box shows and that the user scrolled it.
    reading: ReadingReporter? = null,
) {
    val context = LocalContext.current
    val c = mdColors()
    val look = remember(fontSet, codeLigatures, themeMode, c, indentFirstLine) {
        hybridLook(context, c, themeMode, fontSet, indentFirstLine, codeLigatures)
    }
    val currentOnContentChange by rememberUpdatedState(onContentChange)
    val currentOnCursorChange by rememberUpdatedState(onCursorChange)
    val currentOnFontScaleChange by rememberUpdatedState(onFontScaleChange)
    val currentReading by rememberUpdatedState(reading)

    DisposableEffect(editor, history) {
        editor.onFileTextChanged = {
            history?.edited(it)
            currentOnContentChange(it)
        }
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
                configureHybridBox(editor, ctx, c, fontScale)
                if (history != null) {
                    editor.history = history.steps
                    history.show(documentId, content)
                }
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
                val shownScale = fontScale
                HybridScroller(ctx, editor).apply {
                    pageMarginPx = (PAGE_MARGIN_DP * ctx.resources.displayMetrics.density).toInt()
                    textWidthPx = maxTextWidthDp?.let { (it * ctx.resources.displayMetrics.density).roundToInt() }
                    this.fontScale = shownScale
                    this.onFontScaleChange = { currentOnFontScaleChange(it) }
                    setBackgroundColor(c.primaryBackground.toArgb())
                    setThumbColors(c.secondaryText.toArgb(), pressed = c.primaryText.toArgb())
                    val params = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                    addView(editor, params)
                    HybridWatch(this, editor) { currentReading }.start()
                }
            },
            update = {
                editor.look = look
                editor.setBodySize(PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * fontScale)
                (it as? HybridScroller)?.apply {
                    showScale(fontScale)
                    textWidthPx = maxTextWidthDp?.let { dp -> (dp * resources.displayMetrics.density).roundToInt() }
                }
                if (!editor.holdsFileText(content)) {
                    history?.show(documentId, content)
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

/** Sets the box up for the screen: its colors, the body size at [fontScale], its input type and its paddings. */
internal fun configureHybridBox(editor: HybridEditText, context: Context, c: PilcrowColorScheme, fontScale: Float) {
    val density = context.resources.displayMetrics.density
    editor.setBackgroundColor(c.primaryBackground.toArgb())
    editor.setTextColor(c.primaryText.toArgb())
    editor.highlightColor = c.searchHighlight.toArgb()
    editor.setBodySize(PilcrowTypography.PROSE_BODY_FONT_SIZE_SP * fontScale)
    editor.gravity = Gravity.TOP or Gravity.START
    editor.inputType = InputType.TYPE_CLASS_TEXT or
        InputType.TYPE_TEXT_FLAG_MULTI_LINE or
        InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    editor.isVerticalScrollBarEnabled = false
    editor.setPaddingRelative(
        (PAGE_MARGIN_DP * density).toInt(),
        hybridTopPaddingPx(density),
        (PAGE_MARGIN_DP * density).toInt(),
        (BOTTOM_PADDING_DP * density).toInt(),
    )
    editor.setHint(R.string.editor_accessibility_name)
    editor.setHintTextColor(c.secondaryText.toArgb())
}

/**
 * The box's top padding in px: a paragraph's in the reader. Under the open file's line the reader's
 * first block starts with its own padding, then the font's room above the first line. The box's first
 * line has that room too, and a heading's first line adds the rest of a heading's padding
 * ([HybridSpacing.headingTopPx]), so the first baseline is as far below the line as in the reader.
 * Above a first list item, quote or rule the box adds the rest of their padding itself
 * ([HybridSpacing.blankLineNeighborPx]).
 */
internal fun hybridTopPaddingPx(density: Float): Int = (ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP * density).toInt()

/** The typefaces and colours Hybrid draws with, from the reader's font set and the active scheme. */
@Suppress("LongParameterList") // One per setting the look follows.
internal fun hybridLook(
    context: Context,
    c: PilcrowColorScheme,
    themeMode: ThemeMode,
    fontSet: FontSet,
    indentFirstLine: Boolean = false,
    codeLigatures: Boolean = true,
): HybridLook {
    val reading = fontSet.readingTypeface(context) ?: Typeface.SERIF
    val density = context.resources.displayMetrics.density
    // The reading face's own line height and bottom, per px of text size.
    val metrics = Paint().apply {
        typeface = reading
        textSize = METRICS_PROBE_PX
    }.fontMetrics
    val naturalLine = (metrics.descent - metrics.ascent) / METRICS_PROBE_PX
    // What the reader puts between blocks: a paragraph's padding either side of the gap, and a heading's own.
    val paragraphGap = 2 * ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP
    val spacing = HybridSpacing(
        multiplier = PreviewLineHeightMultiplier,
        headingPitch = if (naturalLine > 0f) PilcrowTypography.HEADING_LINE_HEIGHT / naturalLine else 1f,
        headingTopPx = (
            (ProseBlockEntry.HEADING_TOP_PADDING_DP - ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP) *
                density
            ).roundToInt(),
        headingBottomPx = (
            (ProseBlockEntry.HEADING_BOTTOM_PADDING_DP - ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP) *
                density
            ).roundToInt(),
        blankLinePx = (paragraphGap * density).roundToInt(),
        // As the reader rounds each padding: down to a whole px.
        blankLineNeighborPx = (ProseBlockEntry.PROSE_VERTICAL_PADDING_DP * density).toInt() -
            (ProseBlockEntry.PARAGRAPH_VERTICAL_PADDING_DP * density).toInt(),
        ruleColor = c.primaryText.copy(alpha = HEADING_RULE_ALPHA).toArgb(),
        rulePx = density.roundToInt().coerceAtLeast(1),
        ruleBelowBaseline = metrics.bottom / METRICS_PROBE_PX,
    )
    return HybridLook(
        colors = hybridColors(c, themeMode),
        textColor = c.primaryText.toArgb(),
        codeTextColor = c.editorText.toArgb(),
        inlineCodeBackground = c.inlineCodeBg.toArgb(),
        codeBlockBackground = c.codeBlockBg.toArgb(),
        reading = reading,
        mono = fontSet.monoTypeface(context) ?: Typeface.MONOSPACE,
        monoFeatures = codeFontFeatures(codeLigatures, fontSet.codeSlashedZero),
        headingScale = HeadingScalePlugin.HEADING_SIZE_MULTIPLIERS,
        spacing = spacing,
        indentFirstLine = indentFirstLine,
    )
}
