// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:OptIn(ExperimentalLayoutApi::class) // isImeVisible
@file:Suppress("MatchingDeclarationName") // The bar and its state.

package com.pilcrowmd.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pilcrowmd.R
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FilterControl
import com.pilcrowmd.ui.theme.mdColors

/** The filter bar's own state, shared by the tabs: whether its list is open, and its field typed in. */
@Stable
internal class FilterBarState(open: Boolean = false) {
    var open by mutableStateOf(open)
    var typing by mutableStateOf(false)

    companion object {
        val Saver: Saver<FilterBarState, Boolean> = Saver({ it.open }, { FilterBarState(it) })
    }
}

@Composable
internal fun rememberFilterBarState(): FilterBarState =
    rememberSaveable(saver = FilterBarState.Saver) { FilterBarState() }

/** Whether the keyboard is up for the bar's own field, which hides the tabs; another field's does not. */
internal val FilterBarState.hidesTabs: Boolean
    @Composable get() = typing && WindowInsets.isImeVisible

/** Whether the filters take the list's room: its buttons step aside meanwhile. */
internal val LocalFiltering: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/** [shownButtonsOf], but none while the filters are open or typed in. */
@Composable
internal fun shownButtonsNow(tab: FilePanelTab, state: FilePanelState): FilePanelButtons? =
    if (LocalFiltering.current) null else shownButtonsOf(tab, state)

/**
 * F64: the bar under a tab's list: a search field, the filters that are on, and the button that opens
 * them all ([FilterList]), as does a pull up on the bar; a pull down on the list closes it. While its
 * field is typed in, the bar rides on the keyboard. The list of vaults has none: it holds no files. Back
 * closes the open list, then the search. The keyboard put away, or a file opened, ends the typing; a
 * file opened closes the list too.
 */
@Composable
internal fun PanelFilterBar(filters: PanelFilters?, tab: FilePanelTab, state: FilePanelState, bar: FilterBarState) {
    if (filters == null || (tab == FilePanelTab.MY_FOLDERS && state.openFolder == null)) return
    val filterTab = tab.filterTab
    val filter = filters.filter(filterTab)
    val focus = LocalFocusManager.current
    val onText = { text: String -> filters.onFilter(filterTab) { it.copy(text = text) } }
    TypingEndsWithKeyboard(bar)
    val openFile = filters.openFile()
    val lastFile = remember { arrayOf(openFile) }
    LaunchedEffect(openFile) {
        if (openFile != null && openFile != lastFile[0]) {
            if (bar.typing) focus.clearFocus()
            bar.open = false
        }
        lastFile[0] = openFile
    }
    BackHandler(enabled = !filters.backIsTaken() && (bar.open || bar.typing || filter.text.isNotEmpty())) {
        focus.clearFocus()
        if (bar.open) bar.open = false else onText("")
    }
    DisposableEffect(bar) { onDispose { bar.open = false } }
    Box(if (bar.typing) Modifier.imePadding() else Modifier) {
        if (bar.open) {
            FilterList(filters, filterTab, state, onTyping = { bar.typing = it }, onClose = { bar.open = false })
        } else {
            ClosedBar(filter, onText, onTyping = { bar.typing = it }, onOpen = { bar.open = true })
        }
    }
}

/** Takes the focus from the bar's field once its keyboard goes away; without a keyboard it stays. */
@Composable
private fun TypingEndsWithKeyboard(bar: FilterBarState) {
    val focus = LocalFocusManager.current
    val keyboardUp = bar.hidesTabs
    val wasUp = remember { booleanArrayOf(false) }
    LaunchedEffect(keyboardUp) {
        if (wasUp[0] && !keyboardUp && bar.typing) focus.clearFocus()
        wasUp[0] = keyboardUp
    }
}

