package com.strmr.tv.home

import com.strmr.tv.api.ApiClient
import com.strmr.tv.app.tr
import com.strmr.tv.live.RecordingRules
import com.strmr.tv.live.recordings

/**
 * The Recordings row (`recordings`): the profile's playable Live TV recordings, the one still
 * recording first, then newest first. Select plays it in the recording player.
 */
suspend fun ApiClient.recordingCards(limit: Int): List<HomeCard> =
    recordings()
        .filter { RecordingRules.canPlay(it) }
        .sortedWith(compareByDescending<com.strmr.tv.live.Recording> { RecordingRules.isRecording(it) }.thenByDescending { it.startAt })
        .take(limit)
        .map { r ->
            val start = RecordingRules.instant(r.startAt)?.let {
                java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
                    .withZone(java.time.ZoneId.systemDefault()).format(it)
            }
            val context = if (RecordingRules.isRecording(r)) tr("Recording now") else start
            HomeCard(
                id = "recording:${r.id}",
                link = HomeLink.Recording(r),
                title = RecordingRules.title(r),
                subtitle = listOfNotNull(r.channelName.takeIf { it.isNotBlank() }, context).joinToString(" · "),
                overview = r.description,
                logoTile = true,
            )
        }
