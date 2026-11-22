// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.ui.screen

import com.pilcrowmd.domain.model.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** S8-A41: when full screen wants the top bar and the system bars hidden, in Read and in Hybrid. */
class ReadingBarsPolicyTest {

    private fun wanted(
        reading: Boolean = true,
        hybrid: Boolean = true,
        mode: ViewMode = ViewMode.READER,
        hasDocument: Boolean = true,
        overlayOpen: Boolean = false,
    ) = readingBarsWanted(reading, hybrid, mode, hasDocument, overlayOpen)

    @Test
    fun `reading with its switch on hides the bars`() = assertTrue(wanted(hybrid = false))

    @Test
    fun `Hybrid with its switch on hides the bars`() = assertTrue(wanted(reading = false, mode = ViewMode.HYBRID))

    @Test
    fun `each switch counts in its own mode only`() {
        assertFalse(wanted(reading = false, hybrid = true, mode = ViewMode.READER))
        assertFalse(wanted(reading = true, hybrid = false, mode = ViewMode.HYBRID))
    }

    @Test
    fun `edit mode shows the bars, whatever the switches say`() = assertFalse(wanted(mode = ViewMode.EDITOR))

    @Test
    fun `an overlay such as Settings, search or a dialog shows the bars`() {
        assertFalse(wanted(overlayOpen = true))
        assertFalse(wanted(mode = ViewMode.HYBRID, overlayOpen = true))
    }

    @Test
    fun `the welcome screen with no document shows the bars`() {
        assertFalse(wanted(hasDocument = false))
        assertFalse(wanted(mode = ViewMode.HYBRID, hasDocument = false))
    }

    @Test
    fun `the bars hide exactly when the shown mode's switch is on, a document is open and no overlay is`() {
        // Every combination of the four flags, as the bits of 0 to 15.
        for (mode in ViewMode.entries) {
            (0 until ALL_FLAG_SETS).forEach { bits ->
                fun flag(bit: Int) = bits shr bit and 1 == 1
                val reading = flag(0)
                val hybrid = flag(1)
                val document = flag(2)
                val overlay = flag(FLAGS - 1)
                val switchOn = when (mode) {
                    ViewMode.READER -> reading
                    ViewMode.HYBRID -> hybrid
                    ViewMode.EDITOR -> false
                }
                assertEquals(
                    "$mode reading=$reading hybrid=$hybrid document=$document overlay=$overlay",
                    switchOn && document && !overlay,
                    readingBarsWanted(reading, hybrid, mode, document, overlay),
                )
            }
        }
    }

    private val edit = ReadingPlace(ViewMode.EDITOR, "a")
    private val read = ReadingPlace(ViewMode.READER, "a")

    @Test
    fun `a switch from Edit to Read in the same document shows the bars first`() =
        assertTrue(switchedToRead(before = edit, now = read))

    @Test
    fun `a document that opens straight into Read does not`() {
        assertFalse(switchedToRead(before = null, now = read))
        assertFalse(switchedToRead(before = ReadingPlace(ViewMode.READER, null), now = read))
        assertFalse(
            "another document was in Edit",
            switchedToRead(before = ReadingPlace(ViewMode.EDITOR, "b"), now = read),
        )
    }

    @Test
    fun `staying in a mode is not a switch, going to another mode of the document is`() {
        assertFalse(switchedToRead(before = read, now = read))
        assertTrue(switchedToRead(before = read, now = edit))
    }

    // Screen 2340 px tall, strips of 136 px (top) and 68 px (bottom), 40 px to count as a swipe.
    private val strips = EdgeStrips(top = 136f, bottom = 68f)

    private fun swipe(startY: Float, endY: Float) = isEdgeSwipe(startY, endY, 2340f, strips, 40f)

    @Test
    fun `a drag down from the top edge is the reveal swipe`() = assertTrue(swipe(10f, 300f))

    @Test
    fun `a drag up from the bottom edge is the reveal swipe`() = assertTrue(swipe(2330f, 2000f))

    @Test
    fun `a drag that starts in the text is not`() = assertFalse(swipe(1000f, 1400f))

    @Test
    fun `a drag from the top edge that goes outward or barely moves is not`() {
        assertFalse(swipe(100f, 20f))
        assertFalse(swipe(10f, 30f))
    }

    private companion object {
        const val FLAGS = 4
        const val ALL_FLAG_SETS = 1 shl FLAGS
    }
}
