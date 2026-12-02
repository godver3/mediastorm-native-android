package com.strmr.tv.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingPaddingTest {
    @Test fun stepsMoveThroughPresetsAndClamp() {
        assertEquals(60, RecordingPadding.up(0))
        assertEquals(5 * 60, RecordingPadding.up(3 * 60))
        assertEquals(5 * 60, RecordingPadding.up(4 * 60))
        assertEquals(3600, RecordingPadding.up(3600))
        assertEquals(0, RecordingPadding.down(0))
        assertEquals(3 * 60, RecordingPadding.down(4 * 60))
        assertEquals(45 * 60, RecordingPadding.down(3600))
    }

    @Test fun adjustableStatuses() {
        assertTrue(RecordingPadding.canAdjust(Recording(id = "a", status = "pending")))
        assertTrue(RecordingPadding.canAdjust(Recording(id = "a", status = "running")))
        assertFalse(RecordingPadding.canAdjust(Recording(id = "a", status = "completed")))
        assertFalse(RecordingPadding.beforeLocked(Recording(id = "a", status = "pending")))
        assertTrue(RecordingPadding.beforeLocked(Recording(id = "a", status = "starting")))
    }

    @Test fun summary() {
        assertEquals("None", RecordingPadding.summary(0, 0))
        assertEquals("2 min before · 5 min after", RecordingPadding.summary(120, 300))
    }
}
