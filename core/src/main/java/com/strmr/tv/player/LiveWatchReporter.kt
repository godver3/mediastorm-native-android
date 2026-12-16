package com.strmr.tv.player

import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.reportProgress
import com.strmr.tv.app.AppLog
import com.strmr.tv.live.LiveChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * Live TV watch-time heartbeats: `POST /history/progress` with `mediaType: "live"` every 10 s
 * while the channel plays, as the Expo player sent them. The server counts the wall-clock time
 * between a channel's heartbeats as viewing (the admin dashboard's Live TV watch time); live rows
 * never enter continue watching or watched history.
 */
class LiveWatchReporter(
    private val scope: CoroutineScope,
    /** The channel on screen (a retune can change it). */
    private val channel: () -> LiveChannel?,
    private val playing: () -> Boolean,
) {
    private var job: Job? = null
    private val clock = LiveWatchClock()

    fun start() {
        if (job?.isActive == true) return
        clock.reset(System.currentTimeMillis())
        job = scope.launch {
            while (isActive) {
                delay(INTERVAL_MS)
                val ch = channel() ?: continue
                val playingNow = playing()
                val seconds = clock.tick(ch.id, playingNow, System.currentTimeMillis())
                if (playingNow) send(ch, seconds, paused = false)
            }
        }
    }

    /** Stops the heartbeats, with a last paused one so the server closes the viewing span. */
    fun stop() {
        if (job?.isActive != true) return
        job?.cancel()
        val ch = channel() ?: return
        if (ch.id == clock.channelId) send(ch, clock.playedSeconds, paused = true)
    }

    private fun send(ch: LiveChannel, seconds: Double, paused: Boolean) {
        val body = heartbeat(ch, seconds, paused)
        scope.launch {
            withContext(NonCancellable) {
                try {
                    ApiClient.reportProgress(body)
                } catch (e: Exception) {
                    AppLog.w("LiveWatch", "heartbeat failed: ${e.message}")
                }
            }
        }
    }

    companion object {
        const val INTERVAL_MS = 10_000L

        /** `position` is the time played since tuning, `duration` that plus a day (the Expo shape). */
        fun heartbeat(ch: LiveChannel, playedSeconds: Double, paused: Boolean): JsonObject = buildJsonObject {
            val position = maxOf(playedSeconds, 1.0)
            put("mediaType", "live")
            put("itemId", ch.id)
            put("movieName", ch.name)
            put("position", position)
            put("duration", position + 86_400)
            put("timestamp", Instant.now().toString())
            put("isPaused", paused)
            put("playbackEnded", false)
            ch.tvgId?.takeIf { it.isNotBlank() }?.let { tvg ->
                put("externalIds", buildJsonObject { put("tvgId", tvg) })
            }
        }
    }
}

/** Seconds played on the current channel; another channel starts again from zero. */
class LiveWatchClock {
    var channelId: String? = null
        private set
    var playedSeconds = 0.0
        private set
    private var lastTick = 0L

    fun reset(nowMs: Long) {
        lastTick = nowMs
    }

    fun tick(id: String, playing: Boolean, nowMs: Long): Double {
        if (id != channelId) {
            channelId = id
            playedSeconds = 0.0
        } else if (playing) {
            playedSeconds += (nowMs - lastTick) / 1000.0
        }
        lastTick = nowMs
        return playedSeconds
    }
}
