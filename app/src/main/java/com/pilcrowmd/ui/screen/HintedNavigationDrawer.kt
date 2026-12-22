// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pilcrowmd.ui.components.HintHost
import com.pilcrowmd.ui.theme.PilcrowColorScheme

/**
 * Hedera: [ThemedNavigationDrawer] inside a [HintHost], so the hints' bubbles draw over the whole screen,
 * drawer included. [modifier] is the host's. A separate call so upstream's MainScreen keeps its layout.
 */
@Suppress("LongParameterList") // ThemedNavigationDrawer's own
@Composable
internal fun HintedNavigationDrawer(
    colorScheme: PilcrowColorScheme,
    drawerState: DrawerState,
    gesturesEnabled: Boolean,
    drawerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    HintHost(modifier = modifier) {
        ThemedNavigationDrawer(
            colorScheme = colorScheme,
            drawerState = drawerState,
            gesturesEnabled = gesturesEnabled,
            drawerContent = drawerContent,
            modifier = Modifier.fillMaxSize(),
            content = content,
        )
    }
}
