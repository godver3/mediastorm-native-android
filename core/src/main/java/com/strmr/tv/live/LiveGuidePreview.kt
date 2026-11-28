package com.strmr.tv.live

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.app.AppLog
import com.strmr.tv.player.PlaybackCoordinator
import com.strmr.tv.ui.live.multiscreen.TilePlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * The guide's preview, as on tvOS ([LivePrefs.guidePreview], off by default): the focused
 * channel plays in the info panel once focus has rested on it a moment. It plays a server HLS
 * session through a multiscreen [TilePlayer], never the full-screen player. When its channel
 * opens full screen ([PlaybackCoordinator.playLive]) it goes quiet but keeps its server session
 * until the player's first frame ([handOff] / [handedOff]): the server lets the full-screen tune
 * ride the preview's provider connection, so the channel starts at once instead of re-tuning. It
 * picks up again once the player closes.
 */
class LiveGuidePreview(private val context: Context, private val scope: CoroutineScope) {
    var channel by mutableStateOf<LiveChannel?>(null)
        private set
    var tile by mutableStateOf<TilePlayer?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    private var wanted: LiveChannel? = null
    private var sessionId: String? = null
    private var tuneJob: Job? = null
    private var paused = false
    /** Quiet behind the full-screen player, holding the provider connection until its first frame. */
    private var handingOff = false
    private var handOffTimeout: Job? = null
    private val resumeJob = scope.launch {
        // Back from the full-screen player: the guide's focused channel plays again.
        PlaybackCoordinator.sessionsEnded.drop(1).collect { resume() }
    }

    /** The guide is on screen with the preview on. */
    fun activate() { active = WeakReference(this) }

    /** Focus moved to [next] (a guide cell's channel). */
    fun focus(next: LiveChannel?) {
        if (next?.id == wanted?.id) return
        wanted = next
        tuneJob?.cancel()
        if (next == null || paused) return
        tuneJob = scope.launch {
            delay(SETTLE_MS)
            tune(next)
        }
    }

    /** A channel is opening full screen (or the guide went away): stop and free the source. */
    /**
     * [next] is opening full screen: mute and stop tuning, but keep the session (and so the
     * server's provider connection) until [handedOff]. Another channel has nothing to share.
     */
    fun handOff(next: LiveChannel) {
        if (channel?.id != next.id || sessionId == null || failed || tile == null) { stop(); return }
        paused = true
        handingOff = true
        tuneJob?.cancel()
        tile?.setAudible(false)
        handOffTimeout?.cancel()
        handOffTimeout = scope.launch {
            delay(HAND_OFF_LIMIT_MS)
            handedOff()
        }
        AppLog.i("Live", "guide preview: handing ${next.name} to the player")
    }

    /** The full-screen player shows its first frame: let the source go. */
    fun handedOff() {
        if (handingOff) stop()
    }

    fun stop(pausing: Boolean = true) {
        handingOff = false
        handOffTimeout?.cancel()
        handOffTimeout = null
        paused = pausing
        tuneJob?.cancel()
        releaseTile()
        channel = null
        endSession()
    }

    /** The guide is gone for good. */
    fun close() {
        stop()
        resumeJob.cancel()
        if (active.get() === this) active = WeakReference(null)
    }

    private fun resume() {
        if (!paused || active.get() !== this) return
        paused = false
        if (handingOff) {
            // The player closed before its first frame: the preview never stopped, so just unmute.
            handingOff = false
            handOffTimeout?.cancel()
            tile?.setAudible(true)
            return
        }
        val target = wanted
        wanted = null
        focus(target)
    }

    private suspend fun tune(next: LiveChannel) {
        endSession()
        releaseTile()
        channel = next
        failed = false
        AppLog.i("Live", "guide preview: ${next.name}")
        try {
            val stream = ApiClient.startLive(next, next.name, forceHls = true)
            if (wanted?.id != next.id || paused) {
                stream.sessionId?.let { ApiClient.stopLiveSession(it) }
                return
            }
            sessionId = stream.sessionId
            tile = TilePlayer(context, stream.url) { failed = true }.also { it.setAudible(true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (wanted?.id != next.id) return
            AppLog.e("Live", "guide preview failed: ${e.message}")
            failed = true
        }
    }

    private fun releaseTile() {
        tile?.release()
        tile = null
    }

    private fun endSession() {
        val id = sessionId ?: return
        sessionId = null
        MainScope().launch { ApiClient.stopLiveSession(id) }
    }

    companion object {
        /** Focus resting this long tunes: scrolling past channels opens nothing. */
        const val SETTLE_MS = 900L
        /** The player gets this long to show a frame before the preview lets go anyway. */
        const val HAND_OFF_LIMIT_MS = 10_000L
        private var active = WeakReference<LiveGuidePreview>(null)

        /** Stops the guide's preview, if one is playing, before a channel opens. */
        fun stopActive() = active.get()?.stop()

        /** [channel] opens full screen: the preview hands its source over ([handOff]). */
        fun handOffActive(channel: LiveChannel) = active.get()?.handOff(channel)

        /** The full-screen player's first frame ([handedOff]). */
        fun handedOffActive() = active.get()?.handedOff()
    }
}
