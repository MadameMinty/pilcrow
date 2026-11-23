// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.domain.model.RenderMode
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.repository.FileRepository
import com.pilcrowmd.repository.FileText
import com.pilcrowmd.storage.LocalStorageManager
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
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
import kotlin.coroutines.CoroutineContext

/** The Statistics dialog's count: off Main, on the text in the render mode the reader shows it in. */
@RunWith(RobolectricTestRunner::class)
class MarkdownViewModelStatisticsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var storage: LocalStorageManager
    private lateinit var storageScope: CoroutineScope

    /** Records that work was handed to it, then runs it inline so the test stays deterministic. */
    private class TrackingDispatcher : CoroutineDispatcher() {
        var dispatchCount = 0
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            block.run()
        }
    }

    private val text = "# Title\n\nSome **bold** text.\n"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        storageScope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore = PreferenceDataStoreFactory.create(scope = storageScope) {
            tempFolder.newFile("statistics_test.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        storageScope.cancel()
    }

    private fun viewModel(dispatcher: CoroutineDispatcher): MarkdownViewModel {
        val repository = object : FileRepository {
            override suspend fun readFile(uri: Uri) = Result.success(FileText(text, isUtf8 = true))
            override suspend fun saveFile(uri: Uri, content: String) = Result.success(Unit)
            override suspend fun recoverPendingSaves() = Result.success(0)
            override suspend fun takePersistableUriPermission(uri: Uri) = Result.success(Unit)
            override suspend fun displayName(uri: Uri): String = uri.lastPathSegment!!
            override fun hasPersistedPermission(uri: Uri): Boolean = true
            override fun hasPersistedWritePermission(uri: Uri): Boolean = true
            override suspend fun strandedSlots() = Result.success(emptyList<com.pilcrowmd.repository.StrandedSlot>())
            override suspend fun saveStrandedSlotToTarget(slotKey: String, targetUri: Uri) = Result.success(Unit)
            override suspend fun discardSlot(key: String) = Result.success(Unit)
        }
        val parse = ParseMarkdownHeadingsUseCase()
        return MarkdownViewModel(
            repository = repository,
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName: String = "test"
            },
            cpuDispatcher = dispatcher,
        )
    }

    private fun MarkdownViewModel.loadAndAwait(uri: Uri) {
        loadFile(uri)
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (currentDocument.value?.uri != uri && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_MS)
        }
        assertEquals("the load never published its document", uri, currentDocument.value?.uri)
    }

    @Test
    fun `no document has no statistics`() {
        assertNull(runBlocking { viewModel(TrackingDispatcher()).countStatistics() })
    }

    @Test
    fun `a Markdown document is counted off Main on the text the reader shows`() {
        val tracking = TrackingDispatcher()
        val vm = viewModel(tracking)
        vm.loadAndAwait(Uri.parse("content://test/notes.md"))
        val before = tracking.dispatchCount

        val stats = runBlocking { vm.countStatistics() }!!

        assertTrue("the count must run on the injected dispatcher", tracking.dispatchCount > before)
        assertEquals(4, stats.words)
        assertEquals("Title".length + "Some bold text.".length, stats.characters)
        assertEquals(1, stats.headings)
    }

    @Test
    fun `a txt file is counted as it is, and as Markdown once it is viewed as Markdown`() {
        val vm = viewModel(TrackingDispatcher())
        vm.loadAndAwait(Uri.parse("content://test/notes.txt"))

        val plain = runBlocking { vm.countStatistics() }!!
        assertEquals("# Title".length + "Some **bold** text.".length, plain.characters)
        assertNull(plain.headings)

        vm.toggleRenderMode()
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (vm.renderMode.value == RenderMode.PLAIN &&
            System.currentTimeMillis() < deadline
        ) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_MS)
        }
        val markdown = runBlocking { vm.countStatistics() }!!
        assertEquals("Title".length + "Some bold text.".length, markdown.characters)
        assertEquals(1, markdown.headings)
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val POLL_MS = 5L
    }
}
