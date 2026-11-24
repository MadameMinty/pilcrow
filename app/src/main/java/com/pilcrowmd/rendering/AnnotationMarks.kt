// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.rendering

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.recyclerview.widget.RecyclerView
import com.pilcrowmd.domain.markdown.ReaderSelectionRange
import com.pilcrowmd.domain.markdown.TextPoint

/**
 * The tint over each annotated stretch of the reader, and which annotation a tap lands on. Drawn by
 * the list, like the selection ([ReaderSelection]), whose geometry it borrows.
 */
class AnnotationMarks(private val list: RecyclerView, private val selection: ReaderSelection) :
    RecyclerView.ItemDecoration() {

    /** Annotation id to the range it is at; an annotation with no place is not in it. */
    var ranges: Map<String, ReaderSelectionRange> = emptyMap()
        set(value) {
            if (field == value) return
            field = value
            list.invalidate()
        }

    // Set on every recomposition of the reader: redrawing for an unchanged colour would make each
    // frame ask for the next.
    var color: Int = 0
        set(value) {
            if (field == value) return
            field = value
            list.invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        list.addItemDecoration(this)
    }

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (ranges.isEmpty()) return
        paint.color = color
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            for (range in ranges.values) {
                if (selection.pathOf(child, range, path)) c.drawPath(path, paint)
            }
        }
    }

    /** The annotation at [point]: of several, the one that starts last. Null when none is there. */
    fun annotationAt(point: TextPoint): String? {
        val length = selection.blockText(point.block)?.length ?: return null
        return ranges.entries
            .filter { (_, range) ->
                val part = range.rangeIn(point.block, length)
                part != null && point.offset >= part.first && point.offset < part.second
            }
            .maxWithOrNull(compareBy { it.value.start })
            ?.key
    }
}
