// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import com.pilcrowmd.ui.components.OPEN_FILE_CAPTION_TAG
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.IOException

/**
 * S8-A43: the Settings switch "Full-screen reading" reaches the ViewModel, and from there the
 * reader; "Full-screen Hybrid" likewise reaches Hybrid mode, and neither reaches the other's mode.
 * S8-A41 shipped with the screen, the policy and the stored value each tested alone and nothing
 * joining them, so a switch wired to nothing passed the whole gate.
 *
 * With the real [MainScreen]: switch on in Settings, back out, open a note. The ViewModel must say
 * on, and the top bar (found by its "More actions" menu) must be gone from the reader. Both waits
 * are on state the switch publishes (the stored value, the open document), never on the line after.
 */
@RunWith(RobolectricTestRunner::class)
class MainScreenFullScreenSwitchTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val note = Uri.parse("content://docs/note")

    private lateinit var storageScope: CoroutineScope

    @After
    fun tearDown() {
        val storageJob = storageScope.coroutineContext.job
        storageJob.cancel()
        awaitTrue("the storage scope never settled") { storageJob.isCompleted }
    }

    private val fileRepo = object : FileRepository {
        override suspend fun readFile(uri: Uri): Result<FileText> = when (uri) {
            note -> Result.success(FileText("# Plan\n\nbody\n", isUtf8 = true))
            else -> Result.failure(IOException("unreadable"))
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

    private lateinit var storage: LocalStorageManager

    private fun viewModel(openingMode: ViewMode = ViewMode.READER): MarkdownViewModel {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        storageScope = CoroutineScope(Dispatchers.IO + Job())
        val ds = PreferenceDataStoreFactory.create(scope = storageScope) {
            tempFolder.newFile("full_screen_switch.preferences_pb")
        }
        val parse = ParseMarkdownHeadingsUseCase()
        storage = LocalStorageManager(context, ds)
        // Each case says which mode its note opens in; the default opening mode is Hybrid.
        runBlocking { storage.setOpeningMode(openingMode) }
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

    private fun awaitTrue(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue(message, condition())
    }

    private fun moreActionsShown() =
        compose.onAllNodesWithContentDescription("More actions").fetchSemanticsNodes().isNotEmpty()

    private fun showMainScreen(vm: MarkdownViewModel) {
        compose.setContent {
            MaterialTheme {
                MainScreen(
                    viewModel = vm,
                    prompts = remember {
                        WelcomePromptsViewModel(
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
                    },
                    context = compose.activity,
                    renderer = MarkwonRenderer(compose.activity),
                    mermaidRenderer = NullMermaidRenderer,
                )
            }
        }
        compose.waitForIdle()
    }

    /** Flips the Settings switch titled [title], waits for [reached], leaves Settings and opens the note. */
    private fun switchOnAndOpenTheNote(vm: MarkdownViewModel, title: String, reached: () -> Boolean) {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(title).performScrollTo().performClick()
        awaitTrue("the switch never reached the ViewModel", reached)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() } // leave Settings
        compose.waitForIdle()
        vm.loadFile(note)
        awaitTrue("the note never finished loading") {
            vm.currentDocument.value?.uri == note && vm.fileLoadState.value == FileLoadState.Success
        }
        compose.waitForIdle()
    }

    @Test
    fun theSettingsSwitchReachesTheViewModelAndHidesTheReadersTopBar() {
        val vm = viewModel()
        showMainScreen(vm)
        assertEquals("precondition: the switch starts off", false, vm.fullScreenReading.value)

        switchOnAndOpenTheNote(vm, "Full-screen reading") { vm.fullScreenReading.value }
        assertTrue("the reader still shows the top bar with the switch on", !moreActionsShown())
        assertEquals("the Hybrid switch is its own", false, vm.fullScreenHybrid.value)
    }

    @Test
    fun theHybridSwitchReachesTheViewModelAndHidesTheTopBarInHybrid() {
        val vm = viewModel(openingMode = ViewMode.HYBRID)
        showMainScreen(vm)
        assertEquals("precondition: the switch starts off", false, vm.fullScreenHybrid.value)

        switchOnAndOpenTheNote(vm, "Full-screen Hybrid") { vm.fullScreenHybrid.value }
        assertEquals(ViewMode.HYBRID, vm.mode.value)
        assertTrue("Hybrid still shows the top bar with its switch on", !moreActionsShown())
        assertEquals("the reading switch is its own", false, vm.fullScreenReading.value)
        // The open file's line is one of the things above the text that full screen keeps.
        compose.onNodeWithTag(OPEN_FILE_CAPTION_TAG).assertExists()
    }

    /** How far the formatting bar's bottom row (Undo's height) ends above the screen's bottom edge, in px. */
    private fun undoGapToBottom(): Float {
        val root = compose.onRoot().fetchSemanticsNode()
        val undo = compose.onNodeWithContentDescription("Undo").fetchSemanticsNode()
        return root.size.height - (undo.positionInRoot.y + undo.size.height)
    }

    /** Hands the screen a navigation bar [NAV_BAR_PX] tall, shown or hidden, and a keyboard [imePx] tall. */
    private fun dispatchBars(navigationBarShown: Boolean, imePx: Int = 0) {
        val nav = Insets.of(0, 0, 0, NAV_BAR_PX)
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), if (navigationBarShown) nav else Insets.NONE)
            .setInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars(), nav)
            .setVisible(WindowInsetsCompat.Type.navigationBars(), navigationBarShown)
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imePx))
            .setVisible(WindowInsetsCompat.Type.ime(), imePx > 0)
            .build()
        val host: View = compose.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(host, insets) }
        compose.waitForIdle()
    }

    @Test
    fun fullScreenHybridPutsTheFormattingBarAtTheBottomEdgeAndOnTheKeyboard() {
        val vm = viewModel(openingMode = ViewMode.HYBRID)
        showMainScreen(vm)
        switchOnAndOpenTheNote(vm, "Full-screen Hybrid") { vm.fullScreenHybrid.value }
        assertEquals(ViewMode.HYBRID, vm.mode.value)
        assertEquals("the bar ends at the bottom edge", 0f, undoGapToBottom(), PX_TOLERANCE)

        dispatchBars(navigationBarShown = false)
        assertEquals("no room is kept for the hidden navigation bar", 0f, undoGapToBottom(), PX_TOLERANCE)
        dispatchBars(navigationBarShown = true)
        assertEquals("a swiped-in navigation bar does not move the bar", 0f, undoGapToBottom(), PX_TOLERANCE)
        dispatchBars(navigationBarShown = false, imePx = IME_PX)
        assertEquals("the bar rides on the keyboard", IME_PX.toFloat(), undoGapToBottom(), PX_TOLERANCE)
    }

    @Test
    fun theReadingSwitchLeavesHybridItsTopBar() {
        val vm = viewModel(openingMode = ViewMode.HYBRID)
        showMainScreen(vm)

        switchOnAndOpenTheNote(vm, "Full-screen reading") { vm.fullScreenReading.value }
        assertEquals(ViewMode.HYBRID, vm.mode.value)
        assertTrue("Hybrid lost its top bar to the reading switch", moreActionsShown())
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val POLL_MS = 20L
        const val NAV_BAR_PX = 48
        const val IME_PX = 200
        const val PX_TOLERANCE = 0.5f
    }
}
