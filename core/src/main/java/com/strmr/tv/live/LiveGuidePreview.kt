package com.strmr.tv.live

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.strmr.tv.api.ApiClient
import com.strmr.tv.app.AppLog
import com.strmr.tv.player.PlaybackCoordinator
import com.strmr.tv.player.PlayerFactory
import com.strmr.tv.player.Timeshift
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/** The guide preview's channel, playing: what the full-screen player adopts on Select. */
data class AdoptedLive(val player: ExoPlayer, val stream: LiveStream, val channel: LiveChannel)

/**
 * The guide's preview, as on tvOS ([LivePrefs.guidePreview], off by default): Select on a
 * channel plays it in the info panel; Select again on the channel playing opens it full screen.
 * Focus moving to another channel stops it. It is the full-screen
 * player's own stream: tuned as the player tunes ([PlaybackCoordinator.liveTuner]: timeshift,
 * remembered HLS) on a player built as the player screen builds one ([PlayerFactory]). Select hands
 * player and session to the player screen, which adopts them without tuning ([handOff]); closing
 * hands them back still playing ([takeBack]), so neither way reloads. Match Frame Rate switches
 * the display when the player screen adopts the stream, and the guide's window keeps its own mode.
 */
@OptIn(UnstableApi::class)
class LiveGuidePreview(private val context: Context, private val scope: CoroutineScope) {
    var channel by mutableStateOf<LiveChannel?>(null)
        private set
    /** The preview's player while it holds one (not while the player screen has it). */
    var player by mutableStateOf<ExoPlayer?>(null)
        private set
    /** The player has drawn a frame of [channel]. */
    var rendered by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    private var stream: LiveStream? = null
    private var wanted: LiveChannel? = null
    /** The channel Select started in the panel (tuning or playing); Select on it again goes full screen. */
    private var previewing: LiveChannel? = null
    private var tuneJob: Job? = null
    private var keepAlive: Job? = null
    /** The player screen has the engine (or a channel is opening): nothing tunes here. */
    private var paused = false
    private val resumeJob = scope.launch {
        // Back from the full-screen player: the preview may tune again (on the next Select).
        PlaybackCoordinator.sessionsEnded.drop(1).collect { resume() }
    }
    private val listener = object : Player.Listener {
        override fun onRenderedFirstFrame() { rendered = true }
        override fun onPlayerError(error: PlaybackException) {
            AppLog.e("Live", "guide preview failed: ${error.errorCodeName}")
            release()
            failed = true
        }
    }

    /** The guide is on screen with the preview on. */
    fun activate() { active = WeakReference(this) }

    /**
     * Focus moved to [next] (a guide cell's channel). Nothing tunes on focus; a preview of another
     * channel stops, so the panel never shows one channel's picture under another's.
     */
    fun focus(next: LiveChannel?) {
        if (next == null || next.id == wanted?.id) return
        wanted = next
        if (paused || previewing == null || previewing?.id == next.id) return
        tuneJob?.cancel()
        release()
        previewing = null
        failed = false
    }

    /**
     * Select on [next]'s cell. True: the preview took it (it starts playing in the panel).
     * False: it is already the preview's channel, so the caller opens it full screen.
     */
    fun select(next: LiveChannel): Boolean {
        wanted = next
        if (previewing?.id == next.id && !failed) return false
        paused = false
        previewing = next
        tuneJob?.cancel()
        tuneJob = scope.launch { tune(next) }
        return true
    }

    /** [next] opens full screen: the preview's own channel, playing, goes to the player screen as is. */
    fun handOff(next: LiveChannel): AdoptedLive? {
        tuneJob?.cancel()
        previewing = null
        val p = player
        val s = stream
        if (p == null || s == null || channel?.id != next.id || !rendered || failed) {
            stop()
            return null
        }
        paused = true
        keepAlive?.cancel()
        p.removeListener(listener)
        player = null
        stream = null
        AppLog.i("Live", "guide preview: ${next.name} goes full screen as it plays")
        return AdoptedLive(p, s, next)
    }

    /** The guide still has [channelId] focused, so the closing player screen can hand it back. */
    fun wantsBack(channelId: String) = active.get() === this && paused && wanted?.id == channelId

    /** The player screen closed on [next], still playing: the preview carries on with it. */
    fun takeBack(next: ExoPlayer, back: LiveStream, on: LiveChannel) {
        paused = false
        stream = back
        previewing = on
        channel = on
        failed = false
        rendered = true
        next.addListener(listener)
        player = next
        startKeepAlive(back.sessionId)
        AppLog.i("Live", "guide preview: ${on.name} back from full screen as it plays")
    }

    /** A channel opens some other way (or the guide went away): stop and free the source. */
    fun stop(pausing: Boolean = true) {
        paused = pausing
        previewing = null
        tuneJob?.cancel()
        release()
    }

    /** The guide is gone for good. */
    fun close() {
        stop()
        resumeJob.cancel()
        if (active.get() === this) active = WeakReference(null)
    }

    /** Nothing tunes again by itself: the next Select does. */
    private fun resume() {
        if (!paused || active.get() !== this) return
        paused = false
    }

    private suspend fun tune(next: LiveChannel) {
        release()
        channel = next
        failed = false
        AppLog.i("Live", "guide preview: ${next.name}")
        try {
            val tuned = PlaybackCoordinator.liveTuner(next, null)(false, null)
            if (wanted?.id != next.id || paused) {
                tuned.sessionId?.let { ApiClient.stopLiveSession(it) }
                return
            }
            stream = tuned
            startKeepAlive(tuned.sessionId)
            player = PlayerFactory.build(context).also {
                it.addListener(listener)
                it.setMediaItem(Timeshift.mediaItem(tuned.url, tuned.timeshift))
                it.playWhenReady = true
                it.prepare()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (wanted?.id != next.id) return
            AppLog.e("Live", "guide preview failed: ${e.message}")
            failed = true
        }
    }

    /** Releases the player and stops the server session, if the preview holds them. */
    private fun release() {
        keepAlive?.cancel()
        rendered = false
        channel = null
        player?.let { it.removeListener(listener); it.release() }
        player = null
        val id = stream?.sessionId
        stream = null
        if (id != null) MainScope().launch { ApiClient.stopLiveSession(id) }
    }

    private fun startKeepAlive(sessionId: String?) {
        keepAlive?.cancel()
        if (sessionId == null) return
        keepAlive = scope.launch {
            while (isActive) {
                delay(KEEPALIVE_MS)
                runCatching { ApiClient.keepLiveSessionAlive(sessionId) }
            }
        }
    }

    companion object {
        private const val KEEPALIVE_MS = 30_000L
        private var active = WeakReference<LiveGuidePreview>(null)

        fun activePreview(): LiveGuidePreview? = active.get()

        /** Stops the guide's preview, if one is playing, before something else opens. */
        fun stopActive() = active.get()?.stop()

        /** [channel] opens full screen: the preview's stream when it is that channel's ([handOff]). */
        fun handOffActive(channel: LiveChannel) = active.get()?.handOff(channel)
    }
}
