// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.net.Uri
import android.os.Looper
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.di.Clock
import com.pilcrowmd.di.InstallSource
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.rendering.MarkwonRenderer
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.repository.FileRepository
import com.pilcrowmd.repository.FileText
import com.pilcrowmd.storage.LocalAnnotationStore
import com.pilcrowmd.storage.LocalStorageManager
import com.pilcrowmd.viewmodel.AnnotationsViewModel
import com.pilcrowmd.viewmodel.FileLoadState
import com.pilcrowmd.viewmodel.MarkdownViewModel
import com.pilcrowmd.viewmodel.WelcomePromptsViewModel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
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
 * Hedera's tabs on the file panel, with the real [MainScreen] and the panel on: the Annotations tab
 * lists the documents whose annotations are kept, and a tap on one opens it in Read, where they are,
 * whatever the Opening mode says; the one-time Vaults hint shows over the Vaults tab and, once
 * touched, never again.
 */
@RunWith(RobolectricTestRunner::class)
class MainScreenPanelTabsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val note = DocumentsContract.buildDocumentUriUsingTree(Uri.parse("content://docs/tree/Notes"), "plan-id")

    private lateinit var storageScope: CoroutineScope
    private lateinit var storage: LocalStorageManager

    @After
    fun tearDown() {
        val storageJob = storageScope.coroutineContext.job
        storageJob.cancel()
        awaitTrue("the storage scope never settled") { storageJob.isCompleted }
    }

    private val fileRepo = object : FileRepository {
        override suspend fun readFile(uri: Uri): Result<FileText> = if (uri == note) {
            Result.success(FileText("# Plan\n\nquoted words here\n", isUtf8 = true))
        } else {
            Result.failure(IOException("unreadable: $uri"))
        }
        override suspend fun saveFile(uri: Uri, content: String): Result<Unit> = Result.success(Unit)
        override suspend fun recoverPendingSaves() = Result.success(0)
        override suspend fun takePersistableUriPermission(uri: Uri) = Result.success(Unit)
        override suspend fun displayName(uri: Uri): String = "plan.md"
        override fun hasPersistedPermission(uri: Uri) = true
        override fun hasPersistedWritePermission(uri: Uri) = true
        override suspend fun strandedSlots() = Result.success(emptyList<com.pilcrowmd.repository.StrandedSlot>())
        override suspend fun saveStrandedSlotToTarget(slotKey: String, targetUri: Uri) = Result.success(Unit)
        override suspend fun discardSlot(key: String) = Result.success(Unit)
    }

    private fun viewModel(): MarkdownViewModel {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        storageScope = CoroutineScope(Dispatchers.IO + Job())
        val ds = PreferenceDataStoreFactory.create(scope = storageScope) {
            tempFolder.newFile("panel_tabs.preferences_pb")
        }
        val parse = ParseMarkdownHeadingsUseCase()
        storage = LocalStorageManager(context, ds)
        return MarkdownViewModel(
            repository = fileRepo,
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
        )
    }

    private fun annotations(): AnnotationsViewModel {
        val store = LocalAnnotationStore(tempFolder.newFolder("annotations"))
        val kept = Annotation("a", TextPoint(1, 0), TextPoint(1, 6), "quoted", "A note")
        runBlocking { store.put(DocumentAnnotations(note.toString(), "plan.md", listOf(kept))) }
        return AnnotationsViewModel(store)
    }

    private fun prompts() = WelcomePromptsViewModel(
        storage,
        object : InstallSource {
            override fun isPlayInstall() = false
            override fun firstInstallTimeMillis(): Long? = null
        },
        Clock { 0L },
    )

    private fun awaitTrue(message: String, condition: () -> Boolean) = awaitTrue({ message }, condition)

    private fun awaitTrue(message: () -> String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle() // lets the screen recompose: its effects react to what changed
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue(message(), condition())
    }

    @Test
    fun aKeptDocumentOpensInReadFromTheAnnotationsTab() {
        val vm = viewModel()
        vm.setOpeningMode(ViewMode.EDITOR)
        awaitTrue("the Opening mode was never stored") { vm.openingMode.value == ViewMode.EDITOR }
        val annotations = annotations()
        compose.setContent {
            MaterialTheme {
                MainScreen(
                    viewModel = vm,
                    prompts = remember { prompts() },
                    context = compose.activity,
                    renderer = MarkwonRenderer(compose.activity),
                    mermaidRenderer = NullMermaidRenderer,
                    annotationsViewModel = annotations,
                    filePanelEnabled = true,
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Annotations").performClick() // the bottom bar's tab
        awaitTrue("plan.md never showed on the Annotations tab") {
            compose.onAllNodesWithText("plan.md").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("plan.md").performClick()

        awaitTrue("plan.md never opened") {
            vm.currentDocument.value?.uri == note && vm.fileLoadState.value == FileLoadState.Success
        }
        awaitTrue({ "plan.md opened in ${vm.mode.value}, not Read" }) { vm.mode.value == ViewMode.READER }
    }

    @Test
    fun theVaultsHintShowsOverTheVaultsTabOnceAndATouchMarksItSeen() {
        val vm = viewModel()
        compose.setContent {
            MaterialTheme {
                MainScreen(
                    viewModel = vm,
                    prompts = remember { prompts() },
                    context = compose.activity,
                    renderer = MarkwonRenderer(compose.activity),
                    mermaidRenderer = NullMermaidRenderer,
                    showHints = true,
                    filePanelEnabled = true,
                )
            }
        }
        awaitTrue("the Vaults hint never showed") {
            compose.onAllNodesWithText(VAULTS_HINT).fetchSemanticsNodes().isNotEmpty()
        }
        val bubble = compose.onNodeWithText(VAULTS_HINT).fetchSemanticsNode().boundsInRoot
        val tab = compose.onNodeWithText("Vaults").fetchSemanticsNode().boundsInRoot
        assertTrue("over the tab: $bubble vs $tab", bubble.top < tab.top && bubble.bottom < tab.center.y)

        compose.onNodeWithText("Recent").performClick() // any touch closes it
        awaitTrue("the hint was never marked seen") { vm.seenHints.value?.contains("vaults") == true }
        compose.onAllNodesWithText(VAULTS_HINT).assertCountEquals(0)
    }

    private companion object {
        const val VAULTS_HINT = "Add a folder of Markdown files as a vault to keep it one tap away"
        const val AWAIT_TIMEOUT_MS = 10_000L
        const val POLL_MS = 20L
    }
}
