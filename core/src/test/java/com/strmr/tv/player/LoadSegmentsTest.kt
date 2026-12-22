package com.strmr.tv.player

import com.strmr.tv.api.SkipSegment
import com.strmr.tv.api.VideoChapter
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LoadSegmentsTest {
    private val outro = SkipSegment("outro", 1300.0, 1400.0)
    private val intro = SkipSegment("intro", 60.0, 150.0)
    private val chapters = listOf(VideoChapter("Intro", 60.0, 150.0), VideoChapter("Part A", 150.0, 700.0))
    private val posted = mutableListOf<List<VideoChapter>>()
    private val shown = mutableListOf<List<SkipSegment>>()

    @Test fun chaptersArePostedAlthoughTheCreditsAreKnown() = runTest {
        load(chapters = { chapters }) { if (it.isEmpty()) listOf(outro) else listOf(intro, outro) }
        assertEquals(listOf(emptyList(), chapters), posted)
        assertEquals(listOf(listOf(outro), listOf(intro, outro)), shown)
    }

    @Test fun aFileWithoutChaptersIsPostedOnce() = runTest {
        load(chapters = { emptyList() }) { listOf(outro) }
        assertEquals(listOf(emptyList<VideoChapter>()), posted)
        assertEquals(listOf(listOf(outro)), shown)
    }

    @Test fun failuresKeepTheFirstAnswer() = runTest {
        load(chapters = { throw IOException("probe") }) { listOf(outro) }
        load(chapters = { chapters }) { if (it.isEmpty()) listOf(outro) else throw IOException("second") }
        assertEquals(listOf(listOf(outro), listOf(outro)), shown)
    }

    @Test fun aSecondAnswerWithoutTheProvidersKeepsWhatTheyHad() = runTest {
        load(chapters = { chapters }) { if (it.isEmpty()) listOf(intro.copy(start = 61.0), outro) else listOf(intro) }
        assertEquals(listOf(listOf(intro.copy(start = 61.0), outro), listOf(intro, outro)), shown)
    }

    @Test fun chaptersStillCountWhenTheFirstRequestFails() = runTest {
        load(chapters = { chapters }) { if (it.isEmpty()) throw IOException("first") else listOf(intro) }
        assertEquals(listOf(listOf(intro)), shown)
    }

    private suspend fun load(chapters: suspend () -> List<VideoChapter>, answer: (List<VideoChapter>) -> List<SkipSegment>) =
        loadSegments(post = { posted += it; answer(it) }, chapters = chapters, show = { shown += it })
}
