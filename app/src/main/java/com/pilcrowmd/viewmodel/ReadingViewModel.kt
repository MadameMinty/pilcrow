// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pilcrowmd.di.AppContainer
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.repository.ByteFingerprint
import com.pilcrowmd.storage.ReadingStatuses
import com.pilcrowmd.storage.ReadingStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The file "Mark as…" was tapped for, and its status now. */
data class MarkAsFile(val uri: Uri, val status: ReadingStatus)

/** F66: every file's reading status for the file panel, and the "Mark as…" dialog of a file row. */
class ReadingViewModel(
    private val store: ReadingStore,
    /** The text of a file, or null if it cannot be read. */
    private val textOf: suspend (Uri) -> String?,
    private val cpuDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    /** Looked up per URI without a Binder call, so a row or a filter can ask in composition. */
    val statuses: StateFlow<ReadingStatuses> = store.statuses
        .flowOn(cpuDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), ReadingStatuses())

    private val _asked = MutableStateFlow<MarkAsFile?>(null)

    /** The file the dialog is up for; null: no dialog. Set once its status is read. */
    val asked: StateFlow<MarkAsFile?> = _asked.asStateFlow()

    private var reading: Job? = null

    fun ask(uri: Uri) {
        reading?.cancel()
        reading = viewModelScope.launch {
            _asked.value = MarkAsFile(uri, store.readingOf(uri)?.status ?: ReadingStatus.NOT_STARTED)
        }
    }

    /**
     * [status] for the asked file, until the file is modified. The text it holds for is noted after, as
     * reading it can take long; if that fails, it is the text of the next open.
     */
    fun choose(status: ReadingStatus) {
        val uri = _asked.value?.uri ?: return
        viewModelScope.launch {
            store.mark(uri, status)
            val text = textOf(uri) ?: return@launch
            store.stamp(uri, withContext(cpuDispatcher) { ByteFingerprint.of(text.replace("\r\n", "\n")) })
        }
    }

    fun dismiss() {
        reading?.cancel()
        _asked.value = null
    }

    companion object {
        private const val STOP_MILLIS = 5_000L

        fun provideFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ReadingViewModel(
                container.readingStore,
                textOf = { container.fileRepository.readFile(it).getOrNull()?.content },
            ) as T
        }
    }
}
