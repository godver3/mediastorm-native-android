package com.strmr.mobile.ui.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.playbackSettings
import com.strmr.tv.app.tr
import com.strmr.tv.player.WarmPrequeue
import com.strmr.tv.player.releaseTitle

/**
 * Under the actions: what Play will use (the iPhone page's line). A library copy ("Plex ·
 * 4K · HEVC"), else the prequeued stream's release with its Audio & Subtitles (tap to change
 * them), or "Finding a source…" while the prequeue resolves.
 */
@Composable
fun DetailsSourceLine(state: DetailsPageState, warm: WarmPrequeue?) {
    val versions = state.model.playableVersions(state.activeEpisode)
    val best = versions.firstOrNull()
    if (best != null) {
        val text = (if (versions.size > 1) tr("%d versions", versions.size) + " · " else "") + "${best.source.label} · ${best.quality}"
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val tracks = state.prequeueTracks
    val shown = tracks.visible(warm) ?: return
    val status = shown.tracks
    LaunchedEffect(status != null) {
        if (status != null && tracks.playback == null) tracks.playback = runCatching { ApiClient.playbackSettings() }.getOrNull()
    }
    if (status == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(tr("Finding a source…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = tr("Audio & Subtitles")) { tracks.open = true }.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        status.releaseTitle?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        val picked = tracks.selected(status)
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            picked.audio?.let { audio ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
                    Text(audio, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ClosedCaption, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
                Text(picked.subtitle ?: tr("Off"), style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = muted.copy(alpha = 0.6f),
                 modifier = Modifier.size(16.dp))
        }
    }
}
