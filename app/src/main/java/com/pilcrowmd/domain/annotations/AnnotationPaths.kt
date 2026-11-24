// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.domain.annotations

/**
 * Where a document is on the device's storage, read from its document ID alone, so a saved
 * annotation file can link to its source with a relative path. Only IDs whose shape is documented
 * are read (as `DocumentFolders`); anything else (a cloud provider, a Downloads `msf:` ID) is unknown.
 */
object AnnotationPaths {

    const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
    const val DOWNLOADS = "com.android.providers.downloads.documents"

    private const val RAW_PREFIX = "raw:"
    private const val PRIMARY = "primary"
    private const val PRIMARY_ROOT = "/storage/emulated/0/"
    private const val STORAGE_ROOT = "/storage/"

    /**
     * The path of the document as segments from the storage volume down to the file name:
     * `primary:Documents/stuff/features.md` gives `[primary, Documents, stuff, features.md]`. Null
     * when the ID does not say.
     */
    fun segments(authority: String?, documentId: String): List<String>? = when (authority) {
        EXTERNAL_STORAGE -> {
            val volume = documentId.substringBefore(':', "")
            val path = documentId.substringAfter(':', "")
            if (volume.isEmpty()) null else clean(listOf(volume) + path.split('/'))
        }
        DOWNLOADS -> rawSegments(documentId)
        else -> null
    }

    /** `raw:/storage/emulated/0/Download/x.md` is on the primary volume; `raw:/storage/1234-ABCD/x.md` on that card. */
    private fun rawSegments(documentId: String): List<String>? {
        if (!documentId.startsWith(RAW_PREFIX)) return null
        val path = documentId.removePrefix(RAW_PREFIX)
        return when {
            path.startsWith(PRIMARY_ROOT) -> clean(listOf(PRIMARY) + path.removePrefix(PRIMARY_ROOT).split('/'))
            path.startsWith(STORAGE_ROOT) -> clean(path.removePrefix(STORAGE_ROOT).split('/'))
            else -> null
        }
    }

    /** At least a volume and a file name, and no empty or dot segment that would bend a relative path. */
    private fun clean(segments: List<String>): List<String>? =
        segments.takeIf { it.size >= 2 && it.none { s -> s.isEmpty() || s == "." || s == ".." } }

    /**
     * How an annotation file at [target] names its source at [source]: a relative path when both are
     * known and on one volume, else null (the caller then uses the bare file name).
     */
    fun link(source: List<String>?, target: List<String>?): String? {
        if (source == null || target == null || source.first() != target.first()) return null
        return AnnotationExport.relativePath(target.dropLast(1), source)
    }
}
