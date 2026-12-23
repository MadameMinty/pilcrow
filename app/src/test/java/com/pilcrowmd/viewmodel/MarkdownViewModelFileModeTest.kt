// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.repository.FileRepository
import com.pilcrowmd.repository.FileText
import com.pilcrowmd.storage.LocalFileModeStore
import com.pilcrowmd.storage.LocalStorageManager
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** F65: a file with a mode of its own opens in it, over the Opening mode setting (here Hybrid, the default). */
@RunWith(RobolectricTestRunner::class)
class MarkdownViewModelFileModeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var storage: LocalStorageManager
    private lateinit var modes: LocalFileModeStore

    private val note = Uri.parse("content://test/note.md")
    private val plain = Uri.parse("content://test/plain.md")
    private val copy = Uri.parse("content://test/copy.md")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        scope = CoroutineScope(Dispatchers.IO + Job())
        fun dataStore(name: String) = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("$name.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore("settings"))
        modes = LocalFileModeStore(context, dataStore = dataStore("file_modes"))
    }

    @After
    fun tearDown() {
        // Main keeps running meanwhile: a write under way in the scope may need it to end.
        val job = scope.coroutineContext.job
        job.cancel()
        awaitTrue("the storage scope never settled") { job.isCompleted }
    }

    /** Every file reads the same; only those in [writable] can be written, the rest open read-only. */
    private class FakeRepo(private val writable: MutableSet<Uri>) : FileRepository {
        override suspend fun readFile(uri: Uri) = Result.success(FileText("# Note\n", isUtf8 = true))
        override suspend fun saveFile(uri: Uri, content: String) = Result.success(Unit)
        override suspend fun recoverPendingSaves() = Result.success(0)
        override suspend fun takePersistableUriPermission(uri: Uri): Result<Unit> {
            writable += uri
            return Result.success(Unit)
        }
        override suspend fun displayName(uri: Uri): String = uri.lastPathSegment ?: "doc.md"
        override fun hasPersistedPermission(uri: Uri) = uri in writable
        override fun hasPersistedWritePermission(uri: Uri) = uri in writable
        override suspend fun strandedSlots() = Result.success(emptyList<com.pilcrowmd.repository.StrandedSlot>())
        override suspend fun saveStrandedSlotToTarget(slotKey: String, targetUri: Uri) = Result.success(Unit)
        override suspend fun discardSlot(key: String) = Result.success(Unit)
    }

    private fun viewModel(readOnly: Boolean = false): MarkdownViewModel {
        val parse = ParseMarkdownHeadingsUseCase()
        return MarkdownViewModel(
            repository = FakeRepo(if (readOnly) mutableSetOf() else mutableSetOf(note, plain)),
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
            fileModes = modes,
        )
    }

    private fun give(uri: Uri, mode: ViewMode?) = runBlocking { modes.setMode(uri, mode) }

    private fun modeOf(uri: Uri) = runBlocking { modes.modeOf(uri) }

    private fun awaitTrue(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue(what, condition())
    }

    /** Runs [open] and waits for the end of that load, the last thing it reports. */
    private fun MarkdownViewModel.opened(uri: Uri, open: MarkdownViewModel.() -> Unit): ViewMode {
        open()
        awaitTrue("$uri never opened") {
            currentDocument.value?.uri == uri && fileLoadState.value == FileLoadState.Success
        }
        return mode.value
    }

    @Test
    fun aFileOpensInItsOwnModeAndTheOthersInTheSettings() {
        ViewMode.entries.forEach { own ->
            give(note, own)
            val vm = viewModel()
            assertEquals(own, vm.opened(note) { loadFile(note) })
            assertEquals(ViewMode.HYBRID, vm.opened(plain) { loadFile(plain) })
        }
    }

    @Test
    fun theOwnModeWinsOverAChosenSettingAndDefaultFollowsItAgain() {
        runBlocking { storage.setOpeningMode(ViewMode.EDITOR) }
        give(note, ViewMode.READER)
        assertEquals(ViewMode.READER, viewModel().opened(note) { loadFile(note) })
        give(note, null)
        assertEquals(ViewMode.EDITOR, viewModel().opened(note) { loadFile(note) })
    }

    @Test
    fun aFileFromAnotherAppOpensInItsOwnMode() {
        give(note, ViewMode.READER)
        assertEquals(ViewMode.READER, viewModel().opened(note) { openFromIntent(note) })
    }

    @Test
    fun theAnnotationsTabOpensInReadWhateverTheOwnMode() {
        give(note, ViewMode.EDITOR)
        assertEquals(ViewMode.READER, viewModel().opened(note) { openForReading(note) })
    }

    @Test
    fun aNewNoteOpensToBeWrittenWhateverTheOwnMode() {
        give(note, ViewMode.READER)
        assertEquals(ViewMode.EDITOR, viewModel().opened(note) { openNewNote(note) })
    }

    @Test
    fun theToolbarSwitchAndTheStoredModeLeaveEachOtherAlone() {
        give(note, ViewMode.READER)
        val vm = viewModel()
        vm.opened(note) { loadFile(note) }

        vm.setMode(ViewMode.EDITOR)
        awaitTrue("never switched to Edit") { vm.mode.value == ViewMode.EDITOR }
        assertEquals("the switch is not stored", ViewMode.READER, modeOf(note))

        give(note, ViewMode.HYBRID)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the open document keeps its mode", ViewMode.EDITOR, vm.mode.value)
    }

    @Test
    fun allowEditingCarriesTheMode() {
        give(note, ViewMode.READER)
        val vm = viewModel(readOnly = true)
        vm.opened(note) { loadFile(note) }
        vm.allowEditing(copy) // here the picked URI of the same file
        awaitTrue("editing was never allowed") { vm.fileLoadState.value == FileLoadState.EditAllowed }
        assertEquals(copy, vm.currentDocument.value?.uri)
        assertEquals(ViewMode.READER, modeOf(copy))
    }

    @Test
    fun saveACopyDoesNotCarryTheMode() {
        give(note, ViewMode.READER)
        val vm = viewModel()
        vm.opened(note) { loadFile(note) }
        vm.saveActiveDocumentAs(copy)
        // The write claim is let go after everything the save does.
        awaitTrue("the copy was never saved") { vm.currentDocument.value?.uri == copy && !vm.writeInFlight.value }
        assertNull(modeOf(copy))
        assertEquals(ViewMode.READER, modeOf(note))
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 10_000L
        const val POLL_MS = 10L
    }
}
