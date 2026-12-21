package com.strmr.mobile.ui.sports.race

import com.strmr.tv.app.trMark
import com.strmr.tv.app.tr
import com.strmr.mobile.ui.sports.*
import com.strmr.tv.sports.*
import com.strmr.tv.ui.sports.*
import com.strmr.tv.ui.sports.race.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import com.strmr.tv.sports.SportsRaceDriver
import com.strmr.tv.sports.SportsRaceEvent
import com.strmr.tv.sports.SportsRaceFormat
import com.strmr.mobile.ui.sports.PickerDialog
import com.strmr.mobile.ui.sports.SportsFigure
import com.strmr.mobile.ui.sports.SportsMuted
import com.strmr.mobile.ui.sports.SportsPanel

/**
 * The selected entry (Expo `SportsRaceDriverCard`): name and position, team, number and result,
 * then the figures that matter most (gap, laps behind, laps, fastest lap, pit stops, time);
 * More Details adds every other statistic the provider sent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SportsRaceDriverCard(driver: SportsRaceDriver) {
    var expanded by remember(driver.id) { mutableStateOf(false) }
    val supplied = driver.statistics.filter { it.value.isNotBlank() }
    val primary = PRIORITY.flatMap { name -> supplied.filter { it.name == name } }
    val secondary = supplied.filter { it.name !in PRIORITY }
    SportsPanel(title = null) {
        Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text(driver.position?.let { tr("%s · P%d", driver.name, it) } ?: driver.name, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                     maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = listOfNotNull(driver.team?.ifEmpty { null }, driver.number?.let { "#$it" }, driver.result?.ifEmpty { null })
                if (line.isNotEmpty()) Text(line.joinToString(" · "), fontSize = 13.sp, color = SportsMuted)
            }
            val stats = if (expanded) primary + secondary else primary
            if (stats.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    stats.forEach { SportsFigure(it.label, it.value.trim(), Modifier.widthIn(min = 84.dp)) }
                }
            }
            if (secondary.isNotEmpty()) {
                OutlinedButton(onClick = { expanded = !expanded }) { Text(if (expanded) tr("Fewer Details") else tr("More Details")) }
            }
        }
    }
}

/**
 * Two entries of the session side by side (Expo `SportsRaceComparison`): position and the gap,
 * laps, fastest lap and pit stops (Q1–Q3 in qualifying). Gaps are each to the leader. Picking
 * or closing swaps the panel's buttons, so focus moves to the one now leading it.
 */
@Composable
fun SportsRaceComparison(drivers: List<SportsRaceDriver>, selected: SportsRaceDriver, session: SportsRaceEvent) {
    var otherId by remember(session.id) { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val lead = remember { FocusRequester() }
    var refocus by remember { mutableStateOf(false) }
    LaunchedEffect(otherId, refocus) {
        if (refocus) runCatching { lead.requestFocus() }
        refocus = false
    }
    val options = drivers.filter { it.id != selected.id }
    if (options.isEmpty()) return
    val other = options.firstOrNull { it.id == otherId }
    SportsPanel(title = if (session.riders) tr("Compare Riders") else tr("Compare Drivers")) {
        Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (other == null) {
                Text(if (session.riders) tr("Choose a second rider to compare with %s.", selected.name) else tr("Choose a second driver to compare with %s.", selected.name), fontSize = 13.sp, color = SportsMuted)
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.focusRequester(lead)) {
                    Text(if (session.riders) tr("Choose a Rider") else tr("Choose a Driver"))
                }
            } else {
                ComparisonRow(tr("Statistic"), selected.name, other.name, heading = true)
                val fields = if (SportsRaceFormat.isQualifying(session)) QUALIFYING else RACE
                ComparisonRow(tr("Position"), selected.position?.let { tr("P%d", it) } ?: "—", other.position?.let { tr("P%d", it) } ?: "—")
                fields.forEach { (name, label) -> ComparisonRow(tr(label), selected.stat(name) ?: "—", other.stat(name) ?: "—") }
                Text(tr("Same session · — means not supplied. Gaps are to the leader, not between these entries."),
                     fontSize = 11.sp, color = SportsMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.focusRequester(lead)) {
                        Text(if (session.riders) tr("Change Rider") else tr("Change Driver"))
                    }
                    OutlinedButton(onClick = { otherId = null; refocus = true }) { Text(tr("Close")) }
                }
            }
        }
    }
    if (picking) {
        PickerDialog(
            title = tr("Compare with"), options = options.map { it.name },
            selected = options.indexOfFirst { it.id == otherId },
            onPick = { otherId = options[it].id; refocus = true }, onDismiss = { picking = false },
        )
    }
}

@Composable
private fun ComparisonRow(label: String, first: String, second: String, heading: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.sp, color = SportsMuted, modifier = Modifier.weight(1f))
        listOf(first, second).forEach {
            Text(
                it, fontSize = 13.sp, fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.End,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The driver card's leading figures, in order (Expo `SportsRaceDriverCard` priority). */
private val PRIORITY = listOf("behindTime", "behindLaps", "lapsCompleted", "fastestLap", "pitsTaken", "totalTime")

private val RACE = listOf(
    "behindTime" to trMark("Gap to leader"), "behindLaps" to trMark("Laps behind"), "lapsCompleted" to trMark("Laps"),
    "fastestLap" to trMark("Fastest lap"), "pitsTaken" to trMark("Pit stops"),
)
private val QUALIFYING = listOf("qual1TimeMS" to "Q1", "qual2TimeMS" to "Q2", "qual3TimeMS" to "Q3")
