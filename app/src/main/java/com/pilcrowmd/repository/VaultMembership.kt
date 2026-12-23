// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.repository

import android.net.Uri
import android.provider.DocumentsContract
import com.pilcrowmd.storage.FileAliases
import com.pilcrowmd.storage.NoteMarksStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Which vaults hold a file, whichever of its URIs is asked: several, when one vault is inside another.
 * Never lists a vault. A file on the device is placed by its path; one of another provider by its own
 * URI, by the vault's last listing ([marks]), and only then by asking the provider ([folderFor]).
 * Answers are kept until the vaults change; "in none" only until [refresh].
 */
class VaultMembership(
    private val aliases: FileAliases,
    private val marks: NoteMarksStore,
    /** The outermost vault that holds a file, asked of its provider. */
    private val folderFor: suspend (Uri) -> NoteFolderContext?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private class Known(val vaults: List<NotesFolder>, holding: Map<Uri, Set<Uri>> = emptyMap()) {
        /** By file, the vaults that hold it. */
        val holding = ConcurrentHashMap(holding)

        /** By vault, the document IDs of its last listing; empty for one never listed. */
        val listed = ConcurrentHashMap<Uri, Set<String>>()
    }

    @Volatile
    private var known = Known(emptyList())

    /** The tree URIs of those of [vaults] that hold the file [uri] names. */
    suspend fun vaultsOf(uri: Uri, vaults: List<NotesFolder>): Set<Uri> {
        val now = known.takeIf { it.vaults == vaults } ?: Known(vaults).also { known = it }
        return now.holding[uri] ?: withContext(ioDispatcher) { find(uri, now) }.also { now.holding[uri] = it }
    }

    /** Files that were in no vault are looked for again: a listing or a grant may have come since. */
    fun refresh() {
        val before = known
        known = Known(before.vaults, before.holding.filterValues { it.isNotEmpty() })
    }

    private suspend fun find(uri: Uri, known: Known): Set<Uri> {
        val id = documentIdOf(uri) ?: return emptySet()
        val (onDevice, elsewhere) = known.vaults.map { it.treeUri }
            .partition { it.authority == DocumentFolders.EXTERNAL_STORAGE }
        val pathIds = if (onDevice.isEmpty()) emptySet() else devicePathIds(uri, id)
        val byPath = onDevice.filter { vault -> pathIds.any { isBelow(it, rootIdOf(vault)) } }
        val sameProvider = elsewhere.filter { it.authority == uri.authority }
        return byPath.toSet() + if (sameProvider.isEmpty()) emptySet() else askProvider(uri, id, sameProvider, known)
    }

    /** The file's IDs at the device storage provider (`primary:Notes/a.md`), which are its path. */
    private fun devicePathIds(uri: Uri, id: String): Set<String> = when {
        uri.authority == DocumentFolders.EXTERNAL_STORAGE -> setOf(id)
        uri.authority == DocumentFolders.DOWNLOADS && id.startsWith(RAW_PREFIX) ->
            setOfNotNull(pathIdOf(id.removePrefix(RAW_PREFIX)))
        else -> aliases.aliasesOf(uri)
            .filter { it.startsWith(DEVICE_KEY_PREFIX) }
            .mapTo(HashSet()) { it.removePrefix(DEVICE_KEY_PREFIX) }
    }

    /** `/storage/emulated/0/a.md` as `primary:a.md`, `/storage/1A2B-3C4D/a.md` as `1A2B-3C4D:a.md`. */
    private fun pathIdOf(path: String): String? = when {
        path.startsWith(PRIMARY_ROOT) -> "primary:" + path.removePrefix(PRIMARY_ROOT)
        path.startsWith(STORAGE_ROOT) && !path.startsWith(EMULATED_ROOT) ->
            path.removePrefix(STORAGE_ROOT).replaceFirst('/', ':')
        else -> null
    }

    private fun isBelow(id: String, rootId: String?): Boolean =
        rootId != null && id.startsWith(if (rootId.endsWith(':')) rootId else "$rootId/")

    private suspend fun askProvider(uri: Uri, id: String, vaults: List<Uri>, known: Known): Set<Uri> {
        val treeId = rootIdOf(uri)
        val listed = vaults.associateWith { idsListedIn(it, known) }
        val found = vaults.filterTo(HashSet()) {
            (treeId != null && treeId == rootIdOf(it)) || id in listed.getValue(it)
        }
        // One vault names the file and none is left unlisted: the others do not hold it.
        if (found.isNotEmpty() && listed.values.none { it.isEmpty() }) return found
        val context = folderFor(uri) ?: return found
        return found + context.treeUri + vaults.filter { rootIdOf(it) in context.currentFolderChain }
    }

    private suspend fun idsListedIn(vault: Uri, known: Known): Set<String> =
        known.listed[vault] ?: marks.get(vault)?.keys.orEmpty().also { known.listed[vault] = it }

    /** The document ID of the folder a tree URI was granted for; null for another URI. */
    private fun rootIdOf(uri: Uri): String? = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()

    private fun documentIdOf(uri: Uri): String? = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()

    private companion object {
        /** How a [com.pilcrowmd.storage.fileKey] of the device storage provider starts. */
        const val DEVICE_KEY_PREFIX = DocumentFolders.EXTERNAL_STORAGE + "\u0000"
        const val RAW_PREFIX = "raw:"
        const val STORAGE_ROOT = "/storage/"
        const val EMULATED_ROOT = "/storage/emulated/"
        const val PRIMARY_ROOT = "/storage/emulated/0/"
    }
}
