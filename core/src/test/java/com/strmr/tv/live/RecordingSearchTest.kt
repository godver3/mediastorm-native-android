package com.strmr.tv.live

import com.strmr.tv.ui.recordings.RecordingSearch
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingSearchTest {
    private val news = Recording(id = "1", status = "completed", channelName = "BBC One", title = "Evening News", description = "Headlines")
    private val cafe = Recording(id = "2", status = "pending", channelName = "TF1", title = "Café Société")
    private val all = listOf(news, cafe)

    @Test fun emptyQueryKeepsEverything() = assertEquals(all, RecordingSearch.narrow(all, "  ", null))

    @Test fun everyWordMustMatchAcrossFields() {
        assertEquals(listOf(news), RecordingSearch.narrow(all, "bbc headlines", null))
        assertEquals(emptyList<Recording>(), RecordingSearch.narrow(all, "bbc cafe", null))
    }

    @Test fun ignoresCaseAndAccents() = assertEquals(listOf(cafe), RecordingSearch.narrow(all, "CAFE societe", null))

    @Test fun channelNarrows() = assertEquals(listOf(cafe), RecordingSearch.narrow(all, "", "TF1"))

    @Test fun channelsAreDistinctAndSorted() =
        assertEquals(listOf("BBC One", "TF1"), RecordingSearch.channels(all + news.copy(id = "3")))
}
