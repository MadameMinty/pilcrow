// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pilcrowmd.domain.reading.Reading
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.domain.reading.TaskCount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** Every known file's [ReadingStatus], looked up by URI alone: no Binder call, so also in composition. */
data class ReadingStatuses(private val byKey: Map<String, ReadingStatus> = emptyMap()) {
    fun of(uri: Uri): ReadingStatus = byKey[fileKey(uri)] ?: mediaKey(uri)?.let(byKey::get) ?: ReadingStatus.NOT_STARTED
}

/**
 * F66: what is known about reading each file. One [Reading] per file, whichever of its URIs is asked
 * ([fileKey], [mediaKey], [FileAliases]). No function throws an I/O error.
 */
interface ReadingStore {
    val statuses: Flow<ReadingStatuses>

    /** The file of each [mark], once it is stored. */
    val marks: Flow<Uri>

    /** What is known about the file [uri] names; null: nothing. */
    suspend fun readingOf(uri: Uri): Reading?

    suspend fun save(uri: Uri, reading: Reading)

    /** The user set [status] for the file [uri] names. */
    suspend fun mark(uri: Uri, status: ReadingStatus)

    /** [print] is the fingerprint of the text the last [mark] was made on; ignored if it has one. */
    suspend fun stamp(uri: Uri, print: String)

    companion object {
        /** No store: every file is Not started. */
        val NONE: ReadingStore = object : ReadingStore {
            override val statuses: Flow<ReadingStatuses> = flowOf(ReadingStatuses())
            override val marks: Flow<Uri> = emptyFlow()

            override suspend fun readingOf(uri: Uri): Reading? = null

            override suspend fun save(uri: Uri, reading: Reading) = Unit

            override suspend fun mark(uri: Uri, status: ReadingStatus) = Unit

            override suspend fun stamp(uri: Uri, print: String) = Unit
        }
    }
}

