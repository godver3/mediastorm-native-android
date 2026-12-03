package com.strmr.tv.ui.details

import com.strmr.tv.api.DetailsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The device's quality preset: picked on one title, sent with every title of its media type. */
class QualityPresetPicksTest {
    private val stored = HashMap<String, String>()

    @Before fun fakeStore() {
        stored.clear()
        QualityPresetPicks.store = object : QualityPresetPicks.PickStore {
            override fun get(key: String) = stored[key]
            override fun set(key: String, id: String) { stored[key] = id }
        }
    }

    private fun movie(id: String) = DetailsTarget(titleId = id, name = id, isMovie = true)
    private fun series(id: String) = DetailsTarget(titleId = id, name = id, isMovie = false)

    @Test fun pickAppliesToEveryTitleOfItsMediaType() {
        QualityPresetPicks.pick(movie("a"), "uhd", profile = "p")
        assertEquals("uhd", QualityPresetPicks.picked(movie("b"), "p"))
        assertNull(QualityPresetPicks.picked(series("c"), "p"))
        assertNull(QualityPresetPicks.picked(movie("b"), "other"))
    }

    @Test fun aPresetForBothMediaTypesIsPickedForBoth() {
        QualityPresetPicks.pick(movie("a"), "simple", both = true, profile = "p")
        assertEquals("simple", QualityPresetPicks.picked(series("c"), "p"))
    }

    @Test fun libraryCopyStaysWithItsTitle() {
        QualityPresetPicks.pick(movie("a"), "uhd", profile = "p")
        QualityPresetPicks.pick(movie("a"), "local", profile = "p")
        assertEquals("local", QualityPresetPicks.picked(movie("a"), "p"))
        assertEquals("uhd", QualityPresetPicks.picked(movie("b"), "p"))
    }

    @Test fun notOfferedOrRefusedFallsBackForThatTitleOnly() {
        QualityPresetPicks.pick(movie("x"), "uhd", profile = "p")
        QualityPresetPicks.setOffered(movie("d"), setOf("simple"), "p")
        assertNull(QualityPresetPicks.picked(movie("d"), "p"))
        QualityPresetPicks.reject(movie("e"), "p")
        assertNull(QualityPresetPicks.picked(movie("e"), "p"))
        assertEquals("uhd", QualityPresetPicks.picked(movie("f"), "p"))
    }

    @Test fun phoneDropdownStartsBesidePlay() {
        assertTrue(QualityPresetPicks.besidePlay("p"))
        QualityPresetPicks.setBesidePlay(false, "p")
        assertFalse(QualityPresetPicks.besidePlay("p"))
    }
}
