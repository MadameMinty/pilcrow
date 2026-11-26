// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // The screen and the class of its actions.

package com.pilcrowmd.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.ui.theme.PilcrowSpacing
import com.pilcrowmd.ui.theme.mdColors

/** What the rows of [KeptAnnotationsScreen] do. Each list holds the documents' URIs. */
class KeptAnnotationsActions(
    /** Open the document with this URI, to read it with its annotations. */
    val onOpen: (String) -> Unit = {},
    /** The app lost access to the document with this URI: let the user pick the file again. */
    val onPickAgain: (String) -> Unit = {},
    val onSave: (List<String>) -> Unit = {},
    val onShare: (List<String>) -> Unit = {},
    val onDiscard: (List<String>) -> Unit = {},
)

/**
 * Every document whose annotations are kept in the app. A row opens its document; its buttons save,
 * share or discard its annotations as a whole; with two or more documents a first row does the same
 * for all (as one zip). A document in [withoutAccess] can no longer be opened by the app: its row
 * says so and asks for the file again. With no annotations at all, the screen says how to make one.
 */
@Composable
fun KeptAnnotationsScreen(
    documents: List<DocumentAnnotations>,
    modifier: Modifier = Modifier,
    withoutAccess: Set<String> = emptySet(),
    actions: KeptAnnotationsActions = KeptAnnotationsActions(),
    onBack: () -> Unit = {},
) {
    val c = mdColors()
    Column(modifier = modifier.background(c.primaryBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = PilcrowSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val back = stringResource(R.string.files_back)
            Tooltip(back) {
                IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = back,
                        tint = c.primaryText,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.annotations_title),
                color = c.primaryText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (documents.isEmpty()) {
                Text(stringResource(R.string.annotations_empty), color = c.primaryText, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.annotations_how_to, stringResource(R.string.annotation_annotate)),
                    color = c.secondaryText,
                    fontSize = 14.sp,
                )
            }
            if (documents.size > 1) {
                KeptRow(
                    label = stringResource(R.string.settings_annotations_all),
                    detail = documents.sumOf { it.annotations.size }.toString(),
                    uris = documents.map { it.uri },
                    actions = actions,
                    onClick = null,
                )
            }
            for (document in documents) {
                val lost = document.uri in withoutAccess
                KeptRow(
                    label = document.name,
                    detail = if (lost) {
                        stringResource(R.string.annotations_access_lost)
                    } else {
                        document.annotations.size.toString()
                    },
                    uris = listOf(document.uri),
                    actions = actions,
                    onClick = { if (lost) actions.onPickAgain(document.uri) else actions.onOpen(document.uri) },
                )
            }
        }
    }
}

/** One document (or all of them): its name, a line under it, and Save, Share, Discard. */
@Composable
private fun KeptRow(
    label: String,
    detail: String,
    uris: List<String>,
    actions: KeptAnnotationsActions,
    onClick: (() -> Unit)?,
) {
    val c = mdColors()
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(vertical = 8.dp),
        ) {
            Text(label, color = c.primaryText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = c.secondaryText, fontSize = 12.sp)
        }
        RowAction(Icons.Outlined.Save, stringResource(R.string.settings_annotations_save_of, label)) {
            actions.onSave(uris)
        }
        RowAction(Icons.Outlined.Share, stringResource(R.string.settings_annotations_share_of, label)) {
            actions.onShare(uris)
        }
        RowAction(Icons.Outlined.DeleteOutline, stringResource(R.string.settings_annotations_discard_of, label)) {
            actions.onDiscard(uris)
        }
    }
}

@Composable
private fun RowAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Tooltip(description) {
        IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) {
            Icon(icon, contentDescription = description, tint = mdColors().primaryText, modifier = Modifier.size(22.dp))
        }
    }
}
