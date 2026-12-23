// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

/** The keys read from [uri] itself: no Binder call. */
internal fun ownKeys(uri: Uri): Set<String> = setOfNotNull(fileKey(uri), mediaKey(uri))

/** A set of files, matched by file as [FavoriteSet] does, with a quick look-up for long lists. */
data class FileKeys(private val keys: Set<String> = emptySet()) {
    /** The files [uris] name. Asks [aliases]: off the main thread. */
    constructor(uris: Collection<Uri>, aliases: FileAliases) :
        this(uris.flatMapTo(HashSet()) { ownKeys(it) + aliases.aliasesOf(it) })

    operator fun contains(uri: Uri): Boolean = fileKey(uri) in keys || mediaKey(uri)?.let { it in keys } == true
}

/** [source], asked once per URI until [forget]. */
class CachedAliases(private val source: FileAliases) : FileAliases {
    private val known = ConcurrentHashMap<Uri, Set<String>>()

    override fun aliasesOf(uri: Uri): Set<String> = known.getOrPut(uri) { source.aliasesOf(uri) }

    /** A file has an alias in a folder only while a grant covers it, so the answers can change. */
    fun forget() = known.clear()
}
