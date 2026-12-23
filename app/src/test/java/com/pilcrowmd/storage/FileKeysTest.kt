// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.storage

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** F64: starred and annotated files are matched by file, as [FavoriteSet] does. */
@RunWith(RobolectricTestRunner::class)
class FileKeysTest {

    private val picked = Uri.parse("content://com.android.externalstorage.documents/document/primary%3ANotes%2Fa.md")
    private val inFolder = Uri.parse(
        "content://com.android.externalstorage.documents/tree/primary%3ANotes/document/primary%3ANotes%2Fa.md",
    )
    private val media = Uri.parse("content://com.android.providers.media.documents/document/document%3A112")
    private val other = Uri.parse("content://com.android.externalstorage.documents/document/primary%3ANotes%2Fb.md")

    @Test
    fun aFileIsInUnderAnyOfItsUris() {
        val keys = FileKeys(listOf(picked), FileAliases { if (it == picked) setOf(mediaRowKey(112)) else emptySet() })
        for (uri in listOf(picked, inFolder, media)) assertTrue("$uri", uri in keys)
        assertFalse(other in keys)
        assertFalse(picked in FileKeys())
    }

    @Test
    fun itAgreesWithTheFavoriteSet() {
        val aliases = FileAliases { if (it == media) setOf(fileKey(inFolder)) else emptySet() }
        val uris = listOf(picked, inFolder, media, other)
        for (starred in uris) {
            val set = FavoriteSet(listOf(starred), aliases::aliasesOf)
            val keys = FileKeys(listOf(starred), aliases)
            for (asked in uris) assertEquals("$starred, $asked", asked in set, asked in keys)
        }
    }

    @Test
    fun aliasesAreAskedOnceUntilForgotten() {
        var asked = 0
        val aliases = CachedAliases {
            asked++
            emptySet()
        }
        repeat(2) { aliases.aliasesOf(picked) }
        assertEquals(1, asked)
        aliases.forget()
        aliases.aliasesOf(picked)
        assertEquals(2, asked)
    }
}
