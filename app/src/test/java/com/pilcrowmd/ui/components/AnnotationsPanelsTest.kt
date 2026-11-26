// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.pilcrowmd.domain.annotations.Annotation
import com.pilcrowmd.domain.annotations.DocumentAnnotations
import com.pilcrowmd.domain.markdown.TextPoint
import com.pilcrowmd.ui.theme.DarkColorScheme
import com.pilcrowmd.ui.theme.LocalMDColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The annotations drawer and the Annotations section of Settings: what they show and what each control does. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w384dp-h832dp-night-xxhdpi")
class AnnotationsPanelsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun annotation(id: String, block: Int, quote: String, note: String) =
        Annotation(id, TextPoint(block, 0), TextPoint(block, 4), quote, note)

    private val first = annotation("a", 1, "quoted words", "First note")
    private val second = annotation("b", 5, "other words", "Second note")
    private val events = mutableListOf<String>()

    private fun showDrawer(annotations: List<Annotation>, unanchored: Set<String> = emptySet()) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                AnnotationsDrawer(
                    annotations = annotations,
                    unanchored = unanchored,
                    actions = AnnotationsDrawerActions(
                        onSelected = { events += "select ${it.id}" },
                        onEdit = { events += "edit $it" },
                        onDelete = { events += "delete $it" },
                        onSave = { events += "save" },
                        onShare = { events += "share" },
                    ),
                )
            }
        }
    }

    @Test
    fun `the drawer lists the annotations by number, and a tap selects one`() {
        showDrawer(listOf(first, second), unanchored = setOf("b"))
        composeRule.onNodeWithText("1. quoted words").assertExists()
        composeRule.onNodeWithText("2. other words").assertExists()
        composeRule.onNodeWithText("Text not found").assertExists()
        composeRule.onNodeWithText("Second note").performClick()
        assertEquals(listOf("select b"), events)
    }

    @Test
    fun `a long press offers Edit and Delete`() {
        showDrawer(listOf(first, second))
        composeRule.onNodeWithText("First note").performTouchInput { longClick() }
        composeRule.onNodeWithText("Edit").performClick()
        composeRule.onNodeWithText("First note").performTouchInput { longClick() }
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(listOf("edit a", "delete a"), events)
    }

    @Test
    fun `the drawer exports with Save and Share, which are off with nothing to export`() {
        showDrawer(listOf(first))
        composeRule.onNodeWithContentDescription("Save annotations as a file").assertIsEnabled().performClick()
        composeRule.onNodeWithContentDescription("Share annotations").assertIsEnabled().performClick()
        assertEquals(listOf("save", "share"), events)
    }

    @Test
    fun `an empty drawer says so`() {
        showDrawer(emptyList())
        composeRule.onNodeWithText("No annotations").assertExists()
        composeRule.onNodeWithContentDescription("Save annotations as a file").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Share annotations").assertIsNotEnabled()
    }

    private fun showKept(documents: List<DocumentAnnotations>, withoutAccess: Set<String> = emptySet()) {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                KeptAnnotationsScreen(
                    documents = documents,
                    withoutAccess = withoutAccess,
                    actions = KeptAnnotationsActions(
                        onOpen = { events += "open $it" },
                        onPickAgain = { events += "pick again $it" },
                        onSave = { events += "save $it" },
                        onShare = { events += "share $it" },
                        onDiscard = { events += "discard $it" },
                    ),
                    onBack = { events += "back" },
                )
            }
        }
    }

    private val features = DocumentAnnotations("uri:features", "features.md", listOf(first, second))
    private val plan = DocumentAnnotations("uri:plan", "plan.md", listOf(first))

    @Test
    fun `the Annotations screen acts on one file or on all of them`() {
        showKept(listOf(features, plan))
        composeRule.onNodeWithText("features.md").assertExists()
        composeRule.onNodeWithContentDescription("Save annotations: plan.md").performClick()
        composeRule.onNodeWithContentDescription("Share annotations: features.md").performClick()
        composeRule.onNodeWithContentDescription("Discard annotations: All files").performClick()
        assertEquals(
            listOf("save [uri:plan]", "share [uri:features]", "discard [uri:features, uri:plan]"),
            events,
        )
    }

    @Test
    fun `a row opens its document, and Back leaves`() {
        showKept(listOf(features, plan))
        composeRule.onNodeWithText("plan.md").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("open uri:plan", "back"), events)
    }

    @Test
    fun `a document the app lost access to says so and asks for its file again`() {
        showKept(listOf(features, plan), withoutAccess = setOf("uri:plan"))
        composeRule.onNodeWithText("Access lost. Tap to pick the file again").performClick()
        // Its annotations can still be exported.
        composeRule.onNodeWithContentDescription("Save annotations: plan.md").performClick()
        assertEquals(listOf("pick again uri:plan", "save [uri:plan]"), events)
    }

    @Test
    fun `one file has no All files row`() {
        showKept(listOf(features))
        composeRule.onNodeWithText("All files").assertDoesNotExist()
    }

    @Test
    fun `with no annotations the screen says how to make one`() {
        showKept(emptyList())
        composeRule.onNodeWithText("No annotations").assertExists()
        composeRule.onNodeWithText("select text and tap Annotate", substring = true).assertExists()
    }

    @Test
    fun `the file name pattern shows an example and reports what is typed`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalMDColors provides DarkColorScheme) {
                Column {
                    AnnotationsSettings(
                        filePattern = "{name}_annotations_{datetime}",
                        onFilePatternChanged = { events += "pattern $it" },
                    )
                }
            }
        }
        composeRule.onNodeWithText("features_annotations_2026-11-24T14-30-05.md").assertExists()
        composeRule.onNodeWithText("{name}_annotations_{datetime}").performTextReplacement("notes {name}")
        composeRule.onNodeWithText("notes features.md").assertExists()
        assertEquals(listOf("pattern notes {name}"), events)
    }
}
