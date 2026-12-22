// SPDX-License-Identifier: GPL-3.0-or-later

package com.pilcrowmd.ui.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.di.AppInfo
import com.pilcrowmd.di.Clock
import com.pilcrowmd.di.InstallSource
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.domain.usecase.ParseMarkdownHeadingsUseCase
import com.pilcrowmd.domain.usecase.SearchMarkdownUseCase
import com.pilcrowmd.rendering.MarkwonRenderer
import com.pilcrowmd.rendering.NullMermaidRenderer
import com.pilcrowmd.repository.FileRepository
import com.pilcrowmd.repository.FileText
import com.pilcrowmd.storage.LocalStorageManager
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.withAccentHue
import com.pilcrowmd.viewmodel.MarkdownViewModel
import com.pilcrowmd.viewmodel.WelcomePromptsViewModel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException
import kotlin.math.abs

/**
 * Settings > Theme > Hue through the real [MainScreen]: the slider reaches the ViewModel and the store,
 * the screen's accent turns with it, and Default puts 0 back. SettingsScreen alone hides the row unless
 * a hue is passed, so only this test fails if MainScreen stops wiring it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class MainScreenHueTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var storageScope: CoroutineScope
    private lateinit var storage: LocalStorageManager

    @After
    fun tearDown() {
        val storageJob = storageScope.coroutineContext.job
        storageJob.cancel()
        awaitTrue("the storage scope never settled") { storageJob.isCompleted }
    }

    private object NoFiles : FileRepository {
        override suspend fun readFile(uri: Uri): Result<FileText> = Result.failure(IOException("none"))
        override suspend fun saveFile(uri: Uri, content: String): Result<Unit> = Result.success(Unit)
        override suspend fun recoverPendingSaves() = Result.success(0)
        override suspend fun takePersistableUriPermission(uri: Uri) = Result.success(Unit)
        override suspend fun displayName(uri: Uri): String = "none.md"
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
            tempFolder.newFile("hue.preferences_pb")
        }
        storage = LocalStorageManager(context, ds)
        runBlocking { storage.setThemeMode(ThemeMode.DARK) } // a fixed theme, whatever the system's
        val parse = ParseMarkdownHeadingsUseCase()
        return MarkdownViewModel(
            repository = NoFiles,
            storage = storage,
            parseHeadingsUseCase = parse,
            searchUseCase = SearchMarkdownUseCase(parse),
            pdfExporter = mockk(relaxed = true),
            appInfo = object : AppInfo {
                override val versionName = "test"
            },
        )
    }

    private fun showSettings(vm: MarkdownViewModel) {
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
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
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

    private val slider = hasContentDescription("Hue")

    /** Pixels of [color] inside the Hue slider: its thumb, a disc in the accent, is most of them. */
    private fun sliderPixelsOf(color: Color): Int {
        compose.onNode(slider).performScrollTo()
        compose.waitForIdle()
        val bounds = compose.onNode(slider).fetchSemanticsNode().boundsInRoot
        val content = compose.activity.findViewById<View>(android.R.id.content)
        val image = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
        content.draw(Canvas(image))
        val target = color.toArgb()
        var count = 0
        for (y in bounds.top.toInt().coerceAtLeast(0) until bounds.bottom.toInt().coerceAtMost(image.height)) {
            for (x in bounds.left.toInt().coerceAtLeast(0) until bounds.right.toInt().coerceAtMost(image.width)) {
                if (near(image.getPixel(x, y), target)) count++
            }
        }
        return count
    }

    private fun near(a: Int, b: Int) = listOf(16, 8, 0).all { shift ->
        abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) <= CHANNEL_TOLERANCE
    }

    @Test
    fun theHueSliderTurnsTheAccentAndStoresTheHue() {
        val vm = viewModel()
        showSettings(vm)
        val turned = DarkColorScheme.withAccentHue(HUE).accent
        assertTrue("precondition: the thumb is not yet turned", sliderPixelsOf(turned) < THUMB_PIXELS)

        compose.onNode(slider).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(HUE.toFloat()) }
        awaitTrue("the hue never reached the store") { runBlocking { storage.accentHue.first() } == HUE }
        awaitTrue("the ViewModel never showed the hue") { vm.accentHue.value == HUE }
        compose.onNode(slider).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$HUE°"))
        assertTrue("the screen's accent did not turn", sliderPixelsOf(turned) >= THUMB_PIXELS)

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Hue, Default")))
            .performScrollTo()
            .performClick()
        awaitTrue("Default never stored 0") { runBlocking { storage.accentHue.first() } == 0 }
        awaitTrue("the ViewModel never went back to 0") { vm.accentHue.value == 0 }
    }

    private companion object {
        const val HUE = 200
        const val CHANNEL_TOLERANCE = 3
        const val THUMB_PIXELS = 1_000 // the 20dp disc inside the thumb's border is about 2,800 at xxhdpi
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
