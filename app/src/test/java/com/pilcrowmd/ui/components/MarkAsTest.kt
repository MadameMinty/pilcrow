// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.storage.FileModeStore
import com.pilcrowmd.storage.ReadingStore
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.OpenInViewModel
import com.pilcrowmd.viewmodel.ReadingViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** F66: "Mark as…" stands beside "Open in…" in a file row's menu, and its dialog offers the three statuses. */
@RunWith(RobolectricTestRunner::class)
class MarkAsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uri = Uri.parse("content://p/doc/a")

    private fun menuLabels(openIn: OpenInViewModel?, reading: ReadingViewModel?): List<String> {
        var labels = emptyList<String>()
        composeRule.setContent { labels = rememberFileRowMenu(openIn, reading)(uri, "a.md").map { it.label } }
        composeRule.waitForIdle()
        return labels
    }

    @Test
    fun itComesAfterOpenIn() {
        val reading = ReadingViewModel(ReadingStore.NONE, textOf = { null })
        assertEquals(listOf("Open in…", "Mark as…"), menuLabels(OpenInViewModel(FileModeStore.NONE), reading))
    }

    @Test
    fun itIsLeftOutWithoutAViewModel() {
        assertEquals(listOf("Open in…"), menuLabels(OpenInViewModel(FileModeStore.NONE), null))
    }

    private fun choice(label: String) = composeRule.onNode(
        hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
    )

    @Test
    fun theDialogMarksTheStatusAndReportsEachChoice() {
        val chosen = mutableListOf<ReadingStatus>()
        var dismissed = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                MarkAsChoices(ReadingStatus.STARTED, onSelected = { chosen += it }, onDismiss = { dismissed++ })
            }
        }
        choice("Started").assertIsSelected().assertHeightIsAtLeast(48.dp)
        listOf("Not started", "Started", "Done").forEach { choice(it).performClick() }
        composeRule.waitForIdle()
        assertEquals(ReadingStatus.entries, chosen)
        assertEquals(3, dismissed)
    }
}
