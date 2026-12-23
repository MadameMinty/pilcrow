// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pilcrowmd.di.AppContainer
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.storage.FileModeStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The file "Open in…" was tapped for, and its own mode now (null: Default). */
data class OpenInFile(val uri: Uri, val mode: ViewMode?)

/**
 * F65: the "Open in…" dialog of a file row or of the open document. It only stores the mode for the next
 * time the file opens; a document open now stays in its mode.
 */
class OpenInViewModel(private val modes: FileModeStore) : ViewModel() {
    private val _asked = MutableStateFlow<OpenInFile?>(null)

    /** The file the dialog is up for; null: no dialog. Set once its mode is read, so the dialog marks the right one. */
    val asked: StateFlow<OpenInFile?> = _asked.asStateFlow()

    private var reading: Job? = null

    fun ask(uri: Uri) {
        reading?.cancel()
        reading = viewModelScope.launch { _asked.value = OpenInFile(uri, modes.modeOf(uri)) }
    }

    /** [mode] for the asked file; null: Default, so it follows the Opening mode setting. */
    fun choose(mode: ViewMode?) {
        val file = _asked.value ?: return
        viewModelScope.launch { modes.setMode(file.uri, mode) }
    }

    fun dismiss() {
        reading?.cancel()
        _asked.value = null
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = OpenInViewModel(container.fileModeStore) as T
        }
    }
}
