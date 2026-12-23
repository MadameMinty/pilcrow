// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.content.Context
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.CUSTOM_FONT_ID
import com.pilcrowmd.ui.theme.CodeFonts
import com.pilcrowmd.ui.theme.FontKind
import com.pilcrowmd.ui.theme.FontSets
import com.pilcrowmd.ui.theme.drawsCodeLigatures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A font file the user picks is copied into the app, named after the file, selected, and drawn; a
 * file that is not a font changes nothing. Native graphics, so a file is really parsed as a font.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomFontImportTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var storage: LocalStorageManager
    private lateinit var scope: CoroutineScope

    @Before
    fun setup() {
        scope = CoroutineScope(Dispatchers.IO + Job())
        storage = LocalStorageManager(
            context,
            PreferenceDataStoreFactory.create(scope = scope) { tempFolder.newFile("fonts.preferences_pb") },
        )
    }

    @After
    fun tearDown() = scope.cancel()

    /** A real font in a file of the user's, as a picker would hand it over. */
    private fun fontFile(name: String): Uri {
        val file = tempFolder.newFile(name)
        context.resources.openRawResource(R.font.ibm_plex_mono_regular).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return Uri.fromFile(file)
    }

    @Test
    fun `a picked code font is copied, named after its file, selected and drawn`() = runBlocking {
        assertNull(storage.customFont(FontKind.CODE).first())
        assertTrue(storage.importCustomFont(FontKind.CODE, fontFile("My Mono.ttf")))

        val font = storage.customFont(FontKind.CODE).first()!!
        assertEquals("My Mono", font.name)
        assertTrue("copied into the app", File(font.path).startsWith(context.filesDir))
        assertEquals(CUSTOM_FONT_ID, storage.codeFontId.first())
        assertEquals("the reading font stays", "source", storage.fontSetId.first())
        assertNull("the other choice has no file", storage.customFont(FontKind.READING).first())

        val set = FontSets.of(storage.fontSetId.first(), storage.codeFontId.first(), customCode = font)
        assertTrue("the ligature setting stays live", set.drawsCodeLigatures(stored = true))
        assertEquals(font.path, set.monoFile)
        val bundled = ResourcesCompat.getFont(context, CodeFonts.DEFAULT.regular)
        assertNotNull(set.monoTypeface(context))
        assertNotEquals("the file's typeface, not the bundled one", bundled, set.monoTypeface(context))
    }

    @Test
    fun `picking again replaces the file`() = runBlocking {
        storage.importCustomFont(FontKind.READING, fontFile("First.ttf"))
        val first = storage.customFont(FontKind.READING).first()!!
        Thread.sleep(2) // The copy is named by the clock.
        storage.importCustomFont(FontKind.READING, fontFile("Second.otf"))
        val second = storage.customFont(FontKind.READING).first()!!

        assertEquals("Second", second.name)
        assertNotEquals("a new path, so everything keyed by it redraws", first.path, second.path)
        assertEquals(CUSTOM_FONT_ID, storage.fontSetId.first())
    }

    @Test
    fun `a file that is not a font is refused and changes nothing`() = runBlocking {
        val notAFont = tempFolder.newFile("notes.ttf").apply { writeText("# Not a font") }
        assertFalse(storage.importCustomFont(FontKind.READING, Uri.fromFile(notAFont)))
        assertNull(storage.customFont(FontKind.READING).first())
        assertEquals("source", storage.fontSetId.first())
        assertEquals(emptyList<String>(), File(context.filesDir, "fonts").list().orEmpty().toList())
    }

    @Test
    fun `a custom choice with no file draws the default font`() = runBlocking {
        storage.saveFontSetId(CUSTOM_FONT_ID)
        assertNull(storage.customFont(FontKind.READING).first())
        val set = FontSets.of(storage.fontSetId.first(), storage.codeFontId.first(), customReading = null)
        assertEquals(FontSets.DEFAULT.readingRegular, set.readingRegular)
        assertNull(set.readingFile)
    }
}
