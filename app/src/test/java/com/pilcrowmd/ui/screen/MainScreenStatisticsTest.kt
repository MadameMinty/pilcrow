// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.di.Clock
import com.pilcrowmd.di.InstallSource
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.rendering.MarkwonRenderer
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.repository.FileRepository
import com.pilcrowmd.repository.FileText
import com.pilcrowmd.storage.LocalStorageManager
import com.pilcrowmd.viewmodel.FileLoadState
import com.pilcrowmd.viewmodel.MarkdownViewModel
import com.pilcrowmd.viewmodel.WelcomePromptsViewModel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.IOException

/**
 * The document toolbar's ⋮ menu opens the Statistics dialog for the open document, in Read and Edit
 * mode, counting what the reader shows: Markdown without its syntax, a `.txt` as it is. Composed with
 * the real [MainScreen] and ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
class MainScreenStatisticsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val markdownUri = Uri.parse("content://t/notes.md")
    private val plainUri = Uri.parse("content://t/notes.txt")
    private val text = "# Alpha\n\nbody **bold** [link](https://example.com/x) text\n"

    private lateinit var storageScope: CoroutineScope
    private lateinit var storage: LocalStorageManager

    @After
    fun tearDown() {
        val storageJob = storageScope.coroutineContext.job
        storageJob.cancel()
        awaitTrue("the storage scope never settled") { storageJob.isCompleted }
    }

    private val repo = object : FileRepository {
        override suspend fun readFile(uri: Uri): Result<FileText> = when (uri) {
            markdownUri, plainUri -> Result.success(FileText(text, isUtf8 = true))
            else -> Result.failure(IOException("unreadable: $uri"))
        }
        override suspend fun saveFile(uri: Uri, content: String): Result<Unit> = Result.success(Unit)
        override suspend fun recoverPendingSaves() = Result.success(0)
        override suspend fun takePersistableUriPermission(uri: Uri) = Result.success(Unit)
        override suspend fun displayName(uri: Uri): String = uri.lastPathSegment!!
        override fun hasPersistedPermission(uri: Uri) = true
        override fun hasPersistedWritePermission(uri: Uri) = true
        override suspend fun strandedSlots() = Result.success(emptyList<com.pilcrowmd.repository.StrandedSlot>())
        override suspend fun saveStrandedSlotToTarget(slotKey: String, targetUri: Uri) = Result.success(Unit)
        override suspend fun discardSlot(key: String) = Result.success(Unit)
    }

    private fun prompts() = WelcomePromptsViewModel(
        storage,
        object : InstallSource {
            override fun isPlayInstall() = false
            override fun firstInstallTimeMillis(): Long? = null
        },
        object : AppInfo {
            override val versionName = "test"
        },
        Clock { 0L },
    )

    private fun viewModel(): MarkdownViewModel {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        storageScope = CoroutineScope(Dispatchers.IO + Job())
        val ds = PreferenceDataStoreFactory.create(scope = storageScope) {
            tempFolder.newFile("statistics.preferences_pb")
        }
        val parse = ParseMarkdownHeadingsUseCase()
        storage = LocalStorageManager(context, ds)
        return MarkdownViewModel(
            repository = repo,
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
        )
    }

    private fun awaitTrue(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue(message, condition())
    }

    private fun open(uri: Uri): MarkdownViewModel {
        val vm = viewModel()
        compose.setContent {
            MaterialTheme {
                MainScreen(
                    viewModel = vm,
                    prompts = remember { prompts() },
                    context = compose.activity,
                    renderer = MarkwonRenderer(compose.activity),
                    mermaidRenderer = NullMermaidRenderer,
                )
            }
        }
        vm.loadFile(uri)
        awaitTrue("the file never finished loading") {
            vm.currentDocument.value?.uri == uri && vm.fileLoadState.value == FileLoadState.Success
        }
        compose.waitForIdle()
        return vm
    }

    private fun openStatistics() {
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Statistics").performClick()
        compose.waitForIdle()
    }

    private fun awaitRow(spoken: String) = awaitTrue("no row \"$spoken\"") {
        compose.waitForIdle()
        compose.onAllNodes(hasContentDescription(spoken), useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false).size == 1
    }

    @Test
    fun theMenuOpensTheStatisticsOfTheReadersText() {
        open(markdownUri)
        openStatistics()
        // Alpha | body bold link text
        awaitRow("Words, 5")
        awaitRow("Headings, 1")
        awaitRow("Paragraphs, 2")
        awaitRow("Lines, 3")

        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Statistics").assertCountEquals(0)
    }

    @Test
    fun editModeHasItToo() {
        val vm = open(markdownUri)
        vm.setMode(ViewMode.EDITOR)
        awaitTrue("the editor mode never published") { vm.mode.value == ViewMode.EDITOR }
        compose.waitForIdle()
        openStatistics()
        awaitRow("Words, 5")
    }

    @Test
    fun plainTextIsCountedAsItIs() {
        open(plainUri)
        openStatistics()
        // "# Alpha" and the link's address are text here: # Alpha | body **bold** [link](https://example.com/x) text
        awaitRow("Characters, ${"# Alpha".length + "body **bold** [link](https://example.com/x) text".length}")
        compose.onAllNodes(hasContentDescription("Headings", substring = true), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 10_000L
        const val POLL_MS = 10L
    }
}
