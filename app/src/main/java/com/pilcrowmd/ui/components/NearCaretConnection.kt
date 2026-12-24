// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.os.Build
import android.text.Editable
import android.text.Selection
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.SurroundingText
import androidx.annotation.RequiresApi

/**
 * A text box's connection to the keyboard that never answers with more than [LIMIT] characters. The
 * platform's own answers with the whole text when asked for it, which some keyboards do after every
 * letter. An answer over about half a million characters is too large to send: it is lost, and the
 * keyboard stands still for two seconds waiting for it.
 */
internal class NearCaretConnection(base: InputConnection, private val text: () -> Editable?) :
    InputConnectionWrapper(base, false) {

    /** For a long text the part around the caret, which [ExtractedText.startOffset] places in the whole. */
    override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText? {
        val all = text()
        if (request == null || all == null || all.length <= LIMIT) return super.getExtractedText(request, flags)
        val from = Selection.getSelectionStart(all).coerceIn(0, all.length)
        val to = Selection.getSelectionEnd(all).coerceIn(0, all.length)
        var start = (minOf(from, to) - LIMIT / 2).coerceIn(0, all.length - LIMIT)
        var end = start + LIMIT
        if (all[start].isLowSurrogate()) start++
        if (end < all.length && all[end].isLowSurrogate()) end--
        return ExtractedText().apply {
            text = all.subSequence(start, end).toString()
            startOffset = start
            partialStartOffset = -1
            partialEndOffset = -1
            selectionStart = (from - start).coerceIn(0, end - start)
            selectionEnd = (to - start).coerceIn(0, end - start)
        }
    }

    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? =
        super.getTextBeforeCursor(n.coerceAtMost(LIMIT), flags)

    override fun getTextAfterCursor(n: Int, flags: Int): CharSequence? =
        super.getTextAfterCursor(n.coerceAtMost(LIMIT), flags)

    override fun getSelectedText(flags: Int): CharSequence? =
        if (selectsTooMuch()) null else super.getSelectedText(flags)

    @RequiresApi(Build.VERSION_CODES.S)
    override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText? =
        if (selectsTooMuch()) {
            null
        } else {
            super.getSurroundingText(beforeLength.coerceAtMost(LIMIT), afterLength.coerceAtMost(LIMIT), flags)
        }

    private fun selectsTooMuch(): Boolean {
        val all = text() ?: return false
        return kotlin.math.abs(Selection.getSelectionEnd(all) - Selection.getSelectionStart(all)) > LIMIT
    }

    companion object {
        /** As many as Edit mode's editor sends. */
        const val LIMIT = 32_768
    }
}