// Process-singleton, like the other preferences stores: one DataStore per file per process.
private val Context.readingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "reading",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** [ReadingStore] in its own Preferences DataStore file, `reading`. */
class LocalReadingStore(
    context: Context,
    private val aliases: FileAliases = FileAliases.NONE,
    /** The reading positions saved before this store existed, taken in once: one below the top is Started. */
    private val savedPositions: suspend () -> Map<Uri, ScrollAnchor> = { emptyMap() },
    // Injected for tests (an ephemeral store per test); production uses the process singleton.
    private val dataStore: DataStore<Preferences> = context.applicationContext.readingDataStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ReadingStore {

    private val recordsKey = stringPreferencesKey("records")
    private val positionsTakenKey = booleanPreferencesKey("positions_taken")

    // Calls run in the order they were made.
    private val mutex = Mutex()
    private var positionsTaken = false

    private val _marks = MutableSharedFlow<Uri>(extraBufferCapacity = 16)
    override val marks: SharedFlow<Uri> = _marks.asSharedFlow()

    override val statuses: Flow<ReadingStatuses> = flow {
        inTurn { takePositions() }
        emitAll(dataStore.data.map { it[recordsKey] }.distinctUntilChanged().map { statusesOf(decode(it)) })
    }.catch { if (it is IOException) emit(ReadingStatuses()) else throw it }

    override suspend fun readingOf(uri: Uri): Reading? = inTurn { find(uri)?.reading }

    override suspend fun save(uri: Uri, reading: Reading) = inTurn {
        takePositions()
        put(uri, reading)
    }

    override suspend fun mark(uri: Uri, status: ReadingStatus) {
        inTurn { put(uri, (find(uri)?.reading ?: Reading()).marked(status)) }
        _marks.emit(uri)
    }

    override suspend fun stamp(uri: Uri, print: String) = inTurn {
        val reading = find(uri)?.reading
        if (reading?.byHand != null && reading.print == null) put(uri, reading.copy(print = print))
    }

    /** [call] after those made before it, off the caller's thread: records are long to parse, aliases are Binder calls. */
    private suspend fun <T> inTurn(call: suspend () -> T): T = mutex.withLock { withContext(ioDispatcher) { call() } }

    // The keys in the URI itself first; only a file they do not find is worth the Binder calls of its aliases.
    private suspend fun find(uri: Uri): ReadingRecord? {
        takePositions()
        val records = try {
            decode(dataStore.data.first()[recordsKey])
        } catch (_: IOException) {
            emptyList()
        }
        if (records.isEmpty()) return null
        return records.of(ownKeys(uri)) ?: records.of(aliases.aliasesOf(uri))
    }

    /** Replaces the records of the file [uri] names by one of [reading], which keeps their keys. */
    private suspend fun put(uri: Uri, reading: Reading) {
        val keys = keysOf(uri)
        edit { records -> records.with(keys) { reading } }
    }

    private suspend fun takePositions() {
        if (positionsTaken) return
        try {
            if (dataStore.data.first()[positionsTakenKey] != true) {
                val started = savedPositions().filterValues { it.index > 0 || it.offset < 0 }.keys
                edit(alsoTaken = true) { records ->
                    records + started.map(::ownKeys).distinct().filter { records.of(it) == null }
                        .map { ReadingRecord(Reading(ReadingStatus.STARTED, scrolled = true), it) }
                }
            }
            positionsTaken = true
        } catch (_: IOException) {
            // Tried again on the next call.
        }
    }

    private suspend fun edit(alsoTaken: Boolean = false, change: (List<ReadingRecord>) -> List<ReadingRecord>) {
        try {
            dataStore.edit { prefs ->
                prefs[recordsKey] = encode(change(decode(prefs[recordsKey])))
                if (alsoTaken) prefs[positionsTakenKey] = true
            }
        } catch (_: IOException) {
            // Not written: the file keeps its last status.
        }
    }

    private fun ownKeys(uri: Uri): Set<String> = setOfNotNull(fileKey(uri), mediaKey(uri))

    private fun keysOf(uri: Uri): Set<String> = ownKeys(uri) + aliases.aliasesOf(uri)
}

/** One file: what is known about reading it, and every key it is known by. */
private data class ReadingRecord(val reading: Reading, val keys: Set<String>)

private fun List<ReadingRecord>.of(keys: Set<String>): ReadingRecord? =
    firstOrNull { record -> record.keys.any { it in keys } }

/** These records with one for the file of [keys], in place of all that share a key; [reading] is told the first's. */
private fun List<ReadingRecord>.with(keys: Set<String>, reading: (known: Reading?) -> Reading): List<ReadingRecord> {
    val (same, rest) = partition { record -> record.keys.any { it in keys } }
    return rest + ReadingRecord(reading(same.firstOrNull()?.reading), same.flatMapTo(keys.toMutableSet()) { it.keys })
}

private fun statusesOf(records: List<ReadingRecord>) = ReadingStatuses(
    records.flatMap { record -> record.keys.map { it to record.reading.status } }.toMap(),
)

// A tab separates fields, a newline records. Each field is percent-encoded: a key holds a NUL, and may
// hold anything a URI does. The keys come last, as many as there are.
private const val FIELD_SEP = "\t"
private const val RECORD_SEP = "\n"
private const val YES = "1"
private const val NO = "0"
private const val BY_RULES = 0
private const val BY_HAND = 1
private const val PRINT = 2
private const val SCROLLED = 3
private const val END_SHOWN = 4
private const val OPEN_TASKS = 5
private const val ALL_TASKS = 6
private const val FIRST_KEY = 7

private fun encode(records: List<ReadingRecord>): String = records.joinToString(RECORD_SEP) { (reading, keys) ->
    val fields = listOf(
        reading.byRules.name,
        reading.byHand?.name.orEmpty(),
        reading.print.orEmpty(),
        if (reading.scrolled) YES else NO,
        if (reading.endShown) YES else NO,
        reading.tasks.open.toString(),
        reading.tasks.total.toString(),
    )
    (fields + keys).joinToString(FIELD_SEP) { Uri.encode(it) }
}

// A record that does not parse is dropped, never thrown: one bad record must not hide the rest.
private fun decode(raw: String?): List<ReadingRecord> = raw.orEmpty().split(RECORD_SEP).mapNotNull { record ->
    decodeRecord(record.split(FIELD_SEP).map { Uri.decode(it) })
}

private fun decodeRecord(fields: List<String>): ReadingRecord? {
    val keys = fields.drop(FIRST_KEY).filter { it.isNotEmpty() }.toSet()
    if (keys.isEmpty()) return null
    val byRules = statusNamed(fields[BY_RULES])
    val open = fields[OPEN_TASKS].toIntOrNull()
    val total = fields[ALL_TASKS].toIntOrNull()
    if (byRules == null || open == null || total == null) return null
    return ReadingRecord(
        Reading(
            byRules = byRules,
            byHand = statusNamed(fields[BY_HAND]),
            print = fields[PRINT].ifEmpty { null },
            scrolled = fields[SCROLLED] == YES,
            endShown = fields[END_SHOWN] == YES,
            tasks = TaskCount(open, total),
        ),
        keys,
    )
}

private fun statusNamed(name: String): ReadingStatus? = ReadingStatus.entries.firstOrNull { it.name == name }
