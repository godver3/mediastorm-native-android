package com.strmr.tv.player

import androidx.media3.common.Player
import com.strmr.tv.live.LiveGuidePreview
import com.strmr.tv.live.LiveStream

/**
 * Closing a live channel the guide's preview has focused: its player goes back to the preview
 * still playing (with the server session, if any), so the guide doesn't tune it again
 * ([LiveGuidePreview.takeBack]). Only for the live channel near its edge: not a catch-up archive,
 * a timeshift rewound past the edge, a retune in flight or a player that has failed.
 */
object GuidePreviewHandBack {
    /**
     * What completes the hand-back once the controller has let go of the player, or null to stop
     * the player and its session as usual. A non-null answer has already taken the session from
     * the controller's [LiveRetune].
     */
    fun offer(c: PlayerController): (() -> Unit)? = handBack(c) ?: null.also {
        // Not handed back: the guide reopens and focuses the channel the player closed on (it
        // may have changed channel), not the one it opened.
        if (c.session.isLive) c.liveRetune?.channel?.let { LiveGuidePreview.playerClosedOn(it) }
    }

    private fun handBack(c: PlayerController): (() -> Unit)? {
        val retune = c.liveRetune ?: return null
        val channel = retune.channel ?: return null
        val player = c.player
        if (!c.session.isLive || c.ended.value || c.catchup?.inArchive?.value == true) return null
        if (retune.reconnecting.value || player.playerError != null) return null
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) return null
        if (Timeshift.behindLiveMs(player) > Timeshift.AT_LIVE_TOLERANCE_MS) return null
        val preview = LiveGuidePreview.activePreview()?.takeIf { it.wantsBack(channel.id) } ?: return null
        val url = player.currentMediaItem?.localConfiguration?.uri?.toString() ?: return null
        val stream = LiveStream(url, retune.handOver(), channel.stremioStreamIndex,
                                timeshiftWindowSeconds = if (c.timeshift.value) c.session.liveStream?.timeshiftWindowSeconds ?: 0 else 0)
        return { preview.takeBack(player, stream, channel) }
    }
}
