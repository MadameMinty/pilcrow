// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import com.pilcrowmd.domain.model.StartTab
import org.junit.Assert.assertEquals
import org.junit.Test

/** F61: the tab each choice of "Start tab" starts on. */
class PanelStartTabTest {

    @Test
    fun aNamedTabWinsOverTheLastOne() {
        val last = FilePanelTab.MY_FOLDERS.name
        assertEquals(FilePanelTab.RECENT, StartTab.RECENT.tab(last))
        assertEquals(FilePanelTab.FAVORITES, StartTab.FAVORITES.tab(last))
        assertEquals(FilePanelTab.ANNOTATIONS, StartTab.ANNOTATIONS.tab(last))
        assertEquals(FilePanelTab.MY_FOLDERS, StartTab.MY_FOLDERS.tab("RECENT"))
        assertEquals("without waiting for the last one", FilePanelTab.FAVORITES, StartTab.FAVORITES.tab(null))
    }

    @Test
    fun lastUsedCanBeAnyTab() {
        FilePanelTab.entries.forEach { tab ->
            assertEquals(tab, StartTab.LAST_USED.tab(tab.name))
        }
    }

    @Test
    fun lastUsedIsNotKnownBeforeTheLastTabIsRead() = assertEquals(null, StartTab.LAST_USED.tab(null))

    @Test
    fun lastUsedIsRecentWithoutAKnownTab() {
        assertEquals(FilePanelTab.RECENT, StartTab.LAST_USED.tab(""))
        assertEquals(FilePanelTab.RECENT, StartTab.LAST_USED.tab("NO_SUCH_TAB"))
    }
}
