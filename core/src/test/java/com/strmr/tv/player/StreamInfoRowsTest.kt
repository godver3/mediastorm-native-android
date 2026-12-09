package com.strmr.tv.player

import com.strmr.tv.api.DetailsTarget
import org.junit.Assert.assertEquals
import org.junit.Test

/** Info's Source row follows the channel a step tuned, not the one the session opened on. */
class StreamInfoRowsTest {
    private val session = PlayerSession(
        PlaybackRequest(DetailsTarget("ch1", "ABC", isMovie = true)), "u", null,
        isLive = true, sourceLabel = StreamInfo.live("ABC"),
    )

    @Test fun sourceDefaultsToTheSession() {
        assertEquals(listOf("Source" to "Live TV · ABC"), streamInfoRows(session, null, null))
    }

    @Test fun sourceFollowsAChannelStep() {
        assertEquals(listOf("Source" to "Live TV · Reelz"), streamInfoRows(session, null, null, StreamInfo.live("Reelz")))
    }
}
