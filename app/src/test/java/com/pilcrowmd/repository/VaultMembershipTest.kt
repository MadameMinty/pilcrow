// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.repository

import android.net.Uri
import android.provider.DocumentsContract
import com.pilcrowmd.domain.folders.SeenRecord
import com.pilcrowmd.storage.FileAliases
import com.pilcrowmd.storage.NoteMarksStore
import com.pilcrowmd.storage.fileKey
import com.pilcrowmd.storage.mediaRowKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** F64: the vaults that hold a file, found without listing one. */
@RunWith(RobolectricTestRunner::class)
class VaultMembershipTest {

    private val storage = "com.android.externalstorage.documents"
    private val cloud = "com.example.cloud"

    private fun tree(authority: String, id: String): Uri = DocumentsContract.buildTreeDocumentUri(authority, id)

    private fun file(authority: String, id: String): Uri = DocumentsContract.buildDocumentUri(authority, id)

    private val notes = tree(storage, "primary:Notes")
    private val work = tree(storage, "primary:Notes/Work")
    private val card = tree(storage, "1A2B-3C4D:")
    private val drive = tree(cloud, "root")
    private val shared = tree(cloud, "shared")

    /** By vault, the document IDs of its last listing. */
    private val listed = mutableMapOf<Uri, Set<String>>()
    private val aliases = mutableMapOf<Uri, Set<String>>()
    private val contexts = mutableMapOf<Uri, NoteFolderContext>()

    /** Every file whose provider was asked for its folder. */
    private val asked = mutableListOf<Uri>()

    private val marks = object : NoteMarksStore {
        override suspend fun get(treeUri: Uri): Map<String, SeenRecord>? = listed[treeUri]
            ?.associateWith { SeenRecord(1L, 1L, isNew = false, newSince = null, updatedSince = null) }

        override suspend fun put(treeUri: Uri, records: Map<String, SeenRecord>) = error("read only")

        override suspend fun drop(treeUri: Uri) = error("read only")
    }

    private val membership = VaultMembership(
        FileAliases { uri -> aliases[uri].orEmpty() },
        marks,
        folderFor = { uri -> contexts[uri].also { asked += uri } },
    )

    private fun vaultsOf(uri: Uri, vararg trees: Uri): Set<Uri> = runBlocking {
        membership.vaultsOf(uri, trees.map { NotesFolder(it, "$it", null, available = true) })
    }

    @Test
    fun aDeviceFileIsPlacedByItsPathInEveryVaultAroundIt() {
        val all = arrayOf(notes, work, card, drive)
        assertEquals(setOf(notes, work), vaultsOf(file(storage, "primary:Notes/Work/a.md"), *all))
        assertEquals(setOf(notes), vaultsOf(file(storage, "primary:Notes/a.md"), *all))
        assertEquals(setOf(card), vaultsOf(file(storage, "1A2B-3C4D:deep/a.md"), *all))
        assertEquals(emptySet<Uri>(), vaultsOf(file(storage, "primary:Notes 2/a.md"), *all))
        val fromTheOuterVault = DocumentsContract.buildDocumentUriUsingTree(notes, "primary:Notes/Work/a.md")
        assertEquals(setOf(notes, work), vaultsOf(fromTheOuterVault, *all))
        assertEquals("no provider is asked", emptyList<Uri>(), asked)
    }

    @Test
    fun aMediaPickerFileIsPlacedByItsAlias() {
        val media = file("com.android.providers.media.documents", "document:112")
        aliases[media] = setOf(mediaRowKey(112), fileKey(file(storage, "primary:Notes/a.md")))
        assertEquals(setOf(notes), vaultsOf(media, notes, work, drive))
    }

    @Test
    fun aDownloadsFileWithAPathIsPlacedByIt() {
        val downloads = "com.android.providers.downloads.documents"
        val vault = tree(storage, "primary:Download/Notes")
        assertEquals(setOf(vault), vaultsOf(file(downloads, "raw:/storage/emulated/0/Download/Notes/a.md"), vault))
        assertEquals(setOf(card), vaultsOf(file(downloads, "raw:/storage/1A2B-3C4D/a.md"), vault, card))
        assertEquals(emptySet<Uri>(), vaultsOf(file(downloads, "msf:7"), vault))
    }

    @Test
    fun aCloudFileIsPlacedByTheLastListingsWithoutAskingTheProvider() {
        listed[drive] = setOf("a", "b")
        listed[shared] = setOf("b", "c")
        assertEquals(setOf(drive), vaultsOf(file(cloud, "a"), drive, shared, notes))
        assertEquals(setOf(drive, shared), vaultsOf(file(cloud, "b"), drive, shared, notes))
        assertEquals(emptyList<Uri>(), asked)
    }

    @Test
    fun aFileOfAnotherProviderIsNotInACloudVaultWithTheSameId() {
        listed[drive] = setOf("a")
        assertEquals(emptySet<Uri>(), vaultsOf(file("com.example.other", "a"), drive))
    }

    @Test
    fun aCloudFileOpenedFromAVaultIsInIt() {
        listed[drive] = setOf("a")
        listed[shared] = setOf("a2")
        val note = DocumentsContract.buildDocumentUriUsingTree(shared, "fresh")
        assertEquals(setOf(shared), vaultsOf(note, drive, shared))
        assertEquals(emptyList<Uri>(), asked)
    }

    @Test
    fun aCloudFileInNoListingIsAskedOfItsProviderWithTheVaultsInside() {
        val uri = file(cloud, "deep")
        contexts[uri] = NoteFolderContext(drive, "root", listOf("root", "shared"))
        assertEquals(setOf(drive, shared), vaultsOf(uri, drive, shared))
        assertEquals(listOf(uri), asked)
    }

    @Test
    fun anAnswerIsKeptUntilTheVaultsChangeAndNoneOnlyUntilARefresh() {
        val held = file(cloud, "held")
        val lost = file(cloud, "lost")
        contexts[held] = NoteFolderContext(drive, "root", listOf("root"))
        repeat(2) {
            assertEquals(setOf(drive), vaultsOf(held, drive))
            assertEquals(emptySet<Uri>(), vaultsOf(lost, drive))
        }
        assertEquals(listOf(held, lost), asked)

        membership.refresh()
        listed[drive] = setOf("lost")
        assertEquals(setOf(drive), vaultsOf(held, drive))
        assertEquals(setOf(drive), vaultsOf(lost, drive))
        assertEquals(listOf(held, lost), asked)

        assertEquals("drive was removed", emptySet<Uri>(), vaultsOf(lost, notes))
    }

    @Test
    fun aUriThatIsNoDocumentIsInNoVault() {
        assertEquals(emptySet<Uri>(), vaultsOf(Uri.parse("file:///sdcard/Notes/a.md"), notes, drive))
    }
}
