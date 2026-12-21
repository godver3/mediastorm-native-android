package com.strmr.tv.sports

import com.strmr.tv.app.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.SocketTimeoutException
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** What `POST /api/video/live/quality` detected on a stream (Expo `SportsProbedQuality`); the server runs ffprobe without starting playback. */
@Serializable
data class SportsProbedQuality(
    val width: Int? = null,
    val height: Int? = null,
    val codec: String? = null,
    val frameRate: Double? = null,
    val bitrateBps: Long? = null,
    val adaptive: Boolean = false,
    val audio: List<Audio> = emptyList(),
) {
    @Serializable
    data class Audio(
        val codec: String? = null,
        val channels: Int? = null,
        val layout: String? = null,
        val language: String? = null,
        val bitrateBps: Long? = null,
    )
}

/** Probes one stream's video and audio without playing it (the server allows 30 s). */
suspend fun ApiClient.sportsStreamQuality(match: SportsStreamMatch): SportsProbedQuality =
    send("POST", "/api/video/live/quality", body = buildJsonObject {
        put("url", match.channelUrl)
        put("profileId", profileId)
        put("channelId", match.channelId)
        match.sourceId?.let { put("sourceId", it) }
        match.stremioStreamIndex?.let { put("stremioStreamIndex", it) }
    }, timeoutMs = 40_000)

/** Where a stream's quality check stands. */
sealed interface SportsQualityCheck {
    data object Checking : SportsQualityCheck
    data class Available(val lines: List<String>) : SportsQualityCheck
    data class Failed(val message: String) : SportsQualityCheck
}

/**
 * A picker's quality checks (Expo `useSportsQualityProbe`, on demand): a long press on a stream
 * row checks that stream and the row shows what was found. Keyed by the row's key. Main thread only.
 */
class SportsQualityChecks(private val scope: CoroutineScope) {
    var states by mutableStateOf<Map<String, SportsQualityCheck>>(emptyMap())
        private set
    private val jobs = mutableMapOf<String, Job>()

    fun check(match: SportsStreamMatch) {
        val key = match.key
        if (states[key] == SportsQualityCheck.Checking) return
        states = states + (key to SportsQualityCheck.Checking)
        jobs[key] = scope.launch {
            val result = try {
                val lines = lines(ApiClient.sportsStreamQuality(match))
                if (lines.isEmpty()) SportsQualityCheck.Failed(NOT_DETECTED) else SportsQualityCheck.Available(lines)
            } catch (e: CancellationException) {
                states = states - key
                throw e
            } catch (e: Exception) {
                SportsQualityCheck.Failed(message(e))
            }
            states = states + (key to result)
            jobs.remove(key)
        }
    }

    companion object {
        val NOT_DETECTED: String get() = tr("Quality not detected · playback may still work")

        /** The row's quality line(s), or the status while checking. */
        fun summary(state: SportsQualityCheck?): List<String> = when (state) {
            null -> emptyList()
            SportsQualityCheck.Checking -> listOf(tr("Checking stream quality…"))
            is SportsQualityCheck.Available -> state.lines
            is SportsQualityCheck.Failed -> listOf(state.message)
        }

        fun message(e: Exception): String = when ((e as? ApiError)?.statusCode) {
            404 -> tr("Stream unavailable · channel not found")
            409 -> tr("Provider connection limit reached")
            429 -> tr("Quality checker busy · try again shortly")
            504 -> tr("Check timed out")
            502 -> tr("Stream unavailable or quality not detected")
            else -> if (e is SocketTimeoutException) tr("Check timed out") else NOT_DETECTED
        }

        /** Expo `sportsProbedQualityLines`. */
        fun lines(q: SportsProbedQuality): List<String> {
            val resolution = q.height?.takeIf { it > 0 }?.let { h -> q.width?.let { "$it × $h" } ?: "${h}p" }
            val video = listOfNotNull(
                resolution,
                q.frameRate?.takeIf { it > 0 }?.let { tr("%s fps", trim(it)) },
                q.codec?.uppercase(),
                q.bitrateBps?.takeIf { it > 0 }?.let { tr("%s Mbps", trim(it / 1e6)) },
            ).filter { it.isNotEmpty() }.joinToString(" · ")
            val audio = q.audio.map { a ->
                listOfNotNull(
                    a.codec?.uppercase(),
                    a.layout?.takeIf { it.isNotEmpty() } ?: a.channels?.let { tr("%d ch", it) },
                    a.language,
                    a.bitrateBps?.takeIf { it > 0 }?.let { tr("%d kbps", (it / 1000.0).roundToInt()) },
                ).filter { it.isNotEmpty() }.joinToString(" · ")
            }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
            return buildList {
                if (video.isNotEmpty()) add(if (q.adaptive) tr("Available video · %s", video) else tr("Video · %s", video))
                if (audio.isNotEmpty()) add(tr("Audio · %s", audio))
                if (q.adaptive && isNotEmpty()) add(tr("Adaptive stream · playback quality may vary"))
            }
        }

        private fun trim(value: Double): String {
            val rounded = (value * 100).roundToLong() / 100.0
            return if (rounded == Math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
        }
    }
}
