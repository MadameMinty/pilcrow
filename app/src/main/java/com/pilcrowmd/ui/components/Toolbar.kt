// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Toc
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.domain.model.ViewMode
import com.pilcrowmd.ui.theme.DISABLED_ACTION_ALPHA
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.PilcrowSpacing
import com.pilcrowmd.ui.theme.mdColors
import com.pilcrowmd.ui.theme.withAccentHue

/**
 * Top toolbar (49dp: a 48dp row plus a 1px bottom border, toolbarBorder token). The row is 48dp so the
 * Read/Edit switch's 48dp touch area lies inside the bar; Compose does not route a tap outside a parent.
 *
 * Left: one mode button: a tap goes to Edit from Read and to Read from Edit or Hybrid; a long press to the
 * mode a tap does not reach (Hybrid from Read or Edit, Edit from Hybrid).
 * Right: Search, Contents, then explicit Save (Edit and Hybrid; no auto-save) or PDF export (Read mode
 * only), Undo/Redo (Edit and Hybrid), overflow and Close. Opening/switching a file is done from the
 * Home screen: the folder icon was removed so the remaining actions can hit a 42dp touch target
 * within phone width; Close returns to Home, where Open lives.
 */
@Suppress("LongParameterList", "CyclomaticComplexMethod") // one callback per toolbar action, each optional
@Composable
fun PilcrowToolbar(
    modifier: Modifier = Modifier,
    currentMode: ViewMode = ViewMode.READER,
    onModeSelected: (ViewMode) -> Unit = {},
    onSave: () -> Unit = {},
    onSaveACopy: () -> Unit = {},
    onClose: () -> Unit = {},
    onSearch: () -> Unit = {},
    onTOC: () -> Unit = {},
    // Opens the list of annotations (Read mode only); greyed out while there are none. No button when null.
    onAnnotations: (() -> Unit)? = null,
    annotationsEnabled: Boolean = false,
    // A tap on the greyed-out annotations button. Null: the button is disabled while greyed out.
    onAnnotationsUnavailable: (() -> Unit)? = null,
    // Hints shown under the mode button and under the annotations button ([HintPopup]). Null: none.
    modeHint: (@Composable () -> Unit)? = null,
    annotationsHint: (@Composable () -> Unit)? = null,
    onExportPdf: () -> Unit = {},
    isSaving: Boolean = false,
    // GitHub #19: Save is greyed out while there is nothing to save, Undo and Redo while there is no step.
    saveEnabled: Boolean = true,
    // GitHub #12 (a): the open document has unsaved edits (the state that ends the file name in "*").
    unsaved: Boolean = false,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    undoRedo: UndoRedoState = UndoRedoState(canUndo = true, canRedo = true),
    // Non-null only for .txt documents; the label reflects the mode to switch TO.
    plainToggleLabel: String? = null,
    onTogglePlainView: () -> Unit = {},
    // Opens the open document's statistics; no menu item when null.
    onShowStatistics: (() -> Unit)? = null,
    // F65: asks which mode the open file opens in; no menu item when null.
    onOpenIn: (() -> Unit)? = null,
    // M-93: present only when a folder grant would show the note's pictures.
    onShowFolderPictures: (() -> Unit)? = null,
    // M-162b: opens the Files screen; no menu item when null.
    onOpenFiles: (() -> Unit)? = null,
    // Opens Settings over the document; no menu item when null.
    onOpenSettings: (() -> Unit)? = null,
    // S8-A43: told when the ⋮ menu opens or closes, so full-screen reading keeps the bar while it is open.
    onMenuOpenChanged: (Boolean) -> Unit = {},
    // S8-A142 T6: the Favorites star, Read mode only. Null: no star (file panel off, or a file with no
    // place on the device yet). True: the open file is in Favorites.
    starred: Boolean? = null,
    onToggleStar: () -> Unit = {},
    // S8-A144 T11: the Files button at the start of the bar, a tablet in portrait only. Null: no button.
    // [panelShown] is whether the panel is beside the document now; the button then hides it.
    panelShown: Boolean = false,
    onTogglePanel: (() -> Unit)? = null,
) {
    val c = mdColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(49.dp)
            .background(c.primaryBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = PilcrowSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // One mode button (left): shows the action, not the state. Read offers Edit, Edit offers
            // Hybrid, Hybrid offers Read; long-press shows the same word.
            Row(verticalAlignment = Alignment.CenterVertically) {
                PanelAction(panelShown = panelShown, onToggle = onTogglePanel)
                Box {
                    ModeButton(currentMode = currentMode, onModeSelected = onModeSelected)
                    modeHint?.invoke()
                }
            }

            // Actions (right): Search + Contents, then Save (Edit only) or PDF export (Read only), Undo + Redo,
            // overflow, Close.
            // Icons are 22dp glyphs (PDF export 24dp so its "PDF" lettering stays legible) inside 42dp
            // touch targets (glyph bumped from 18dp so the icons read visibly larger; target
            // stays 42dp). The Open folder icon was removed (open from Home) so the full
            // set fits on a phone width with a 42dp tap target and Close (X) is pinned at the far right.
            // Search and TOC now work in both READER and EDITOR modes.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (starred != null && currentMode == ViewMode.READER) {
                    StarAction(starred = starred, onToggle = onToggleStar, enabled = !isSaving)
                }
                ActionIcon(
                    icon = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.toolbar_search),
                    onClick = onSearch,
                    enabled = !isSaving,
                )
                ActionIcon(
                    icon = Icons.AutoMirrored.Outlined.Toc,
                    contentDescription = stringResource(R.string.toolbar_contents),
                    onClick = onTOC,
                    enabled = !isSaving,
                )
                if (onAnnotations != null && currentMode == ViewMode.READER) {
                    // With none yet, the button looks greyed out; where a tap on it is answered, it stays live.
                    val explains = !annotationsEnabled && onAnnotationsUnavailable != null
                    Box {
                        ActionIcon(
                            icon = Icons.AutoMirrored.Outlined.Comment,
                            contentDescription = stringResource(R.string.toolbar_annotations),
                            onClick = if (explains) onAnnotationsUnavailable!! else onAnnotations,
                            enabled = !isSaving && (annotationsEnabled || explains),
                            dimmed = !annotationsEnabled,
                        )
                        annotationsHint?.invoke()
                    }
                }
                // Save (Edit and Hybrid). "Save a copy" stays in the overflow menu in every mode.
                if (currentMode.isEditing) {
                    ActionIcon(
                        icon = Icons.Outlined.Save,
                        contentDescription = when {
                            isSaving -> stringResource(R.string.toolbar_saving)
                            unsaved -> stringResource(R.string.toolbar_save_unsaved)
                            else -> stringResource(R.string.toolbar_save)
                        },
                        onClick = onSave,
                        enabled = !isSaving && saveEnabled,
                        // GitHub #12 (a): unsaved edits show in the accent, in every theme.
                        tint = when {
                            isSaving -> c.secondaryText
                            unsaved -> c.accent
                            else -> c.primaryText
                        },
                    )
                }
                // PDF export button (preview mode only) — custom PDF icon with accent badge.
                if (currentMode == ViewMode.READER) {
                    PdfExportActionIcon(
                        onClick = onExportPdf,
                        enabled = !isSaving,
                    )
                }
                // Undo button (editor mode only, if onUndo is provided)
                if (onUndo != null) {
                    ActionIcon(
                        icon = Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = stringResource(R.string.toolbar_undo),
                        onClick = onUndo,
                        enabled = undoRedo.canUndo,
                    )
                }
                // Redo button (editor mode only, if onRedo is provided)
                if (onRedo != null) {
                    ActionIcon(
                        icon = Icons.AutoMirrored.Outlined.Redo,
                        contentDescription = stringResource(R.string.toolbar_redo),
                        onClick = onRedo,
                        enabled = undoRedo.canRedo,
                    )
                }
                // Overflow menu (⋮) — hosts "Save a copy" + the .txt render toggle. Sits left of Close.
                OverflowMenu(
                    onSaveACopy = onSaveACopy,
                    enabled = !isSaving,
                    plainToggleLabel = plainToggleLabel,
                    onTogglePlainView = onTogglePlainView,
                    onShowStatistics = onShowStatistics,
                    onOpenIn = onOpenIn,
                    onShowFolderPictures = onShowFolderPictures,
                    onOpenFiles = onOpenFiles,
                    onOpenSettings = onOpenSettings,
                    onOpenChanged = onMenuOpenChanged,
                )
                // Close (X) — always the rightmost action.
                ActionIcon(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.toolbar_close_file),
                    onClick = onClose,
                    enabled = !isSaving,
                    tint = c.secondaryText,
                )
            }
        }

        // 1px bottom border (toolbarBorder token, Safeguard 4)
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(c.toolbarBorder),
        )
    }
}

