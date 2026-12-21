package com.strmr.tv.api

import com.strmr.tv.app.tr
import java.util.Locale

/**
 * The confirmation a bulk Watch State change asks for before it is sent, shared by the TV panel
 * and the mobile sheet. Every whole-show choice asks; a single season asks only from
 * [SEASON_THRESHOLD] episodes; one episode never asks.
 */
object BulkWatchConfirmation {
    const val SEASON_THRESHOLD = 50

    /** Title, message and the confirming button's label. */
    data class Prompt(val title: String, val message: String, val confirm: String)

    /** A whole-show choice; [exceptSeason] is the season "All except Season N" leaves alone. */
    fun allEpisodes(watched: Boolean, count: Int, show: String, exceptSeason: Int? = null): Prompt {
        val scope = if (exceptSeason != null) tr("%s except Season %d", show, exceptSeason) else show
        return prompt(watched, count, if (watched) tr("Every aired episode of %s", scope) else tr("every episode of %s", scope))
    }

    /** A season toggle, or null when it changes too few episodes to ask. */
    fun season(watched: Boolean, count: Int, show: String, seasonName: String): Prompt? {
        if (count < SEASON_THRESHOLD) return null
        return prompt(watched, count, if (watched) tr("Every aired episode in %s of %s", seasonName, show) else tr("every episode in %s of %s", seasonName, show))
    }

    private fun prompt(watched: Boolean, count: Int, what: String): Prompt {
        val episodes = if (count == 1) tr("1 episode") else tr("%s episodes", String.format(Locale.getDefault(), "%,d", count))
        return if (watched) {
            Prompt(
                tr("Mark %s watched?", episodes),
                tr("%s will be marked watched. Episodes you haven't played won't appear in watch history.", what),
                tr("Mark Watched"),
            )
        } else {
            Prompt(tr("Mark %s unwatched?", episodes), tr("This clears the watched state of %s.", what), tr("Mark Unwatched"))
        }
    }
}
