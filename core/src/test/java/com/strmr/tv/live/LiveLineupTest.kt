package com.strmr.tv.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveLineupTest {
    private fun ch(id: String) = LiveChannel(id = id, name = id, url = "http://x/$id")
    private val list = listOf(ch("a"), ch("b"), ch("c"))

    @Test fun stepsUpAndDown() {
        assertEquals("b", LiveLineup.step(list, "a", 1)?.id)
        assertEquals("a", LiveLineup.step(list, "b", -1)?.id)
    }

    @Test fun wrapsAtTheEnds() {
        assertEquals("a", LiveLineup.step(list, "c", 1)?.id)
        assertEquals("c", LiveLineup.step(list, "a", -1)?.id)
    }

    @Test fun channelOutsideTheListStepsToAnEnd() {
        assertEquals("a", LiveLineup.step(list, "z", 1)?.id)
        assertEquals("c", LiveLineup.step(list, "z", -1)?.id)
    }

    @Test fun nothingToStepTo() {
        assertNull(LiveLineup.step(emptyList(), "a", 1))
        assertNull(LiveLineup.step(listOf(ch("a")), "a", 1))
    }
}
