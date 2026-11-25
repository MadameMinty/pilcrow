// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.repository

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Sharing an annotation file, and learning that it went somewhere: Android tells a share sheet's
 * caller which target was picked only through a broadcast, so [AnnotationShareReceiver] passes the
 * share's token on here. Backing out of the sheet sends nothing. A pick reported after the process
 * was restarted finds no listener; the annotations then simply stay.
 */
object AnnotationShares {

    private const val EXTRA_TOKEN = "com.pilcrowmd.extra.ANNOTATION_SHARE_TOKEN"
    private const val BUFFERED = 16
    private val _chosen = MutableSharedFlow<String>(extraBufferCapacity = BUFFERED)

    /** The token of each share whose sheet reported a pick. */
    val chosen: SharedFlow<String> = _chosen.asSharedFlow()

    /** The share sheet for [file]; a pick in it reports [token]. */
    fun chooser(context: Context, file: ExportedFile, token: String): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType(file.mimeType)
            .putExtra(Intent.EXTRA_STREAM, file.uri)
            .putExtra(Intent.EXTRA_TITLE, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The grant travels with the clip, and the sheet shows the file's name from it.
        send.clipData = ClipData.newUri(context.contentResolver, file.name, file.uri)
        val picked = Intent(context, AnnotationShareReceiver::class.java).putExtra(EXTRA_TOKEN, token)
        val callback = PendingIntent.getBroadcast(
            context,
            token.hashCode(),
            picked,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Intent.createChooser(send, null, callback.intentSender)
    }

    internal fun report(intent: Intent) {
        intent.getStringExtra(EXTRA_TOKEN)?.let(_chosen::tryEmit)
    }
}

/** Receives the share sheet's "a target was picked" for an annotation file. Not exported. */
class AnnotationShareReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AnnotationShares.report(intent)
}
