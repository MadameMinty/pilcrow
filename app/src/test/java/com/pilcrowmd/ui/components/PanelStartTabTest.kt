// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import com.pilcrowmd.domain.model.StartTab
import com.pilcrowmd.storage.PanelStart
import org.junit.Assert.assertEquals
import org.junit.Test

/** F61: the tab each choice of "Tab selected at start" starts on. */
class PanelStartTabTest {

    @Test
    fun aNamedTabWinsOverTheLastOne() {
        val last = FilePanelTab.MY_FOLDERS.name
        assertEquals(FilePanelTab.RECENT, PanelStart(StartTab.RECENT, last).tab())
        assertEquals(FilePanelTab.FAVORITES, PanelStart(StartTab.FAVORITES, last).tab())
        assertEquals(FilePanelTab.ANNOTATIONS, PanelStart(StartTab.ANNOTATIONS, last).tab())
    }

    @Test
    fun lastUsedCanBeAnyTab() {
        FilePanelTab.entries.forEach { tab ->
            assertEquals(tab, PanelStart(StartTab.LAST_USED, tab.name).tab())
        }
    }

    @Test
    fun lastUsedIsRecentWithoutAKnownTab() {
        assertEquals(FilePanelTab.RECENT, PanelStart(StartTab.LAST_USED, null).tab())
        assertEquals(FilePanelTab.RECENT, PanelStart(StartTab.LAST_USED, "NO_SUCH_TAB").tab())
    }
}
