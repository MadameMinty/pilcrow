// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

@file:Suppress("MatchingDeclarationName") // The dialog and the class of its rows.

package com.pilcrowmd.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.pilcrowmd.R
import com.pilcrowmd.ui.theme.mdColors

/**
 * One choice of a [ChoiceDialog]: its value and label, the label drawn in [family] if given, after
 * [icon] if given. The icon is decoration: the label names the choice.
 */
internal class DialogChoice<T>(
    val value: T,
    val label: String,
    val family: FontFamily? = null,
    val icon: ImageVector? = null,
)

/**
 * A setting's choices as radio rows, built like [LanguageDialog]: choosing a row reports it and
 * closes. With [action], a last row that is not a choice: its label and what it does (it closes too).
 */
@Suppress("LongParameterList") // A dialog: what it shows, what is chosen, and its three callbacks.
@Composable
internal fun <T> ChoiceDialog(
    title: String,
    choices: List<DialogChoice<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    onDismiss: () -> Unit,
    action: Pair<String, () -> Unit>? = null,
) {
    val c = mdColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.secondarySurface,
        titleContentColor = c.primaryText,
        textContentColor = c.secondaryText,
        title = { Text(title) },
        text = {
            Column {
                Column(Modifier.selectableGroup()) {
                    choices.forEach { choice ->
                        val isSelected = choice.value == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(selected = isSelected, role = Role.RadioButton) {
                                    onSelected(choice.value)
                                    onDismiss()
                                },
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = c.accent,
                                    unselectedColor = c.secondaryText,
                                ),
                            )
                            choice.icon?.let {
                                Icon(
                                    imageVector = it,
                                    contentDescription = null,
                                    tint = c.primaryText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(text = choice.label, color = c.primaryText, fontFamily = choice.family)
                        }
                    }
                }
                if (action != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) {
                                onDismiss()
                                action.second()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = action.first, color = c.accent)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_language_cancel), color = c.primaryText)
            }
        },
    )
}
