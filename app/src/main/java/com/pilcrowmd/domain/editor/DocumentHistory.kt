// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.editor

/**
 * The open document's one undo history, shared by the editors that show it (Edit and Hybrid), so a
 * switch between them keeps every step. It starts over only for another document.
 *
 * An editor calls [show] before it takes a text, and [edited] with every text it reports.
 */
class DocumentHistory {
    val steps = TextHistory()

    private var document: Any? = null
    private var text: String? = null

    /**
     * An editor is about to show [content] of the document [documentId]. Another document starts the
     * history over. The same document with a text no editor reported was changed elsewhere (a task
     * box ticked in the reader): that change becomes a step, so the steps before it still fit.
     */
    fun show(documentId: Any?, content: String) {
        val known = text
        if (documentId == null || documentId != document || known == null) {
            steps.clear()
            document = documentId
        } else if (known != content) {
            steps.recordWhole(known, content)
        }
        text = content
    }

    /** An editor reported [content] after a change it recorded in [steps], or applied from them. */
    fun edited(content: String) {
        text = content
    }
}
