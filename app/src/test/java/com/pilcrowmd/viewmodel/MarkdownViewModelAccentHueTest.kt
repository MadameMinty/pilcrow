// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.export.PdfExporter
import com.pilcrowmd.repository.FileRepository
import com.pilcrowmd.repository.FileText
import com.pilcrowmd.storage.LocalStorageManager
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Settings > Theme > Hue: while the slider moves the hue shows at once and is not stored; let go, it is
 * stored and stays shown, with no step back to the old hue in between.
 */
@RunWith(RobolectricTestRunner::class)
class MarkdownViewModelAccentHueTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storage: LocalStorageManager
    private lateinit var storageScope: CoroutineScope

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        storageScope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore = PreferenceDataStoreFactory.create(scope = storageScope) {
            tempFolder.newFile("accent_hue_vm_test.preferences_pb")
        }
        storage = LocalStorageManager(context, dataStore)
    }

    @After
    fun tearDown() {
        storageScope.cancel()
    }

    private object OneNote : FileRepository {
        override suspend fun readFile(uri: Uri) =
            Result.success(FileText("# Note\n\nText.[^1]\n\n[^1]: A note.\n", isUtf8 = true))
        override suspend fun saveFile(uri: Uri, content: String): Result<Unit> = Result.success(Unit)
        override suspend fun recoverPendingSaves() = Result.success(0)
        override suspend fun takePersistableUriPermission(uri: Uri): Result<Unit> = Result.success(Unit)
        override suspend fun displayName(uri: Uri): String = "doc.md"
        override fun hasPersistedPermission(uri: Uri): Boolean = true
        override fun hasPersistedWritePermission(uri: Uri): Boolean = true
        override suspend fun strandedSlots() = Result.success(emptyList<com.pilcrowmd.repository.StrandedSlot>())
        override suspend fun saveStrandedSlotToTarget(slotKey: String, targetUri: Uri) = Result.success(Unit)
        override suspend fun discardSlot(key: String) = Result.success(Unit)
    }

    private val exporter: PdfExporter = mockk(relaxed = true)

    private fun vm(): MarkdownViewModel {
        val parseHeadings = ParseMarkdownHeadingsUseCase()
        return MarkdownViewModel(
            repository = OneNote,
            storage = storage,
            parseHeadingsUseCase = parseHeadings,
            searchUseCase = SearchMarkdownUseCase(parseHeadings),
            pdfExporter = exporter,
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
        )
    }

    /** Polls [actual] while idling the main looper, as the other ViewModel tests do. */
    private fun <T> awaitValue(expected: T, message: String, actual: () -> T) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (actual() == expected) return
            Thread.sleep(10L)
        }
        assertEquals(message, expected, actual())
    }

    @Test
    fun `a moving slider shows the hue without storing it`() {
        val vm = vm()
        vm.previewAccentHue(120)
        awaitValue(120, "shown at once") { vm.accentHue.value }
        assertEquals("not stored", 0, runBlocking { storage.accentHue.first() })
    }

    @Test
    fun `let go, the hue is stored and stays shown`() {
        val vm = vm()
        val seen = mutableListOf<Int>()
        vm.previewAccentHue(200)
        awaitValue(200, "shown while moving") { vm.accentHue.value }
        val watcher = CoroutineScope(Dispatchers.Main.immediate + Job())
        watcher.launch { vm.accentHue.collect { seen += it } }
        vm.setAccentHue(210)
        awaitValue(210, "stored") { runBlocking { storage.accentHue.first() } }
        awaitValue(210, "still shown") { vm.accentHue.value }
        repeat(5) { shadowOf(Looper.getMainLooper()).idle() }
        watcher.cancel()
        assertEquals("never back to the old hue", emptyList<Int>(), seen.filter { it != 200 && it != 210 })
    }

    @Test
    fun `two hues chosen before the first is stored show only those two`() {
        val vm = vm()
        val seen = mutableListOf<Int>()
        val watcher = CoroutineScope(Dispatchers.Main.immediate + Job())
        vm.setAccentHue(100)
        watcher.launch { vm.accentHue.collect { seen += it } }
        vm.setAccentHue(0) // back to the old stored hue while 100's write may still be pending
        awaitValue(0, "stored") { runBlocking { storage.accentHue.first() } }
        repeat(5) { shadowOf(Looper.getMainLooper()).idle() }
        watcher.cancel()
        assertEquals("never 100 again after 0", 0, seen.last())
        assertEquals("no step back to 100", emptyList<Int>(), seen.dropWhile { it != 0 }.filter { it != 0 })
    }

    @Test
    fun `the PDF export gets the stored hue`() {
        val vm = vm()
        val note = Uri.parse("content://t/note.md")
        vm.loadFile(note)
        awaitValue(note, "the note loaded") { vm.currentDocument.value?.uri }
        vm.setAccentHue(90)
        awaitValue(90, "stored") { runBlocking { storage.accentHue.first() } }

        vm.exportPdf(Uri.parse("content://t/out.pdf"), systemDark = false)

        verify(timeout = 5_000L) {
            exporter.exportToUri(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), 90)
        }
    }

    @Test
    fun `a value outside one turn is kept within it`() {
        val vm = vm()
        vm.setAccentHue(-30)
        awaitValue(330, "stored within one turn") { runBlocking { storage.accentHue.first() } }
        assertEquals(330, vm.accentHue.value)
    }
}
