package com.strmr.mobile.ui.sports.race

import com.strmr.tv.app.tr
import com.strmr.mobile.ui.sports.*
import com.strmr.mobile.ui.sports.SportsChip
import com.strmr.tv.sports.*
import com.strmr.tv.ui.sports.*
import com.strmr.tv.ui.sports.race.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import com.strmr.tv.sports.SportsF1Archive
import com.strmr.tv.sports.SportsF1Driver
import com.strmr.tv.sports.SportsF1Message
import com.strmr.tv.sports.SportsF1Qualifying
import com.strmr.tv.sports.SportsF1Timing
import com.strmr.mobile.ui.sports.SportsAmber
import com.strmr.mobile.ui.sports.SportsMuted
import com.strmr.mobile.ui.sports.SportsPanel
import com.strmr.mobile.ui.sports.SportsReadout
import com.strmr.mobile.ui.sports.SportsReading

private enum class InsightTab { TIMELINE, TYRES, SECTORS }

/**
 * Session insights from F1's timing archive (Expo `SportsF1Analysis`): weather and the selected
 * driver's last lap and interval, then Race Timeline (race-control messages; flags and safety
 * car alone on request), Tyre Stints (bars sized by each stint's laps, coloured by compound)
 * and Sectors (Q1–Q3 in qualifying). An archived or recorded snapshot, never a live feed.
 */
@Composable
fun SportsF1Insights(archive: SportsF1Archive, driverNumber: String?) {
    var tab by remember(archive.eventId) { mutableStateOf(InsightTab.TIMELINE) }
    val drivers = remember(archive) { SportsF1Timing.drivers(archive) }
    val qualifying = remember(archive) { SportsF1Timing.qualifying(archive) }
    val weather = remember(archive) { SportsF1Timing.weather(archive) }
    val selected = drivers.firstOrNull { it.id == driverNumber }
    // The selected driver first, then the rest in position order.
    val ordered = selected?.let { listOf(it) + drivers.filter { d -> d.id != it.id } } ?: drivers
    SportsPanel(title = tr("Session insights"), note = if (archive.recorded) tr("Recorded · %s", archive.capturedElapsed.orEmpty()) else tr("Archived session")) {
        Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (weather.isNotEmpty()) Text(weather, fontSize = 13.sp)
            selected?.let {
                Column {
                    Text(it.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Selected driver · Last %s · Interval %s", it.lastLap.ifEmpty { "—" }, it.interval.ifEmpty { "—" }),
                         fontSize = 12.sp, color = SportsMuted)
                }
            }
            Row(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InsightTab.entries.forEach { option ->
                    val label = when (option) {
                        InsightTab.TIMELINE -> tr("Race Timeline")
                        InsightTab.TYRES -> tr("Tyre Stints")
                        InsightTab.SECTORS -> if (qualifying != null) tr("Qualifying") else tr("Sectors")
                    }
                    SportsChip(selected = tab == option, onClick = { tab = option }) { Text(label) }
                }
            }
        }
        when (tab) {
            InsightTab.TIMELINE -> Timeline(archive)
            InsightTab.TYRES -> Tyres(ordered.take(5), selected)
            InsightTab.SECTORS -> Sectors(ordered, selected, qualifying)
        }
        Text(
            if (archive.recorded) tr("F1 timing archive · Frozen at the recorded timestamp · No live updates") else tr("F1 timing archive · Final session snapshot · No live updates"),
            fontSize = 11.sp, color = SportsMuted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Timeline(archive: SportsF1Archive) {
    var flagsOnly by remember(archive.eventId) { mutableStateOf(false) }
    var all by remember(archive.eventId) { mutableStateOf(false) }
    val messages = remember(archive, flagsOnly) {
        SportsF1Timing.messages(archive).filter { !flagsOnly || it.flag.isNotEmpty() || it.category == "SafetyCar" }
    }
    Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SportsChip(selected = flagsOnly, onClick = { flagsOnly = !flagsOnly }) { Text(tr("Flags & Safety Car Only")) }
        if (messages.isEmpty()) Text(if (flagsOnly) tr("No flag messages in this capture.") else tr("No race-control messages in this capture."), fontSize = 12.sp, color = SportsMuted)
    }
    (if (all) messages else messages.take(6)).forEach { MessageRow(it) }
    if (messages.size > 6) {
        OutlinedButton(onClick = { all = !all }, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(if (all) tr("Show Recent Messages") else tr("View All %d Messages", messages.size))
        }
    }
}

@Composable
private fun MessageRow(message: SportsF1Message) {
    SportsReadout {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(flagColor(message.flag)))
            Text(message.flag.ifEmpty { message.category }.ifEmpty { tr("Race control") }.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            message.lap?.let { Text(tr("L%d", it), fontSize = 11.sp, color = SportsMuted) }
            if (message.utc.length >= 16) Text("${message.utc.substring(11, 16)} UTC", fontSize = 11.sp, color = SportsMuted)
        }
        Text(message.message, fontSize = 13.sp)
    }
}

