package com.strmr.tv.ui.sports

import com.strmr.tv.app.tr
import com.strmr.tv.sports.SportsTeamFollows

/** The hub's My Teams filter: only games a followed team plays in (never races or cycling). */
object SportsMyTeams {
    val NO_TEAMS: String get() = tr("Follow a team from its game page or Customize to see only its games.")

    fun games(items: List<SportsHubItem>, teamIds: List<String>): List<SportsHubItem> =
        items.filter { it is SportsHubItem.Match && SportsTeamFollows.plays(teamIds, it.game) }
}
