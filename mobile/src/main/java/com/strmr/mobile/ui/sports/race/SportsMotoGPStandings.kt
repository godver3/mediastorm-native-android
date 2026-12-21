package com.strmr.mobile.ui.sports.race

import com.strmr.tv.app.trCount
import com.strmr.tv.app.tr
import com.strmr.mobile.ui.sports.*
import com.strmr.tv.sports.*
import com.strmr.tv.ui.sports.*
import com.strmr.tv.ui.sports.race.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.strmr.tv.sports.SportsMotoGPEnrichment
import com.strmr.tv.sports.SportsMotoGPRider
import com.strmr.tv.sports.SportsRaceFormat
import com.strmr.tv.sports.parseInstant
import com.strmr.mobile.ui.theme.Accent
import com.strmr.mobile.ui.sports.SportsColumnHeading
import com.strmr.mobile.ui.sports.SportsMuted
import com.strmr.mobile.ui.sports.SportsNotice
import com.strmr.mobile.ui.sports.SportsPanel
import com.strmr.mobile.ui.sports.SportsReadout

/**
 * The MotoGP riders' championship (Expo `SportsMotoGPStandings`): the season's table with
 * points, wins and podiums, notices while it loads or when it's late, and where it comes from.
 * Kept apart from the shown session's results.
 */
@Composable
fun SportsMotoGPStandings(standings: SportsMotoGPEnrichment?, failed: Boolean, onRetry: () -> Unit) {
    val riders = standings?.standings.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(standings?.season?.let { tr("%d MotoGP championship", it) } ?: tr("MotoGP championship"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (standings?.captured == true) tr("Captured season standings · Separate from the selected race's results") else tr("Latest season standings · Separate from the selected race's results"),
                fontSize = 12.sp, color = SportsMuted,
            )
        }
        if (standings == null && !failed) SportsNotice(tr("Loading championship"), tr("Fetching official rider standings."), loading = true)
        if (failed || standings?.stale == true || standings?.unavailable == true) {
            SportsNotice(
                if (riders.isNotEmpty()) tr("Standings updates delayed") else tr("Standings unavailable"),
                standings?.reason ?: tr("The latest standings could not be reached. Any displayed values are from the last successful update."),
                onRetry = onRetry,
            )
        }
        if (riders.isNotEmpty()) {
            SportsPanel(title = null) {
                Row(Modifier.padding(horizontal = 10.dp)) {
                    SportsColumnHeading(tr("Pos"), Modifier.width(40.dp))
                    SportsColumnHeading(tr("Rider / Team"), Modifier.weight(1f))
                    Text(tr("POINTS"), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = SportsMuted)
                }
                riders.forEach { RiderRow(it) }
            }
        }
        standings?.let {
            val checked = it.updatedAt?.let(::parseInstant)?.let { at -> tr("Checked %s", SportsRaceFormat.date(at)) } ?: tr("Update time unavailable")
            Text("${it.source.ifEmpty { "MotoGP" }} · $checked", fontSize = 12.sp, color = SportsMuted)
        }
    }
}

@Composable
private fun RiderRow(rider: SportsMotoGPRider) {
    SportsReadout {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(rider.position?.toString() ?: "—", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                 color = if (rider.position == 1) Accent else Color.White, modifier = Modifier.width(40.dp))
            Column(Modifier.weight(1f)) {
                Text(rider.name + (rider.number?.let { "  #$it" } ?: ""), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                     maxLines = 1, overflow = TextOverflow.Ellipsis)
                val about = listOfNotNull(
                    rider.team?.ifEmpty { null },
                    rider.wins?.let { trCount(it, "%d win", "%d wins") },
                    rider.podiums?.let { trCount(it, "%d podium", "%d podiums") },
                )
                if (about.isNotEmpty()) Text(about.joinToString(" · "), fontSize = 12.sp, color = SportsMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(points(rider.points), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Accent, textAlign = TextAlign.End,
                 modifier = Modifier.width(64.dp))
        }
    }
}

/** Whole points without a decimal; MotoGP's half points keep theirs. */
private fun points(value: Double?): String = when {
    value == null -> "—"
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> value.toString()
}
