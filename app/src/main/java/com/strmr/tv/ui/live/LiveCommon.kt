package com.strmr.tv.ui.live

import com.strmr.tv.app.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.SubcomposeAsyncImage
import com.strmr.tv.live.EpgProgram
import com.strmr.tv.live.LiveCatchups
import com.strmr.tv.live.LiveChannel
import com.strmr.tv.live.Recording
import com.strmr.tv.live.LiveStore
import com.strmr.tv.player.PlaybackCoordinator
import com.strmr.tv.ui.AppIcons
import com.strmr.tv.ui.ChoiceDialog
import com.strmr.tv.ui.DialogChoice

/** A channel's logo fitted in a box; without one (or when it fails), the channel's name or a TV symbol. */
@Composable
fun ChannelLogo(channel: LiveChannel, width: Dp, height: Dp, fontSize: TextUnit, namesChannel: Boolean = true) {
    val fallback = @Composable {
        Box(Modifier.size(width, height), contentAlignment = Alignment.Center) {
            if (namesChannel) {
                Text(channel.name, fontSize = fontSize, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                     maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                Icon(AppIcons.LiveTv, contentDescription = null, tint = Color.White.copy(alpha = 0.35f))
            }
        }
    }
    val logo = channel.logoUrl
    if (logo == null) {
        fallback()
    } else {
        SubcomposeAsyncImage(
            model = logo, contentDescription = channel.name, contentScale = ContentScale.Fit,
            error = { fallback() }, modifier = Modifier.size(width, height),
        )
    }
}

/**
 * Long-press actions shared by channel cards and guide cells (Expo's TV programme and channel
 * menus). A guide [program] that hasn't ended leads with its recording: Stop / Cancel the one
 * covering it, else Record (on now) or Record Once (later), then Record Series (or, when a rule
 * already records it, switch that series or cancel it). Without one, the
 * channel's: Record Current Program (or Stop Recording) and Record Every Airing. Then Record 2 Hour
 * Block, Choose Source (Stremio channels), favorite and hide.
 */
@Composable
fun ChannelMenu(store: LiveStore, channel: LiveChannel, program: EpgProgram? = null, onDismiss: () -> Unit) {
    val rec = store.recordings
    val now = System.currentTimeMillis()
    val target = program?.takeIf { it.stopMs > now } ?: store.current(channel, now)
    val recordChoices = target?.let { p ->
        val existing = rec.on(channel, p, now)
        val asProgram = program != null && program.stopMs > now
        listOfNotNull(
            if (existing != null) {
                DialogChoice(if (existing.status == "pending") tr("Cancel Scheduled Recording") else tr("Stop Recording")) { rec.cancel(existing) }
            } else {
                DialogChoice(if (!asProgram) tr("Record Current Program") else if (p.isAiring(now)) tr("Record") else tr("Record Once")) { rec.record(p, channel) }
            },
            if (existing == null) DialogChoice(tr("Record with Padding…")) { rec.askPadding(p, channel) } else null,
        ) + (rec.seriesRule(p, channel)?.let { rule ->
            // Already a series: switch it, or cancel it (the rule and the airings it scheduled).
            listOf(
                if (rule.newOnly) DialogChoice(tr("Record Every Airing Instead")) { rec.setSeries(rule, newOnly = false) }
                else DialogChoice(tr("Record New Episodes Only Instead")) { rec.setSeries(rule, newOnly = true) },
                DialogChoice(if (rule.isRegex) tr("Delete Rule \"%s\"", rule.pattern) else tr("Cancel Series Recording")) { rec.cancelSeries(rule) },
            )
        } ?: listOf(
            DialogChoice(if (asProgram) tr("Record Series") else tr("Record Every Airing")) { rec.recordSeries(p, channel) },
            DialogChoice(tr("Record New Episodes Only")) { rec.recordSeries(p, channel, newOnly = true) },
        ))
    }.orEmpty()
    ChoiceDialog(
        title = program?.takeIf { it.stopMs > now }?.title ?: channel.name,
        message = program?.takeIf { it.stopMs > now }?.let { "${channel.name} · ${if (it.isAiring(now)) tr("On now") else timeRange(it.startMs, it.endMs)}" },
        choices = listOfNotNull(
            // The provider's catch-up: a past programme, or the one on air from its start.
            program?.takeIf { LiveCatchups.canReplay(channel, it, now) }?.let { p ->
                DialogChoice(if (p.stopMs <= now) tr("Watch from Start") else tr("Start Over")) { PlaybackCoordinator.playCatchup(channel, p) }
            },
        ) + recordChoices + listOfNotNull(
            DialogChoice(tr("Record 2 Hour Block")) { rec.recordTwoHours(channel) },
            if (channel.hasStremioSources) DialogChoice(tr("Choose Source")) { store.chooseSource(channel) } else null,
            DialogChoice(if (channel.id in store.favorites) tr("Remove from Favorites") else tr("Add to Favorites")) { store.toggleFavorite(channel) },
            DialogChoice(if (channel.id in store.hidden) tr("Show Channel") else tr("Hide Channel")) { store.toggleHidden(channel) },
            DialogChoice(tr("Cancel")) {},
        ),
        onDismiss = onDismiss,
    )
}

/** The padding picker "Record with Padding…" opens; host it beside [ChannelMenu]. */
@Composable
fun RecordPaddingHost(store: LiveStore) {
    val rec = store.recordings
    val req = rec.paddingRequest ?: return
    com.strmr.tv.ui.recordings.PaddingDialog(
        title = tr("Record with Padding"), message = "${req.program.title} · ${req.channel.name}",
        before = req.defaults.paddingBeforeSeconds, after = req.defaults.paddingAfterSeconds, confirm = tr("Record"),
        onConfirm = { b, a -> rec.record(req.program, req.channel, com.strmr.tv.live.RecordingSettings(b, a)) },
        onDismiss = { rec.dismissPadding() },
    )
}

/** A guide cell's or channel card's mark: a red dot while recording, a clock when scheduled. */
@Composable
fun RecordingBadge(recording: Recording, modifier: Modifier = Modifier) {
    val running = recording.status == "running"
    Icon(
        if (running) AppIcons.Recordings else AppIcons.Scheduled,
        contentDescription = com.strmr.tv.live.RecordingRules.statusLabel(recording.status),
        tint = if (running) Color(0xFFFF5A52) else com.strmr.tv.ui.Accent,
        modifier = modifier.size(10.dp),
    )
}

/**
 * "NEW" on a programme the guide flags as a first airing: accent text in a guide cell, an accent
 * pill in the info panel.
 */
@Composable
fun NewAiringTag(prominent: Boolean = false) {
    if (prominent) {
        Text(tr("NEW"), fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color.White,
             modifier = Modifier.background(com.strmr.tv.ui.Accent, RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 1.dp))
    } else {
        Text(tr("NEW"), fontSize = 9.sp, fontWeight = FontWeight.Black, color = com.strmr.tv.ui.Accent)
    }
}

/** "9:00–10:30 PM" in the device's clock format. */
fun timeRange(startMs: Long, endMs: Long): String = "${clock(startMs)}–${clock(endMs)}"

fun clock(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))

/** A thin bar for how far into its programme a channel is. */
@Composable
fun AiringProgress(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(com.strmr.tv.ui.Accent))
    }
}
