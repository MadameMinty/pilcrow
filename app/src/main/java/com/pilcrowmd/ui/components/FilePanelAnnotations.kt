// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // The tab and the class of its actions.

package com.pilcrowmd.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.ui.theme.sourceSerif4Family
import kotlinx.coroutines.launch

/** What the rows of [AnnotationsTab] do. Each list holds the documents' URIs. */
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
 * Hedera: the file panel's Annotations tab, every document whose annotations are kept in the app. A
 * row opens its document; its buttons save, share or discard its annotations as a whole; with two or
 * more documents a first row does the same for all (as one zip). A document in [withoutAccess] can no
 * longer be opened by the app: its row says so and asks for the file again. With no annotations at
 * all, the tab says how to make one, in the look of the panel's other empty tabs.
 */
@Composable
fun AnnotationsTab(
    documents: List<DocumentAnnotations>,
    modifier: Modifier = Modifier,
    withoutAccess: Set<String> = emptySet(),
    actions: KeptAnnotationsActions = KeptAnnotationsActions(),
) {
    if (documents.isEmpty()) {
        AnnotationsEmpty(modifier)
        return
    }
    // Only the documents that pass the tab's filter, also for the first row: it acts on what is shown.
    val filtered = LocalFilteredList.current
    val shown = filtered(documents) { it.uri }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    OnNewFilter { moved -> if (moved) scope.launch { scroll.scrollTo(0) } }
    Column(modifier = modifier.verticalScroll(scroll)) {
        if (filtered != null && shown.isEmpty()) FilteredEmpty(filtered, emptyList())
        if (shown.size > 1) {
            KeptRow(
                label = stringResource(R.string.settings_annotations_all),
                detail = shown.sumOf { it.annotations.size }.toString(),
                uris = shown.map { it.uri },
                actions = actions,
                onClick = null,
            )
        }
        for (document in shown) {
            val lost = document.uri in withoutAccess
            KeptRow(
                label = document.name,
                detail = if (lost) {
                    stringResource(R.string.annotations_access_lost)
                } else {
                    document.annotations.size.toString()
                },
                uris = listOf(document.uri),
                match = filtered?.matchOf(document.uri),
                actions = actions,
                onClick = { if (lost) actions.onPickAgain(document.uri) else actions.onOpen(document.uri) },
            )
        }
    }
}

/** The empty tab: its icon in the accent, the main line, and how to make an annotation, as on EmptyTab. */
@Composable
private fun AnnotationsEmpty(modifier: Modifier) {
    val c = mdColors()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = FilePanelTab.ANNOTATIONS.icon,
            contentDescription = null,
            tint = c.accent.copy(alpha = EmptyFade.ICON),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.annotations_empty),
            color = c.primaryText.copy(alpha = EmptyFade.MAIN),
            fontFamily = sourceSerif4Family,
            fontSize = 20.sp,
            lineHeight = 27.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.annotations_how_to, stringResource(R.string.annotation_annotate)),
            color = c.primaryText.copy(alpha = c.readableAlpha(EmptyFade.SECOND)),
            fontFamily = sourceSerif4Family,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** One document (or all of them), as a panel row: its name, a line under it, and Save, Share, Discard. */
@Suppress("LongParameterList") // The row's parts, each a plain value.
@Composable
private fun KeptRow(
    label: String,
    detail: String,
    uris: List<String>,
    actions: KeptAnnotationsActions,
    onClick: (() -> Unit)?,
    match: IntRange? = null,
) {
    val c = mdColors()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Comment,
                contentDescription = null,
                tint = c.secondaryText,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = marked(label, match, c.searchHighlight),
                    color = c.primaryText,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(detail, color = c.secondaryText, fontSize = 12.sp)
            }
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
    ButtonName(description) {
        IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) {
            Icon(icon, contentDescription = description, tint = mdColors().primaryText, modifier = Modifier.size(22.dp))
        }
    }
}
