package com.strmr.tv.player

import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.ApiError
import com.strmr.tv.api.DetailsTarget
import com.strmr.tv.api.PrequeueStatus
import com.strmr.tv.api.QualityPresetChoices
import com.strmr.tv.api.playbackSettings
import com.strmr.tv.api.prequeueStatus
import com.strmr.tv.api.startPrequeue
import com.strmr.tv.app.AppLog
import com.strmr.tv.app.Config
import com.strmr.tv.app.tr
import com.strmr.tv.ui.details.QualityPresetPicks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * [PlaybackCoordinator]'s backend prequeue: the warm-ups started as a details page opens or
 * near the end of an episode, and resolving a request through one (adopting a warm-up for the
 * same title and profile) until its stream is ready. [progress] gets the stream-start
 * screen's stage line and the release being tried. Main thread only.
 */
internal class PrequeueResolver(
    private val scope: CoroutineScope,
    private val progress: (stage: String, detail: String?) -> Unit,
) {
    private val _warm = MutableStateFlow<WarmPrequeue?>(null)
    /** The details page's prequeue as it resolves, for its Audio & Subtitles button. */
    val warm: StateFlow<WarmPrequeue?> = _warm

    /**
     * A prequeue started as a details page opened, for whatever the server would play there
     * (the movie, or the series' next-up episode). Adopted once; the title, profile and start
     * time stay behind so re-opening the page doesn't search again.
     */
    private var warmed: Warmed? = null

    /** Bumped when a warm-up is replaced, so the old one's watcher stops and can't settle the new one. */
    private var warmGen = 0
    private var warmJob: Job? = null

    /** [noLibraryCopy]: told to stream (Stream Instead); only a request for the same adopts it. */
    private class Warmed(val titleId: String, val profile: String, val started: Long, var prequeue: Deferred<String?>?,
                         val noLibraryCopy: Boolean = false)

    /**
     * Starts resolving what `target`'s details page would play as soon as it opens, so Play
     * starts quickly, unless the profile turned prequeue off. At most once per title and
     * profile every ten minutes.
     */
    /**
     * Cancels the title's warm-up and starts it again, after a quality preset was picked: the
     * new one sends the pick (`qualityPreset`), so the server remembers it for the profile,
     * device and title, and a warm-up ranked with the old preset is not reused.
     */
    fun rewarm(target: DetailsTarget) {
        warmed = null
        warmJob?.cancel()
        warmGen++
        _warm.value = null
        prewarm(target)
    }

    fun prewarm(target: DetailsTarget) {
        if (target.fromLibrary) return // Play uses the library's copy
        val profile = ApiClient.profileId
        // A prefetch told to stream (Stream Instead) is not this page's warm-up.
        warmed?.let { if (it.titleId == target.titleId && it.profile == profile && !it.noLibraryCopy && System.currentTimeMillis() - it.started < 600_000) return }
        // No episode or start point: the server targets the series' next-up episode.
        val body = body(PlaybackRequest(target))
        _warm.value = WarmPrequeue(target.titleId, profile, WarmPrequeue.Phase.RESOLVING)
        val gen = ++warmGen
        warmJob?.cancel()
        val task = scope.async {
            // "Library copy" picked: the prequeue tells the server (it plays the file, no search),
            // even with prequeue on open off, or the server would keep the old pick.
            val libraryPicked = QualityPresetPicks.picked(target) == QualityPresetChoices.LIBRARY
            val id = if (libraryPicked || runCatching { ApiClient.playbackSettings().prequeueOnOpen }.getOrDefault(false)) {
                runCatching { start(body, target).prequeueId }.getOrNull()
            } else null
            if (gen != warmGen) return@async id
            if (id == null) settleWarm(target.titleId, profile, WarmPrequeue.Phase.UNAVAILABLE, null)
            else warmJob = scope.launch { watchWarm(id, body, target.titleId, profile, gen) }
            id
        }
        warmed = Warmed(target.titleId, profile, System.currentTimeMillis(), task)
    }

    /**
     * Follows the details prequeue until it settles, for the page's Audio & Subtitles button.
     * If the server drops it (404: replaced by another prequeue for the same title, or
     * restarted), asks once more, since the server hands back whatever entry now holds that
     * title, then gives up rather than polling a dead id until the deadline.
     */
    private suspend fun watchWarm(firstId: String, body: JsonObject, titleId: String, profile: String, gen: Int) {
        var id = firstId
        var restarted = false
        val deadline = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < deadline && gen == warmGen && _warm.value?.let { it.titleId == titleId && it.profile == profile } == true) {
            try {
                val status = ApiClient.prequeueStatus(id)
                if (status.status == "ready") {
                    AppLog.i("Prequeue", "details prequeue $id ready: ${status.audioTracks?.size ?: 0} audio, ${status.subtitleTracks?.size ?: 0} subtitles")
                    return settleWarm(titleId, profile, WarmPrequeue.Phase.READY, status)
                }
                if (status.status == "failed" || status.status == "expired") break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isGone(e)) {
                    AppLog.w("Prequeue", "details prequeue $id status failed: ${e.message}")
                } else if (restarted) {
                    AppLog.w("Prequeue", "details prequeue $id gone again after restart")
                    break
                } else {
                    restarted = true
                    val next = runCatching { ApiClient.startPrequeue(body).prequeueId }.getOrNull() ?: break
                    AppLog.w("Prequeue", "details prequeue $id gone on the server; following $next")
                    id = next
                    // Play adopts the live prequeue, not the dropped one.
                    warmed?.takeIf { it.titleId == titleId && it.profile == profile && it.prequeue != null }
                        ?.prequeue = CompletableDeferred(next)
                    continue
                }
            }
            delay(1500)
        }
        if (gen != warmGen) return
        AppLog.i("Prequeue", "details prequeue $id unavailable")
        settleWarm(titleId, profile, WarmPrequeue.Phase.UNAVAILABLE, null)
    }

    /** The server no longer has the prequeue (404 "not found or expired"). */
    private fun isGone(e: Exception): Boolean = e is ApiError && e.statusCode == 404

    private fun settleWarm(titleId: String, profile: String, phase: WarmPrequeue.Phase, status: PrequeueStatus?) {
        val w = _warm.value ?: return
        if (w.titleId == titleId && w.profile == profile && w.phase == WarmPrequeue.Phase.RESOLVING) {
            _warm.value = w.copy(phase = phase, status = status)
        }
    }

    /**
     * Starts resolving the next episode near the end of this one, so Up Next starts quickly;
     * [resolve] adopts it like a details-page prewarm.
     */
    fun prefetch(request: PlaybackRequest) {
        if (request.preferredLibraryVersion != null) return // plays its library copy
        val profile = ApiClient.profileId
        val body = body(request)
        val task = scope.async {
            if (!ApiClient.playbackSettings().prequeueOnOpen) return@async null
            runCatching { start(body, request.title).prequeueId }.getOrNull()
        }
        warmed = Warmed(request.title.titleId, profile, System.currentTimeMillis(), task, request.noLibraryCopy)
    }

    /** The ready prequeue for `request`: a warm-up for it when one is usable, else a fresh one. */
    suspend fun resolve(request: PlaybackRequest): PrequeueStatus {
        val w = warmed
        val pendingPrequeue = w?.prequeue
        if (w != null && w.titleId == request.title.titleId && w.profile == ApiClient.profileId &&
            w.noLibraryCopy == request.noLibraryCopy && pendingPrequeue != null) {
            w.prequeue = null
            pendingPrequeue.await()?.let { id ->
                try {
                    return await(id, request.title.titleId, request.episode)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A different episode than the one asked for, or expired / failed: start fresh.
                }
            }
        }
        val body = body(request)
        return try {
            await(start(body, request.title).prequeueId, request.title.titleId)
        } catch (e: ApiError) {
            // Dropped on the server mid-resolve: ask once more; the server returns whichever
            // entry now holds this title (an in-flight one is reused, not restarted).
            if (!isGone(e)) throw e
            AppLog.w("Prequeue", "prequeue gone on the server; restarting once")
            await(start(body, request.title).prequeueId, request.title.titleId)
        }
    }

    /**
     * Starts a prequeue; a quality preset the server refuses for the title (400 / 403: the
     * device's pick isn't offered or allowed for it) is dropped for the title and its own
     * choice used instead.
     */
    private suspend fun start(body: JsonObject, title: DetailsTarget) = try {
        ApiClient.startPrequeue(body)
    } catch (e: ApiError) {
        if ("qualityPreset" !in body || (e.statusCode != 400 && e.statusCode != 403)) throw e
        QualityPresetPicks.reject(title)
        ApiClient.startPrequeue(JsonObject(body - "qualityPreset"))
    }

    private fun body(request: PlaybackRequest): JsonObject = buildJsonObject {
        val t = request.title
        put("titleId", t.titleId)
        put("titleName", t.name)
        put("mediaType", if (t.isMovie) "movie" else "series")
        put("userId", ApiClient.profileId)
        put("clientId", Config.clientId)
        put("reason", "details")
        put("skipHLS", true)
        t.imdbId?.let { put("imdbId", it) }
        t.tmdbId?.let { put("tmdbId", it) }
        t.tvdbId?.let { put("tvdbId", it) }
        t.year?.let { put("year", it) }
        request.episode?.let { ep ->
            put("seasonNumber", ep.season)
            put("episodeNumber", ep.episode)
            ep.absolute?.takeIf { it > 0 }?.let { put("absoluteEpisodeNumber", it) }
            ep.numbering?.let { n ->
                put("numbering", buildJsonObject {
                    put("seriesId", n.seriesId)
                    n.ordering?.takeIf { it.isNotEmpty() }?.let { put("ordering", it) }
                })
            }
        }
        request.startPosition?.let { put("startOffset", it) }
        // The device's quality preset (or a "Library copy" pick): the server ranks with it.
        QualityPresetPicks.picked(t)?.let { put("qualityPreset", it) }
        if (request.noLibraryCopy) put("noLibraryCopy", true)
    }

    /**
     * Polls a prequeue until its stream is ready. With `episode`, gives up straight away if
     * the prequeue is resolving a different one.
     */
    private suspend fun await(id: String, titleId: String, episode: PlaybackRequest.EpisodeInfo? = null): PrequeueStatus {
        val deadline = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < deadline) {
            val status = ApiClient.prequeueStatus(id)
            if (episode != null && (status.targetEpisode?.seasonNumber != episode.season ||
                    status.targetEpisode.episodeNumber != episode.episode)) {
                throw ApiError.NotReady(tr("Prequeue is for a different episode"))
            }
            when (status.status) {
                "ready" -> {
                    if (status.streamPath.isNullOrEmpty()) throw ApiError.NotReady(tr("Stream resolved without a path"))
                    return status
                }
                "failed", "expired" -> throw ApiError.NotReady(failureMessage(titleId, status.error))
                else -> describe(status).let { (s, d) -> progress(s, d) }
            }
            delay(750)
        }
        throw ApiError.NotReady(tr("Timed out waiting for a stream"))
    }

    /** The prequeue's error; when a quality preset ranked the title, says that nothing matched it. */
    private fun failureMessage(titleId: String, error: String?): String {
        QualityPresetPicks.activeName(titleId)?.let { return QualityPresetPicks.noMatchMessage(it) }
        return error ?: tr("No playable stream found")
    }

    /** A friendly line for the prequeue's stage, plus the release being tried when there is one. */
    private fun describe(s: PrequeueStatus): Pair<String, String?> {
        val d = s.progressDetail?.ifEmpty { null }
        return when (s.progressStage ?: s.status) {
            "queued", "metadata" -> tr("Starting…") to null
            "searching" -> tr("Searching…") to null
            "ranking", "preparing_candidates" -> tr("Ranking…") to null
            "resolving_candidate", "waiting_provider" -> tr("Fetching…") to d
            "validating_candidate" -> tr("Checking…") to d
            "analyzing_media", "probing", "selecting_tracks" -> tr("Inspecting…") to null
            "preparing_playback" -> tr("Preparing…") to null
            else -> tr("Searching…") to null
        }
    }
}
