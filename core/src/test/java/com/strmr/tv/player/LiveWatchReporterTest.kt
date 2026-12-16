package com.strmr.tv.player

import com.strmr.tv.live.LiveChannel
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveWatchReporterTest {
    @Test
    fun clockCountsPlayingTimePerChannel() {
        val clock = LiveWatchClock()
        clock.reset(0)
        assertEquals(0.0, clock.tick("a", true, 10_000), 0.0) // first tick on a channel starts it
        assertEquals(10.0, clock.tick("a", true, 20_000), 0.0)
        assertEquals(10.0, clock.tick("a", false, 30_000), 0.0) // paused: no time
        assertEquals(20.0, clock.tick("a", true, 40_000), 0.0)
        assertEquals(0.0, clock.tick("b", true, 50_000), 0.0) // another channel: from zero
    }

    @Test
    fun heartbeatHasTheLiveShape() {
        val body = LiveWatchReporter.heartbeat(LiveChannel(id = "ch7", name = "Seven", url = "u", tvgId = "seven.tv"), 0.0, false)
        assertEquals("live", body["mediaType"]!!.jsonPrimitive.content)
        assertEquals("ch7", body["itemId"]!!.jsonPrimitive.content)
        assertEquals(1.0, body["position"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("seven.tv", body["externalIds"]!!.jsonObject["tvgId"]!!.jsonPrimitive.content)
        val bare = LiveWatchReporter.heartbeat(LiveChannel(id = "ch8", name = "Eight", url = "u"), 5.0, true)
        assertNull(bare["externalIds"])
    }
}
