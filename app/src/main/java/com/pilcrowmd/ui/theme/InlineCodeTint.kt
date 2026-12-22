// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * How far Read mode's inline code text moves from the code text colour towards the accent: 0 is no tint.
 * At most this, Dark's tint keeps 4.5:1 on a `==mark==`.
 */
const val INLINE_CODE_ACCENT_MIX = 0.2f

/**
 * Read mode's inline code text: [PilcrowColorScheme.editorText] with a mild accent tint, so code
 * stands apart from prose. Derived, so it follows the accent, Hue included. Fenced and indented code blocks
 * keep [PilcrowColorScheme.editorText]. Read does not draw [PilcrowColorScheme.inlineCodeText].
 */
val PilcrowColorScheme.inlineCodeTint: Color
    get() = lerp(editorText, accent, INLINE_CODE_ACCENT_MIX)