/**
 * S8-A144 T11: the Files button at the start of the bar: shows the file panel beside the open file, or
 * hides it again, and says which in its label. Nothing when [onToggle] is null. In the accent while the
 * panel is shown. Never disabled, not even during a save: it touches no file, as Back's hide does not.
 */
@Composable
private fun PanelAction(panelShown: Boolean, onToggle: (() -> Unit)?) {
    if (onToggle == null) return
    ActionIcon(
        icon = Icons.AutoMirrored.Outlined.ViewSidebar,
        contentDescription = stringResource(
            if (panelShown) R.string.file_panel_hide_files else R.string.file_panel_show_files,
        ),
        onClick = onToggle,
        tint = if (panelShown) mdColors().accent else mdColors().primaryText,
    )
}

/**
 * The single mode switch: from any mode, a tap goes to one of the other two and a long press to the
 * third ([tapViewMode], [holdViewMode]). A tap goes between Read and Edit, and from Hybrid to Read; a
 * long press goes to Hybrid, and from Hybrid to Edit. The button shows the mode the tap goes to,
 * [Icons.Outlined.EditNote] "Edit" in Read mode and [Icons.AutoMirrored.Outlined.MenuBook] "Read" in
 * the other two; TalkBack names the long press by the mode it goes to.
 *
 * A [MODE_BUTTON_WIDTH] by [MODE_BUTTON_HEIGHT] button, so its whole 48 by 48dp touch area lies inside
 * the bar, with a [MODE_ICON_SIZE] accent glyph (10dp clear above and below inside the 48dp row).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModeButton(currentMode: ViewMode, onModeSelected: (ViewMode) -> Unit) {
    val c = mdColors()
    val next = tapViewMode(currentMode)
    val label = stringResource(next.labelRes())
    val hold = holdViewMode(currentMode)
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(width = MODE_BUTTON_WIDTH, height = MODE_BUTTON_HEIGHT)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(hold.labelRes()),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onModeSelected(hold)
                },
                onClick = { onModeSelected(next) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = next.icon(),
            contentDescription = label,
            tint = c.accent,
            modifier = Modifier.size(MODE_ICON_SIZE),
        )
    }
}

/**
 * S8-A142 T6: the star that keeps the open file in Favorites (tap again removes it). A toggle for
 * TalkBack: it says "Favorite" and the state, "In Favorites" or "Not in Favorites". Filled in the
 * accent when on, an outline in the toolbar colour when off.
 */
