// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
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
import com.pilcrowmd.storage.LocalFileModeStore
import com.pilcrowmd.storage.LocalStorageManager
import com.pilcrowmd.storage.RecentFile
import com.pilcrowmd.viewmodel.FileLoadState
import com.pilcrowmd.viewmodel.MarkdownViewModel
import com.pilcrowmd.viewmodel.OpenInViewModel
import com.pilcrowmd.viewmodel.WelcomePromptsViewModel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** F65: "Open in…" from a Recent row and from the reader's ⋮, with the real [MainScreen] and store. */
@RunWith(RobolectricTestRunner::class)
class MainScreenOpenInTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val note = Uri.parse("content://docs/document/plan")

    private lateinit var scope: CoroutineScope
    private lateinit var storage: LocalStorageManager
    private lateinit var modesData: DataStore<Preferences>
    private lateinit var modes: LocalFileModeStore
    private lateinit var vm: MarkdownViewModel

    private val fileRepo = object : FileRepository {
        override suspend fun readFile(uri: Uri) = Result.success(FileText("# Plan\n", isUtf8 = true))
        override suspend fun saveFile(uri: Uri, content: String) = Result.success(Unit)
        override suspend fun recoverPendingSaves() = Result.success(0)
        override suspend fun takePersistableUriPermission(uri: Uri) = Result.success(Unit)
        override suspend fun displayName(uri: Uri): String = "plan.md"
        override fun hasPersistedPermission(uri: Uri) = true
        override fun hasPersistedWritePermission(uri: Uri) = true
        override suspend fun strandedSlots() = Result.success(emptyList<com.pilcrowmd.repository.StrandedSlot>())
        override suspend fun saveStrandedSlotToTarget(slotKey: String, targetUri: Uri) = Result.success(Unit)
        override suspend fun discardSlot(key: String) = Result.success(Unit)
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        scope = CoroutineScope(Dispatchers.IO + Job())
        fun dataStore(name: String) = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("$name.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore("settings"))
        modesData = dataStore("file_modes")
        modes = LocalFileModeStore(context, dataStore = modesData)
        runBlocking {
            storage.setOpeningMode(ViewMode.READER)
            storage.addRecent(RecentFile(note, "plan.md", 1L))
        }
        val parse = ParseMarkdownHeadingsUseCase()
        vm = MarkdownViewModel(
            repository = fileRepo,
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
            fileModes = modes,
        )
        val openIn = OpenInViewModel(modes)
        compose.setContent {
            MaterialTheme {
                MainScreen(
                    viewModel = vm,
                    prompts = remember { prompts() },
                    context = compose.activity,
                    renderer = remember { MarkwonRenderer(compose.activity) },
                    mermaidRenderer = NullMermaidRenderer,
                    openInViewModel = openIn,
                    filePanelEnabled = true,
                )
            }
        }
    }

    @After
    fun tearDown() {
        val job = scope.coroutineContext.job
        job.cancel()
        awaitTrue("the storage scope never settled") { job.isCompleted }
    }

    private fun prompts() = WelcomePromptsViewModel(
        storage,
        object : InstallSource {
            override fun isPlayInstall() = false
            override fun firstInstallTimeMillis(): Long? = null
        },
        Clock { 0L },
    )

    private fun awaitTrue(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue(message, condition())
    }

    private fun awaitText(text: String) = awaitTrue("\"$text\" never showed") {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun recentRow() = compose.onNode(hasText("plan.md") and hasClickAction())

    private fun openFromRecent() {
        awaitText("plan.md")
        recentRow().performClick()
        awaitTrue("plan.md never opened") {
            vm.currentDocument.value?.uri == note && vm.fileLoadState.value == FileLoadState.Success
        }
    }

    private fun openReaderMenu() {
        awaitTrue("the toolbar never showed") {
            compose.onAllNodesWithContentDescription("More actions").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("More actions").performClick()
        awaitText("Statistics")
    }

    /** With the dialog up on [marked], chooses [label] and waits for the store to have [mode]. */
    private fun choose(marked: String, label: String, mode: ViewMode) {
        compose.onNodeWithText(OPEN_IN).performClick()
        awaitText(DEFAULT)
        compose.onAllNodes(hasText(marked) and isSelectable() and isSelected()).assertCountEquals(1)
        compose.onNode(hasText(label) and isSelectable()).performClick()
        // A store of its own: blocking Main on [modes] would block the write under way in it.
        val stored = LocalFileModeStore(compose.activity, dataStore = modesData)
        awaitTrue("$label was never stored") { runBlocking { stored.modeOf(note) } == mode }
        compose.onAllNodesWithText(DEFAULT).assertCountEquals(0)
    }

    @Test
    fun aModeChosenOnARecentRowIsTheOneTheFileOpensIn() {
        awaitText("plan.md")
        recentRow().performTouchInput { longClick() }
        awaitText(OPEN_IN)
        choose(marked = DEFAULT, label = "Edit", mode = ViewMode.EDITOR)

        openFromRecent()
        assertEquals(ViewMode.EDITOR, vm.mode.value)
    }

    @Test
    fun aModeChosenInTheReaderWaitsForTheNextOpen() {
        openFromRecent()
        openReaderMenu()
        choose(marked = DEFAULT, label = "Edit", mode = ViewMode.EDITOR)
        assertEquals("the open document stays in Read", ViewMode.READER, vm.mode.value)

        openReaderMenu()
        choose(marked = "Edit", label = "Hybrid", mode = ViewMode.HYBRID)

        compose.onNodeWithContentDescription("Close file").performClick()
        awaitTrue("never closed") { vm.currentDocument.value == null }
        openFromRecent()
        assertEquals(ViewMode.HYBRID, vm.mode.value)
    }

    @Test
    fun aDocumentNotSavedYetHasNoOpenIn() {
        compose.runOnUiThread { vm.newDocument() }
        openReaderMenu()
        compose.onAllNodesWithText(OPEN_IN).assertCountEquals(0)
    }

    private companion object {
        const val OPEN_IN = "Open in…"
        const val DEFAULT = "Default (Read)"
        const val AWAIT_TIMEOUT_MS = 10_000L
        const val POLL_MS = 20L
    }
}
