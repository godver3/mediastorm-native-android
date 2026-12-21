package com.strmr.tv.ui.sports

import com.strmr.tv.app.trMark
import com.strmr.tv.app.tr
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The day the hub shows. Other days need a server that answers dated scoreboards. */
enum class SportsDay(val offset: Long, private val english: String) {
    YESTERDAY(-1, trMark("Yesterday")), TODAY(0, trMark("Today")), TOMORROW(1, trMark("Tomorrow"));

    val label: String get() = tr(english)

    /** The local day's bounds. */
    fun bounds(): Pair<Instant, Instant> {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone).plusDays(offset)
        return day.atStartOfDay(zone).toInstant() to day.plusDays(1).atStartOfDay(zone).toInstant()
    }

    /** The ESPN days (US Eastern) that cover the local day: one, or two away from US time. */
    fun scoreboardDates(): List<String> {
        val eastern = ZoneId.of("America/New_York")
        val (start, end) = bounds()
        return listOf(start, end.minusSeconds(1)).map { it.atZone(eastern).toLocalDate().toString() }.distinct()
    }
}

enum class SportsFilter(private val english: String) {
    ALL(trMark("All")), LIVE(trMark("Live")), UPCOMING(trMark("Upcoming")), RESULTS(trMark("Results"));

    val label: String get() = tr(english)
}

/** A row of the hub. */
data class SportsSection(val key: String, val title: String, val items: List<SportsHubItem>)

/**
 * Hide scores, as in the Expo app (`sports.hub.spoilerMode.v1`): this device's choice over the
 * profile's `clientUI.sportsSpoilerMode` ("hide" / "show"); shown when neither says.
 */
object SportsSpoilers {
    val setting = com.strmr.tv.app.deviceOverride(
        "spoilerMode", com.strmr.tv.app.OverrideCodec.bool, prefs = "strmr.sports",
        server = { fromServer(com.strmr.tv.app.ServerUI.clientUI.sportsSpoilerMode) },
    ) { false }

    val hidden: Boolean get() = setting.value

    fun toggle() { setting.override = !hidden }

    /** "hide" / "hidden" / "on" hides; "show" / "off" shows; anything else is unknown. */
    fun fromServer(raw: String?): Boolean? = when (raw?.lowercase()) {
        "hide", "hidden", "on", "true", "spoilerfree" -> true
        "show", "shown", "off", "false" -> false
        else -> null
    }
}