@Composable
private fun StarAction(starred: Boolean, onToggle: () -> Unit, enabled: Boolean) {
    val c = mdColors()
    val label = stringResource(R.string.toolbar_favorite)
    val state = stringResource(if (starred) R.string.file_panel_star_on else R.string.file_panel_star_off)
    ButtonName(label) {
        IconToggleButton(
            checked = starred,
            onCheckedChange = { onToggle() },
            enabled = enabled,
            modifier = Modifier.size(42.dp).semantics { stateDescription = state },
        ) {
            val tint = if (starred) c.accent else c.primaryText
            Icon(
                imageVector = if (starred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = label,
                tint = if (enabled) tint else tint.copy(alpha = DISABLED_ACTION_ALPHA),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * A toolbar action button: a 42dp touch target (up from 36dp for reliable finger taps) with a 22dp
 * icon (up from 18dp so icons read visibly larger), so every icon in the bar reads at the same scale.
 * A disabled button stays on screen, dimmed to [DISABLED_ACTION_ALPHA] (GitHub #19): the explicit
 * [tint] would otherwise hide IconButton's own disabled colour.
 */
@Suppress("LongParameterList") // A leaf composable: its look, its name and its action.
@Composable
private fun ActionIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = mdColors().primaryText,
    // Drawn as a disabled button is, whether or not it takes a tap.
    dimmed: Boolean = false,
) {
    ButtonName(contentDescription) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(42.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled && !dimmed) tint else tint.copy(alpha = DISABLED_ACTION_ALPHA),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Export-PDF toolbar button. The custom PDF line-art (ic_pdf_export) is rendered as a
 * tinted [Icon] so its page/fold/"PDF" strokes follow the in-app theme exactly like the neighbouring
 * outlined icons; the accent download badge (ic_pdf_export_badge_disc and _arrow) is overlaid as
 * two [Image]s of their own, tinted Dark's accent and onAccent in every theme. 42dp target / 24dp glyph (2dp larger
 * than the 22dp neighbours so the "PDF" lettering stays legible). Two layers are required
 * because the app themes via Compose mdColors(), not Android
 * night mode, so a single untinted asset cannot theme its strokes.
 */
@Composable
private fun PdfExportActionIcon(onClick: () -> Unit, enabled: Boolean = true) {
    val label = stringResource(R.string.toolbar_export_pdf)
    ButtonName(label) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(42.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_pdf_export),
                    contentDescription = label,
                    tint = mdColors().primaryText,
                    modifier = Modifier.size(24.dp),
                )
                // Dark's accent in every theme, turned by Settings > Theme > Hue.
                val hue = mdColors().accentHue
                val badge = remember(hue) { DarkColorScheme.withAccentHue(hue) }
                Image(
                    painter = painterResource(R.drawable.ic_pdf_export_badge_disc),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(badge.accent),
                    modifier = Modifier.size(24.dp),
                )
                Image(
                    painter = painterResource(R.drawable.ic_pdf_export_badge_arrow),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(badge.onAccent),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * M-308: names the popup's own WINDOW. TalkBack reads the window title, not a pane title inside it,
 * and Compose's default for a popup is "Pop-Up Window".
 */
@Composable
internal fun PopupWindowTitle(title: String) {
    val view = LocalView.current
    LaunchedEffect(title) {
        val root = view.rootView
        val params = root.layoutParams as? WindowManager.LayoutParams ?: return@LaunchedEffect
        params.title = title
        (view.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(root, params)
    }
}

/**
 * Toolbar overflow (⋮) menu. Owns its own expanded state; hosts "Save a copy" (Save-As), for
 * `.txt` documents only ([plainToggleLabel] non-null) the quiet render-mode toggle
 * ("View as Markdown" ⇄ "View as plain text"), and the optional items, Settings last.
 * A 42dp target / 22dp glyph to match the neighbouring [ActionIcon]s; the menu anchors to it.
 */
@Suppress("LongParameterList") // one optional item per parameter
@Composable
private fun OverflowMenu(
    onSaveACopy: () -> Unit,
    enabled: Boolean = true,
    plainToggleLabel: String? = null,
    onTogglePlainView: () -> Unit = {},
    onShowStatistics: (() -> Unit)? = null,
    onOpenIn: (() -> Unit)? = null,
    onShowFolderPictures: (() -> Unit)? = null,
    onOpenFiles: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenChanged: (Boolean) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val reportOpen by rememberUpdatedState(onOpenChanged)
    val open = expanded
    DisposableEffect(open) {
        reportOpen(open)
        // The bar can leave while the menu is open; then nothing is open any more.
        onDispose { if (open) reportOpen(false) }
    }
    val moreActions = stringResource(R.string.toolbar_more_actions)
    Box {
        ButtonName(moreActions) {
            IconButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.size(42.dp)) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = moreActions,
                    tint = mdColors().primaryText,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // M-308: the popup is a window of its own; TalkBack announced it as "Pop-Up Window".
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.semantics { paneTitle = moreActions },
        ) {
            PopupWindowTitle(moreActions)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.toolbar_save_a_copy)) },
                onClick = {
                    expanded = false
                    onSaveACopy()
                },
            )
            if (plainToggleLabel != null) {
                DropdownMenuItem(
                    text = { Text(plainToggleLabel) },
                    onClick = {
                        expanded = false
                        onTogglePlainView()
                    },
                )
            }
            if (onShowFolderPictures != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.toolbar_show_folder_pictures)) },
                    onClick = {
                        expanded = false
                        onShowFolderPictures()
                    },
                )
            }
            if (onOpenFiles != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.files_title)) },
                    onClick = {
                        expanded = false
                        onOpenFiles()
                    },
                )
            }
            if (onShowStatistics != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.statistics_title)) },
                    onClick = {
                        expanded = false
                        onShowStatistics()
                    },
                )
            }
            if (onOpenIn != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.file_open_in)) },
                    onClick = {
                        expanded = false
                        onOpenIn()
                    },
                )
            }
            if (onOpenSettings != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_title)) },
                    onClick = {
                        expanded = false
                        onOpenSettings()
                    },
                )
            }
        }
    }
}

// The Read/Edit switch is the bar's main control, so its icon is drawn larger than the actions' 22 dp
// (on request, 21 Oct).
private val MODE_ICON_SIZE = 28.dp
private val MODE_BUTTON_WIDTH = 48.dp
private val MODE_BUTTON_HEIGHT = 48.dp
