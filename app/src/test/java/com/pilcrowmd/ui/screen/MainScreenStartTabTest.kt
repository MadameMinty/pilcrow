// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.di.Clock
import com.pilcrowmd.di.InstallSource
import com.pilcrowmd.domain.model.StartTab
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.rendering.MarkwonRenderer
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.storage.Favorite
import com.pilcrowmd.storage.FavoritesStore
import com.pilcrowmd.storage.LocalPanelTabStore
import com.pilcrowmd.storage.LocalStorageManager
import com.pilcrowmd.storage.PanelStart
import com.pilcrowmd.storage.PanelTabStore
import com.pilcrowmd.viewmodel.FilePanelViewModel
import com.pilcrowmd.viewmodel.MarkdownViewModel
import com.pilcrowmd.viewmodel.WelcomePromptsViewModel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

/** F61: the file panel starts on the tab "Tab selected at start" names, with the real [MainScreen] and store. */
@RunWith(RobolectricTestRunner::class)
class MainScreenStartTabTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var scope: CoroutineScope
    private lateinit var storage: LocalStorageManager
    private lateinit var tabs: LocalPanelTabStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        scope = CoroutineScope(Dispatchers.IO + Job())
        fun dataStore(name: String) = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("$name.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore("settings"))
        tabs = LocalPanelTabStore(context, dataStore("panel_tabs"))
    }

    @After
    fun tearDown() {
        val job = scope.coroutineContext.job
        job.cancel()
        awaitTrue("the storage scope never settled") { job.isCompleted }
    }

    private object NoFavorites : FavoritesStore {
        override val favorites: Flow<List<Favorite>> = flowOf(emptyList())
        override suspend fun add(uri: Uri, name: String, addedAt: Long) = Unit
        override suspend fun remove(uri: Uri) = Unit
    }

    private fun viewModel(): MarkdownViewModel {
        val parse = ParseMarkdownHeadingsUseCase()
        return MarkdownViewModel(
            repository = mockk(relaxed = true),
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
        )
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

    // Counts the starts: a new number composes a new screen with new ViewModels, nothing saved from the last.
    private var launches by mutableStateOf(0)

    private fun show(store: PanelTabStore = tabs) {
        compose.setContent {
            MaterialTheme {
                key(launches) {
                    MainScreen(
                        viewModel = remember { viewModel() },
                        prompts = remember { prompts() },
                        context = compose.activity,
                        renderer = remember { MarkwonRenderer(compose.activity) },
                        mermaidRenderer = NullMermaidRenderer,
                        filePanelEnabled = true,
                        filePanelViewModel = remember {
                            FilePanelViewModel(NoFavorites, mockk(relaxed = true), tabs = store)
                        },
                    )
                }
            }
        }
    }

    private fun tab(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun awaitPanel() = awaitTrue("the panel never showed") {
        compose.onAllNodesWithText("Vaults").fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertStartsOn(choice: StartTab, label: String) {
        runBlocking { tabs.setStartTab(choice) }
        show()
        awaitPanel()
        tab(label).assertIsSelected()
    }

    @Test
    fun recentByDefault() {
        show()
        awaitPanel()
        tab("Recent").assertIsSelected()
    }

    @Test
    fun recentWhenChosenWhateverTheLastTab() {
        runBlocking { tabs.saveLastTab("FAVORITES") }
        assertStartsOn(StartTab.RECENT, "Recent")
    }

    @Test
    fun favoritesWhenChosen() = assertStartsOn(StartTab.FAVORITES, "Favorites")

    @Test
    fun annotationsWhenChosen() = assertStartsOn(StartTab.ANNOTATIONS, "Annotations")

    @Test
    fun lastUsedIsRecentBeforeAnyTabWasSelected() = assertStartsOn(StartTab.LAST_USED, "Recent")

    @Test
    fun lastUsedStartsOnTheTabChangedTo() {
        assertStartsOn(StartTab.LAST_USED, "Recent")
        tab("Vaults").performClick()
        awaitTrue("the tab was never stored") { runBlocking { tabs.start.first() }.lastTab == "MY_FOLDERS" }

        launches++
        awaitTrue("the next start is not on Vaults") {
            compose.onAllNodes(hasText("Vaults") and isSelectable()).fetchSemanticsNodes().isNotEmpty() &&
                runCatching { tab("Vaults").assertIsSelected() }.isSuccess
        }
    }

    @Test
    fun noTabShowsUntilTheStoreAnswers() {
        val answer = MutableStateFlow<PanelStart?>(null)
        val saved = mutableListOf<String>()
        show(
            object : PanelTabStore {
                override val start: Flow<PanelStart> = answer.filterNotNull()
                override suspend fun setStartTab(choice: StartTab) = Unit
                override suspend fun saveLastTab(name: String) {
                    saved += name
                }
            },
        )
        compose.waitForIdle()
        compose.onAllNodesWithText("Recent").assertCountEquals(0)
        assertEquals("nothing is the last tab yet", emptyList<String>(), saved)

        answer.value = PanelStart(StartTab.FAVORITES)
        awaitPanel()
        tab("Favorites").assertIsSelected()
        assertEquals(listOf("FAVORITES"), saved)
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 10_000L
        const val POLL_MS = 20L
    }
}
