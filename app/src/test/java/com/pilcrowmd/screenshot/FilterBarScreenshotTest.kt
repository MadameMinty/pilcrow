// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.screenshot

import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterRow
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.ModifiedRange
import com.pilcrowmd.domain.filter.ModifiedShortcut
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.Toggle
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.domain.model.ThemeMode
import com.pilcrowmd.domain.reading.ReadingStatus
import com.pilcrowmd.ui.components.FilePanel
import com.pilcrowmd.ui.components.FilePanelHedera
import com.pilcrowmd.ui.components.FilePanelState
import com.pilcrowmd.ui.components.FilePanelTab
import com.pilcrowmd.ui.components.ModifiedForm
import com.pilcrowmd.ui.components.TestFilters
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LightColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import com.pilcrowmd.viewmodel.FolderRowUi
import com.pilcrowmd.viewmodel.PanelRecentRow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** F64: the filter bar, its open list and its date dialog, as in +/research/filter-mockups. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
class FilterBarScreenshotTest(private val themeMode: ThemeMode) {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // Text on a flat background: the cross-OS antialiasing tolerance the panel goldens use.
    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.05f),
    )

    private val colors = if (themeMode == ThemeMode.DARK) DarkColorScheme else LightColorScheme
    private val now = 1_800_000_000_000L
    private val work = Uri.parse("content://p/tree/work")
    private val names = listOf("agenda", "trip", "standup", "budget", "ideas", "recipes", "retro", "roadmap", "reviews")

    private val state = FilePanelState(
        recentRows = names.mapIndexed { i, name ->
            PanelRecentRow(uri(name), "$name.md", if (i % 2 == 0) "Work" else "Notes", now - (i + 1) * HOUR, true)
        },
        folderRows = listOf(FolderRowUi(work, "Work", null, available = true, selected = false)),
        nowMillis = now,
    )

    /** Only agenda.md is in Work, started and changed today. */
    private val filters = TestFilters(
        mapOf(
            FilterTab.RECENT to names.mapIndexed { i, name ->
                val first = i == 0
                FilterRow(
                    uri(name).toString(),
                    "$name.md",
                    lastModified = TODAY_MILLIS,
                    reading = if (first) ReadingStatus.STARTED else ReadingStatus.NOT_STARTED,
                    vaults = if (first) setOf("$work") else emptySet(),
                )
            },
        ),
    )

    private val narrowed = FileFilter(
        modified = ModifiedShortcut.LAST_7_DAYS.range(TestFilters.TODAY),
        vault = VaultFilter.In("$work"),
        starred = Toggle.NOT,
        reading = ReadingStatus.STARTED,
    )

    private fun uri(name: String) = Uri.parse("content://p/$name")

    private fun showPanel() = composeRule.setContent {
        CompositionLocalProvider(LocalMDColors provides colors) {
            FilePanel(
                selected = FilePanelTab.RECENT,
                onSelect = {},
                state = state,
                hedera = FilePanelHedera(filters = { filters.panel() }),
            )
        }
    }

    private fun openList() =
        composeRule.onNodeWithContentDescription("Filter and sort", ignoreCase = false).performClick()

    private fun capture(name: String) {
        composeRule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val theme = if (themeMode == ThemeMode.DARK) "dark" else "light"
        composeRule.onRoot().captureRoboImage("src/test/screenshots/filter_${name}_$theme.png", roborazziOptions)
    }

    @Test
    fun goldenClosed() {
        showPanel()
        capture("bar")
    }

    @Test
    fun goldenSearched() {
        filters.filters[FilterTab.RECENT] = FileFilter(text = "re")
        showPanel()
        capture("bar_search")
    }

    @Test
    fun goldenClosedWithFilters() {
        filters.filters[FilterTab.RECENT] = narrowed
        showPanel()
        capture("bar_filtered")
    }

    @Test
    fun goldenOpen() {
        filters.filters[FilterTab.RECENT] = narrowed
        filters.sorts[FilterTab.RECENT] = FileSort(SortBy.MODIFIED)
        showPanel()
        openList()
        capture("list")
    }

    @Test
    @Config(fontScale = 2f)
    fun goldenOpenLargeFont() {
        filters.filters[FilterTab.RECENT] = narrowed
        showPanel()
        openList()
        capture("list_large_font")
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-night-xxhdpi")
    fun goldenOpenLandscape() {
        showPanel()
        openList()
        capture("list_landscape")
    }

    /** The dialog's content on its surface: a dialog's own window is not in the root's picture. */
    @Test
    fun goldenDates() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides colors) {
                Surface(Modifier.width(360.dp), RoundedCornerShape(24.dp), colors.secondarySurface) {
                    ModifiedForm(ModifiedRange(), TestFilters.TODAY, onCancel = {}, onOk = {})
                }
            }
        }
        capture("dates")
    }

    companion object {
        private const val HOUR = 3_600_000L

        /** 2026-12-23, 12:00 UTC. */
        private const val TODAY_MILLIS = 1_798_027_200_000L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<ThemeMode> = listOf(ThemeMode.DARK, ThemeMode.LIGHT)
    }
}
