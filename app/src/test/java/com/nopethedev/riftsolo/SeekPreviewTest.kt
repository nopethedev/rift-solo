package com.nopethedev.riftsolo

import com.nopethedev.riftsolo.ui.watch.nearestPreviewSlot
import com.nopethedev.riftsolo.ui.watch.nextPreviewSlot
import com.nopethedev.riftsolo.ui.watch.previewSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeekPreviewTest {
    private fun fill(count: Int, around: Int): List<Int> {
        val done = linkedSetOf<Int>()
        while (true) done += nextPreviewSlot(count, { it in done }, null, around, background = true) ?: return done.toList()
    }

    @Test fun oneSlotEveryFiveSeconds() {
        assertEquals(0, previewSlot(4_999))
        assertEquals(1, previewSlot(5_000))
        assertEquals(720, previewSlot(3_600_000))
    }

    @Test fun whatIsBeingScrubbedComesFirst() {
        assertEquals(300, nextPreviewSlot(600, { false }, wanted = 300, around = 0, background = true))
        assertEquals(599, nextPreviewSlot(600, { false }, wanted = 9_999, around = 0, background = false))
    }

    @Test fun nothingAheadWithoutSpareBandwidth() {
        assertNull(nextPreviewSlot(600, { false }, wanted = null, around = 0, background = false))
        assertNull(nextPreviewSlot(600, { it == 5 }, wanted = 5, around = 0, background = false))
        assertNull(nextPreviewSlot(0, { false }, wanted = null, around = 0, background = true))
    }

    @Test fun roughlyEverywhereBeforeFinelyAnywhere() {
        val order = fill(100, around = 30)
        assertEquals((0 until 100).toSet(), order.toSet())
        assertEquals(listOf(48, 72, 96, 0, 24), order.take(5))
    }

    @Test fun closestPictureWithinTwoMinutes() {
        assertEquals(10, nearestPreviewSlot(setOf(10, 40), 12))
        assertEquals(40, nearestPreviewSlot(setOf(10, 40), 33))
        assertNull(nearestPreviewSlot(setOf(10), 60))
    }
}
