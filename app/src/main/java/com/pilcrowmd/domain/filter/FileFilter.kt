// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.filter

import com.pilcrowmd.domain.filter.FilterControl.ANNOTATED
import com.pilcrowmd.domain.filter.FilterControl.CANT_OPEN
import com.pilcrowmd.domain.filter.FilterControl.MODIFIED
import com.pilcrowmd.domain.filter.FilterControl.NAME
import com.pilcrowmd.domain.filter.FilterControl.NEW
import com.pilcrowmd.domain.filter.FilterControl.READING
import com.pilcrowmd.domain.filter.FilterControl.STARRED
import com.pilcrowmd.domain.filter.FilterControl.UPDATED
import com.pilcrowmd.domain.filter.FilterControl.VAULT
import com.pilcrowmd.domain.reading.ReadingStatus

/** What the filter bar can narrow by. */
enum class FilterControl { NAME, MODIFIED, VAULT, CANT_OPEN, UPDATED, NEW, ANNOTATED, STARRED, READING }

/** The tabs of the file panel, each with the [controls] that can change its list; the rest are greyed. */
enum class FilterTab(vararg controls: FilterControl) {
    ANNOTATIONS(NAME, VAULT, READING),
    FAVORITES(NAME, MODIFIED, VAULT, CANT_OPEN, ANNOTATED, READING),
    RECENT(NAME, MODIFIED, VAULT, CANT_OPEN, ANNOTATED, STARRED, READING),
    VAULTS(NAME, MODIFIED, UPDATED, NEW, ANNOTATED, STARRED, READING),
    ;

    val controls: Set<FilterControl> = controls.toSet()
}

/** A filter that a tap takes from any to only to not, and back to any. */
enum class Toggle {
    ANY,
    ONLY,
    NOT,
    ;

    fun next(): Toggle = entries[(ordinal + 1) % entries.size]

    fun accepts(value: Boolean): Boolean = when (this) {
        ANY -> true
        ONLY -> value
        NOT -> !value
    }
}

sealed interface VaultFilter {
    data object Any : VaultFilter

    /** The files in the vault [treeUri], also those that a vault inside or around it holds too. */
    data class In(val treeUri: String) : VaultFilter

    data object NotInVault : VaultFilter

    fun accepts(vaults: Set<String>): Boolean = when (this) {
        Any -> true
        is In -> treeUri in vaults
        NotInVault -> vaults.isEmpty()
    }
}

/** The parts of the marks group; at most one is on. */
enum class FileMark(val control: FilterControl) {
    CANT_OPEN(FilterControl.CANT_OPEN),
    UPDATED(FilterControl.UPDATED),
    NEW(FilterControl.NEW),
}

/** F64: one tab's filters. A file is shown when it passes every one that is on. */
data class FileFilter(
    val text: String = "",
    val modified: ModifiedRange = ModifiedRange(),
    val vault: VaultFilter = VaultFilter.Any,
    val mark: FileMark? = null,
    val annotated: Toggle = Toggle.ANY,
    val starred: Toggle = Toggle.ANY,
    val reading: ReadingStatus? = null,
) {
    /** The controls that narrow the list now. */
    val on: Set<FilterControl>
        get() = setOfNotNull(
            NAME.takeIf { text.isNotBlank() },
            MODIFIED.takeIf { modified.isOn },
            VAULT.takeIf { vault != VaultFilter.Any },
            mark?.control,
            ANNOTATED.takeIf { annotated != Toggle.ANY },
            STARRED.takeIf { starred != Toggle.ANY },
            READING.takeIf { reading != null },
        )

    val isOn: Boolean get() = on.isNotEmpty()

    /** A tap on a part of the marks group: on, or off when it was on. */
    fun tapped(part: FileMark): FileFilter = copy(mark = part.takeIf { it != mark })

    /** A tap on a part of the reading group: on, or off when it was on. */
    fun tapped(part: ReadingStatus): FileFilter = copy(reading = part.takeIf { it != reading })

    /** This filter without what is not in [controls]. */
    fun only(controls: Set<FilterControl>): FileFilter {
        val none = FileFilter()
        return FileFilter(
            text = if (NAME in controls) text else none.text,
            modified = if (MODIFIED in controls) modified else none.modified,
            vault = if (VAULT in controls) vault else none.vault,
            mark = mark?.takeIf { it.control in controls },
            annotated = if (ANNOTATED in controls) annotated else none.annotated,
            starred = if (STARRED in controls) starred else none.starred,
            reading = reading?.takeIf { READING in controls },
        )
    }
}
