// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pilcrowmd.domain.model.ViewMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * F65: the mode a file opens in, where it has its own. One mode per file, whichever of its URIs is asked
 * ([fileKey], [mediaKey], [FileAliases]). A file with none follows the Opening mode setting.
 */
interface FileModeStore {
    /** The own mode of the file [uri] names; null: none, or it cannot be read. Never throws an I/O error. */
    suspend fun modeOf(uri: Uri): ViewMode?

    /** Gives the file [uri] names its own mode; null takes it away. */
    suspend fun setMode(uri: Uri, mode: ViewMode?)

    /** The file [from] names is now reached as [to]: its own mode, if any, holds for both. */
    suspend fun carry(from: Uri, to: Uri)

    companion object {
        /** No store: every file follows the setting. */
        val NONE: FileModeStore = object : FileModeStore {
            override suspend fun modeOf(uri: Uri): ViewMode? = null

            override suspend fun setMode(uri: Uri, mode: ViewMode?) = Unit

            override suspend fun carry(from: Uri, to: Uri) = Unit
        }
    }
}

// Process-singleton, like the other preferences stores: one DataStore per file per process.
private val Context.fileModesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "file_modes",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** [FileModeStore] in its own Preferences DataStore file, `file_modes`. */
class LocalFileModeStore(
    context: Context,
    private val aliases: FileAliases = FileAliases.NONE,
    // Injected for tests (an ephemeral store per test); production uses the process singleton.
    private val dataStore: DataStore<Preferences> = context.applicationContext.fileModesDataStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FileModeStore {

    private val recordsKey = stringPreferencesKey("records")

    // Calls run in the order they were made, so a file opened right after a choice opens in it.
    private val mutex = Mutex()

    override suspend fun modeOf(uri: Uri): ViewMode? = inTurn { find(uri)?.mode }

    override suspend fun setMode(uri: Uri, mode: ViewMode?) = inTurn { put(mode, keysOf(uri)) }

    override suspend fun carry(from: Uri, to: Uri) = inTurn {
        find(from)?.let { put(it.mode, it.keys + keysOf(from) + keysOf(to)) } ?: Unit
    }

    /** [call] after those made before it, off the caller's thread: records are long to parse, aliases are Binder calls. */
    private suspend fun <T> inTurn(call: suspend () -> T): T = mutex.withLock { withContext(ioDispatcher) { call() } }

    // The keys in the URI itself first; only a file they do not find is worth the Binder calls of its aliases.
    private suspend fun find(uri: Uri): Record? {
        val records = try {
            decode(dataStore.data.first()[recordsKey])
        } catch (_: IOException) {
            emptyList()
        }
        if (records.isEmpty()) return null
        return records.of(ownKeys(uri)) ?: records.of(aliases.aliasesOf(uri))
    }

    /** Replaces every record that shares a key with [keys] by one of [mode], or by none when it is null. */
    private suspend fun put(mode: ViewMode?, keys: Set<String>) {
        try {
            dataStore.edit { prefs ->
                val rest = decode(prefs[recordsKey]).filter { record -> record.keys.none { it in keys } }
                val records = rest + listOfNotNull(mode?.let { Record(it, keys) })
                if (records.isEmpty()) prefs.remove(recordsKey) else prefs[recordsKey] = encode(records)
            }
        } catch (_: IOException) {
            // Not written: the file keeps opening as before.
        }
    }

    private fun keysOf(uri: Uri): Set<String> = ownKeys(uri) + aliases.aliasesOf(uri)

    private fun ownKeys(uri: Uri): Set<String> = setOfNotNull(fileKey(uri), mediaKey(uri))
}

/** One file: its mode, and every key it is known by. */
private data class Record(val mode: ViewMode, val keys: Set<String>)

private fun List<Record>.of(keys: Set<String>): Record? = firstOrNull { record -> record.keys.any { it in keys } }

// A tab separates fields (the mode's name, then the keys), a newline records. Each field is
// percent-encoded: a key holds a NUL, and may hold anything a URI does.
private const val FIELD_SEP = "\t"
private const val RECORD_SEP = "\n"

private fun encode(records: List<Record>): String = records.joinToString(RECORD_SEP) { record ->
    (listOf(record.mode.name) + record.keys).joinToString(FIELD_SEP) { Uri.encode(it) }
}

// A record that does not parse is dropped, never thrown: one bad record must not hide the rest.
private fun decode(raw: String?): List<Record> = raw.orEmpty().split(RECORD_SEP).mapNotNull { record ->
    val fields = record.split(FIELD_SEP).map { Uri.decode(it) }
    val mode = ViewMode.entries.firstOrNull { it.name == fields.first() } ?: return@mapNotNull null
    val keys = fields.drop(1).filter { it.isNotEmpty() }.toSet()
    if (keys.isEmpty()) null else Record(mode, keys)
}