@Composable
private fun Tyres(rows: List<SportsF1Driver>, selected: SportsF1Driver?) {
    Text(tr("Selected driver first · Bar segments show reported laps on each stint."), fontSize = 12.sp, color = SportsMuted,
         modifier = Modifier.padding(horizontal = 10.dp))
    rows.forEach { driver ->
        SportsReadout {
            Text(driver.abbreviation.ifEmpty { driver.name }.let { if (driver.id == selected?.id) tr("%s · Selected", it) else it },
                 fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().height(9.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                driver.stints.forEach { stint ->
                    val laps = stint.laps ?: 0
                    if (laps > 0) Box(Modifier.weight(laps.toFloat()).fillMaxHeight().background(compoundColor(stint.compound)))
                }
            }
            Text(
                if (driver.stints.isEmpty()) tr("Stint data not supplied")
                else driver.stints.joinToString("  /  ") { if (it.used) tr("%s · %s laps (used set)", it.compound, it.laps ?: "—") else tr("%s · %s laps", it.compound, it.laps ?: "—") },
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun Sectors(rows: List<SportsF1Driver>, selected: SportsF1Driver?, qualifying: SportsF1Qualifying?) {
    Text(
        if (qualifying != null) {
            val remaining = qualifying.remaining?.takeIf { it > 0 }
            if (remaining != null) tr("Q%d · %d entries · Reported times by qualifying segment", qualifying.part, remaining)
            else tr("Q%d · Reported times by qualifying segment", qualifying.part)
        } else tr("Latest reported sector times · Not a reconstructed best lap."),
        fontSize = 12.sp, color = SportsMuted, modifier = Modifier.padding(horizontal = 10.dp),
    )
    rows.forEach { driver ->
        SportsReadout {
            Row {
                Text(
                    listOfNotNull(driver.position?.let { tr("P%d", it) }, driver.abbreviation.ifEmpty { driver.name }, tr("Selected").takeIf { driver.id == selected?.id })
                        .joinToString(" · "),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                )
                Text(
                    if (driver.knockedOut) tr("Knocked out") else driver.bestLap.ifEmpty { null }?.let { tr("Best %s", it) }.orEmpty(),
                    fontSize = 12.sp, color = if (driver.knockedOut) SportsAmber else SportsMuted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                (0..2).forEach { i ->
                    val time = if (qualifying != null) driver.qualifyingTimes.getOrNull(i) else driver.sectors.getOrNull(i)
                    SportsReading(if (qualifying != null) tr("Q%d", i + 1) else tr("S%d", i + 1), time?.ifEmpty { null } ?: "—")
                }
            }
        }
    }
}

private fun flagColor(flag: String): Color = when (flag) {
    "RED" -> Color(0xFFFF6370)
    "YELLOW" -> Color(0xFFF5D454)
    "GREEN" -> Color(0xFF65CF8E)
    else -> Color(0xFF00C8F0)
}

private fun compoundColor(compound: String): Color = when (compound) {
    "SOFT" -> Color(0xFFFF6370)
    "MEDIUM" -> Color(0xFFF5D454)
    "HARD" -> Color(0xFFDCE3E9)
    "INTERMEDIATE" -> Color(0xFF65CF8E)
    "WET" -> Color(0xFF72B9FF)
    else -> Color(0xFF8E8E93)
}
