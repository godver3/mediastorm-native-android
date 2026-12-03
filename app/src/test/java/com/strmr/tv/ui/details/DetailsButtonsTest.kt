package com.strmr.tv.ui.details

import org.junit.Assert.assertEquals
import org.junit.Test

/** Customize Buttons: what's in More when nothing is stored, and reading back stored choices. */
class DetailsButtonsTest {
    @Test fun manageListsStartsInMoreQualityInTheRow() {
        assertEquals(setOf(DetailsAction.LISTS), DetailsButtons.decode(null))
    }

    @Test fun storedChoicesReplaceTheDefaults() {
        assertEquals(emptySet<DetailsAction>(), DetailsButtons.decode(emptySet()))
        assertEquals(setOf(DetailsAction.TRAILER, DetailsAction.WATCHED), DetailsButtons.decode(setOf("TRAILER", "WATCHED")))
    }

    @Test fun unknownNamesAreDropped() {
        assertEquals(setOf(DetailsAction.VERSIONS), DetailsButtons.decode(setOf("VERSIONS", "GONE")))
    }

    @Test fun oldQualityPlacementsMoveToTheRow() {
        assertEquals(setOf(DetailsAction.LISTS), DetailsButtons.decode(setOf("LISTS", "QUALITY")))
        assertEquals(setOf(DetailsAction.LISTS), DetailsButtons.decode(setOf("LISTS", "row:QUALITY")))
    }

    @Test fun qualityMovedToMoreRoundTrips() {
        val stored = DetailsButtons.encode(setOf(DetailsAction.LISTS, DetailsAction.QUALITY))
        assertEquals(setOf("LISTS", "more:QUALITY"), stored)
        assertEquals(setOf(DetailsAction.LISTS, DetailsAction.QUALITY), DetailsButtons.decode(stored))
        assertEquals(setOf("LISTS"), DetailsButtons.encode(setOf(DetailsAction.LISTS)))
    }
}
