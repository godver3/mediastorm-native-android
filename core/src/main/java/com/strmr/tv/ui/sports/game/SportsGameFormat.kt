package com.strmr.tv.ui.sports.game

import com.strmr.tv.app.trMark
import com.strmr.tv.app.tr
import com.strmr.tv.sports.SportsGame
import com.strmr.tv.sports.SportsLifecycle
import com.strmr.tv.sports.parseInstant
import com.strmr.tv.sports.periodLabel
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * The game page's wording of a game's state (Expo `formatDetailStatus`, `formatGameResult`,
 * `getSportsPregameState` and `formatSportsFreshness`).
 */
object SportsGameFormat {
    private val day: DateTimeFormatter get() = DateTimeFormatter.ofPattern(tr("EEE, MMM d"), Locale.getDefault())
    private val clock: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())
    private val date: DateTimeFormatter get() = DateTimeFormatter.ofPattern(tr("MMM d, yyyy"), Locale.getDefault())
    private val stamp: DateTimeFormatter
        get() = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(Locale.getDefault())
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** "Fri, Oct 23". */
    fun startDate(game: SportsGame): String = day.format(game.start.atZone(zone))

    /** "2:00 PM". */
    fun startClock(game: SportsGame): String = clock.format(game.start.atZone(zone))

    /** "Oct 21, 2026" for an RFC 3339 date; empty when it can't be read. */
    fun dateLabel(value: String): String = parseInstant(value)?.let { date.format(it.atZone(zone)) }.orEmpty()

    /**
     * The scoreboard's state line: hockey periods and overtime, soccer halves and extra time,
     * cricket's reported state, the period and clock while live, the start before it.
     */
    fun detailStatus(page: SportsGamePage, stale: Boolean = false): String {
        val game = page.game
        val lifecycle = game.lifecycle
        val period = game.periodLabel.orEmpty()
        val clock = game.clock.takeIf {
            (lifecycle == SportsLifecycle.LIVE && game.league != "mlb") || (lifecycle == SportsLifecycle.FINAL && page.kind == SportsKind.MMA)
        }
        val detail = game.statusDetail.orEmpty()
        val delayed = if (stale) tr("Updates delayed") else null
        val live = lifecycle == SportsLifecycle.LIVE

        if (page.kind == SportsKind.CRICKET && lifecycle != SportsLifecycle.SCHEDULED) {
            val reported = listOf(detail, period).map { it.trim() }.firstOrNull { it.isNotEmpty() }
            return join(reported ?: fallback(lifecycle), delayed)
        }
        if (game.league == "nhl" && (live || lifecycle == SportsLifecycle.FINAL)) {
            val supplied = "$period $detail"
            val shootout = matches("""\bSO\b|shootout""", supplied)
            val overtime = matches(OVERTIME, supplied)
            val intermission = matches("""intermission|\bINT\b""", supplied)
            if (!live) return join(tr("Final"), if (shootout) tr("Shootout") else if (overtime) tr("Overtime") else null, delayed)
            val label = when {
                shootout -> tr("Shootout")
                intermission -> tr("Intermission")
                overtime -> if (matches("""\d+OT|OT\d+""", period)) tr("Overtime · %s", period) else tr("Overtime")
                else -> hockeyPeriods[period]?.let { tr(it) } ?: period
            }
            return join(label.ifEmpty { tr("Live") }, if (shootout || intermission) null else clock, delayed)
        }
        if (page.kind == SportsKind.SOCCER && (live || lifecycle == SportsLifecycle.FINAL)) {
            if (!live) {
                val supplied = "$period $detail"
                val shootout = game.awayTeam.shootoutScore != null || game.homeTeam.shootoutScore != null
                val status = when {
                    matches("""\b(?:PEN|PK)\b|penalt""", supplied) || shootout -> tr("Full time · Penalties")
                    matches("""\b(?:ET[12]?|AET)\b|extra time""", supplied) -> tr("Full time · After extra time")
                    else -> tr("Full time")
                }
                return join(status, delayed)
            }
            val stopped = matches("""^(HT|halftime|half time|PEN|PK)$""", period)
            val status = join(soccerPeriods[period.uppercase()]?.let { tr(it) } ?: period, if (stopped) null else clock)
            return join(status.ifEmpty { tr("Live") }, delayed)
        }
        return when (lifecycle) {
            SportsLifecycle.LIVE -> {
                val collegeOvertime = game.league == "college-football" && matches(OVERTIME, period)
                join(period, if (collegeOvertime) null else clock).ifEmpty { tr("Live") }
            }
            SportsLifecycle.SCHEDULED -> join(startDate(game), startClock(game))
            else -> detail.ifEmpty { join(lifecycle.pill, period) }
        }
    }

    /** "Chicago Bears win", "… win 4–3 on penalties", or "Draw" for a level soccer final. */
    fun result(page: SportsGamePage): String? {
        val game = page.game
        if (game.lifecycle != SportsLifecycle.FINAL) return null
        val away = game.awayTeam
        val home = game.homeTeam
        if ((away.winner == true) != (home.winner == true)) {
            val (winner, loser) = if (away.winner == true) away to home else home to away
            val won = winner.shootoutScore
            val lost = loser.shootoutScore
            return if (won != null && lost != null) tr("%s win %d–%d on penalties", winner.name, won, lost) else tr("%s win", winner.name)
        }
        val level = !away.score.isNullOrEmpty() && away.score == home.score
        return if (page.kind == SportsKind.SOCCER && level && away.shootoutScore == null && home.shootoutScore == null) tr("Draw") else null
    }

    /**
     * Within 15 minutes of a scheduled start (Expo `SportsPregameNotice`): "Starts in 12:04"
     * counting down, then "Starting soon" once the start has passed.
     */
    fun pregameCountdown(game: SportsGame, now: Instant = Instant.now()): String? {
        if (game.lifecycle != SportsLifecycle.SCHEDULED || game.start == Instant.EPOCH) return null
        val remaining = Duration.between(now, game.start).toMillis() / 1000.0
        if (remaining < 0) return tr("Starting soon")
        if (remaining > 15 * 60) return null
        val seconds = ceil(remaining).toInt()
        return tr("Starts in %s", "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}")
    }

    /** The page's footer (Expo `formatSportsFreshness`). */
    fun freshness(page: SportsGamePage, stale: Boolean): String {
        if (stale) return tr("Scores may be delayed")
        val updated = page.detail.updatedAt?.let(::parseInstant) ?: return tr("Update time unavailable")
        return tr("Feed checked %s", stamp.format(updated.atZone(zone)))
    }

    /** A case-insensitive search for [pattern] in [text]. */
    fun matches(pattern: String, text: String): Boolean =
        patterns.getOrPut(pattern) { Regex(pattern, RegexOption.IGNORE_CASE) }.containsMatchIn(text)

    private val patterns = ConcurrentHashMap<String, Regex>()

    private const val OVERTIME = """\b(?:\d+OT|OT\d*)\b|overtime"""

    private fun join(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString(" · ")

    private fun fallback(lifecycle: SportsLifecycle) = when (lifecycle) {
        SportsLifecycle.LIVE -> tr("Live")
        SportsLifecycle.FINAL -> tr("Final")
        else -> lifecycle.pill.lowercase().replaceFirstChar { it.uppercase() }
    }

    private val hockeyPeriods = mapOf("P1" to trMark("1st period"), "P2" to trMark("2nd period"), "P3" to trMark("3rd period"))

    private val soccerPeriods = mapOf(
        "HT" to trMark("Halftime"), "H1" to trMark("First half"), "H2" to trMark("Second half"), "ET1" to trMark("Extra time · First half"),
        "ET2" to trMark("Extra time · Second half"), "ET" to trMark("Extra time"), "PEN" to trMark("Penalty shootout"),
        "PK" to trMark("Penalty shootout"), "FT" to trMark("Full time"),
    )
}