@Composable
private fun ClosedBar(filter: FileFilter, onText: (String) -> Unit, onTyping: (Boolean) -> Unit, onOpen: () -> Unit) {
    val c = mdColors()
    // The search shows in its field; the rest as icons.
    val narrowed = (filter.on - FilterControl.NAME).isNotEmpty()
    Box(Modifier.background(c.secondarySurface).onPull(up = true, onOpen)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NameField(filter.text, onText, onTyping, corner = 18.dp, modifier = Modifier.weight(1f))
            if (narrowed) {
                Row(
                    modifier = Modifier.padding(start = 12.dp).clearAndSetSemantics {},
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { ActiveFilterIcons(filter, c.accent, c.secondarySurface) }
            }
            val label = stringResource(R.string.filter_open)
            val on = activeNames(filter)
            ButtonName(label) {
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier.semantics { if (on.isNotEmpty()) stateDescription = on },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = label,
                        tint = if (narrowed) c.accent else c.secondaryText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = c.toolbarBorder)
    }
}

/** The filters that are on, by name, for TalkBack. */
@Composable
private fun activeNames(filter: FileFilter): String {
    val on = filter.on
    val names = mutableListOf<String>()
    if (FilterControl.MODIFIED in on) names += stringResource(R.string.filter_modified)
    if (FilterControl.VAULT in on) names += stringResource(R.string.filter_vault)
    filter.mark?.let { names += stringResource(it.labelRes()) }
    if (FilterControl.ANNOTATED in on) {
        names += stringResource(R.string.filter_annotated) + ": " + stringResource(filter.annotated.stateRes())
    }
    if (FilterControl.STARRED in on) {
        names += stringResource(R.string.filter_starred) + ": " + stringResource(filter.starred.stateRes())
    }
    filter.reading?.let { names += stringResource(it.labelRes()) }
    return names.joinToString()
}

/** The field that searches file names. [onTyping] is told when it takes and loses focus. */
@Composable
internal fun NameField(
    text: String,
    onText: (String) -> Unit,
    onTyping: (Boolean) -> Unit,
    corner: Dp,
    modifier: Modifier = Modifier,
) {
    val c = mdColors()
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val tell by rememberUpdatedState(onTyping)
    // A field that goes away does not report its lost focus.
    DisposableEffect(Unit) { onDispose { tell(false) } }
    val label = stringResource(R.string.filter_search)
    BasicTextField(
        value = text,
        onValueChange = onText,
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                tell(it.isFocused)
            }
            .semantics { contentDescription = label },
        textStyle = TextStyle(color = c.primaryText, fontSize = FIELD_TEXT),
        cursorBrush = SolidColor(c.accent),
        singleLine = true,
        // Results follow each keystroke; the keyboard's Search key only puts it away.
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { field ->
            FieldBox(Icons.Outlined.Search, on = focused || text.isNotEmpty(), corner = corner) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) {
                        Text(
                            text = label,
                            color = c.secondaryText,
                            fontSize = FIELD_TEXT,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                    field()
                }
                if (text.isNotEmpty()) {
                    val clear = stringResource(R.string.filter_search_clear)
                    ButtonName(clear) {
                        IconButton(onClick = { onText("") }) {
                            Icon(Icons.Outlined.Close, clear, Modifier.size(18.dp), c.primaryText)
                        }
                    }
                } else {
                    Spacer(Modifier.width(10.dp))
                }
            }
        },
    )
}

/** A field's look: an outline 36 dp high in a touch area of 48 dp, [icon] first; in the accent while [on]. */
@Composable
internal fun FieldBox(
    icon: ImageVector,
    on: Boolean,
    corner: Dp,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val c = mdColors()
    val shape = RoundedCornerShape(corner)
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = 6.dp)
                .background(c.primaryBackground, shape)
                .border(1.dp, if (on) c.accent else c.border, shape),
        )
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(16.dp), if (on) c.accent else c.secondaryText)
            Spacer(Modifier.width(8.dp))
            content()
        }
    }
}

internal val FIELD_TEXT = 13.sp
