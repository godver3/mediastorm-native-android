package com.strmr.tv.player

import com.strmr.tv.api.DetailsTarget
import com.strmr.tv.api.EpisodeNumbering
import com.strmr.tv.api.StartPoint
import com.strmr.tv.api.episodeCode
import com.strmr.tv.library.LibraryVersion
import com.strmr.tv.library.LibraryVersions
import java.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Everything needed to resolve, play and report progress for one movie or episode. */
data class PlaybackRequest(
    val title: DetailsTarget,
    val episode: EpisodeInfo? = null,
    /** Resume point; null plays from the start. */
    val start: StartPoint? = null,
    /** Backdrops for the stream-start screen, the episode still first. */
    val backdrops: List<String> = emptyList(),
    val logoUrl: String? = null,
    /** The aired episodes after [episode], in order; the player offers the first as Up Next. */
    val following: List<EpisodeInfo> = emptyList(),
    /**
     * The title's copies in the profile's libraries: Play and Up Next play a movie's or an
     * episode's copy when it has one, without the prequeue.
     */
    val library: LibraryVersions? = null,
    /** The copy this playback uses (picked in the Versions list, or set as it starts). */
    val libraryVersion: LibraryVersion? = null,
    /**
     * Sources [AutoSwitch] has already moved off (or failed to start) for this title, by guid
     * and release name, so a switch never goes back to one; and how many switches it has made.
     */
    val autoSwitchTried: Set<String> = emptySet(),
    val autoSwitchCount: Int = 0,
    /**
     * Auto Switch: the prequeue the source this playback moved off came from, and the source it
     * moved to. Once that source plays, it's adopted into the prequeue so the next Play starts there.
     */
    val migrationAdoption: MigrationAdoption? = null,
    /** The playback speed picked in the player, carried into Up Next and a source switch (a new playback starts at 1x). */
    val speed: Float = 1f,
    /** A Live TV recording (its server ID): its commercial breaks can be skipped. */
    val recordingId: String? = null,
    /** Stream Instead: the server must not answer with a local library copy either. */
    val noLibraryCopy: Boolean = false,
) {
    data class EpisodeInfo(
        val season: Int,
        val episode: Int,
        val absolute: Int? = null,
        val name: String? = null,
        /** The server's canonical progress item ID, when the episode came from `/details-bundle`. */
        val itemId: String? = null,
        val imageUrl: String? = null,
        val overview: String? = null,
        /** The ordering [season] / [episode] are in (the details page's episode order). */
        val numbering: EpisodeNumbering? = null,
    ) {
        val code: String get() = episodeCode(season, episode)
    }

    val isEpisode: Boolean get() = episode != null
    val progressMediaType: String get() = if (isEpisode) "episode" else "movie"

    /** The copy to play: the one picked, else this movie's or episode's best. */
    val preferredLibraryVersion: LibraryVersion?
        get() = libraryVersion ?: library?.best(episode?.season, episode?.episode)

    /**
     * An unmatched library file (a home video): its progress is keyed by its stream path, as in
     * the Expo app, since no catalog id names it.
     */
    val isUnmatchedLibraryFile: Boolean get() = libraryVersion != null && !title.hasCatalogIds

    /** Exact start position in seconds (a percentage resume is applied once the duration is known). */
    val startPosition: Double? get() = (start as? StartPoint.Seconds)?.value

    /**
     * Movies report under their title ID; episodes use the server's `itemId` verbatim, or
     * null so the server derives it from series + season + episode.
     */
    val progressItemId: String? get() = if (episode == null) title.titleId else episode.itemId

    /** Identifies what a prequeue resolves: the title, the episode (in its ordering) and the start point. */
    val prequeueKey: String
        get() = listOf(title.titleId, episode?.code ?: "", episode?.numbering?.ordering ?: "",
                       startPosition?.toLong()?.toString() ?: "").joinToString("|")

    /** The next episode from the start, its still leading the loading art; null when there is none. */
    val nextEpisode: PlaybackRequest?
        get() {
            val next = following.firstOrNull() ?: return null
            val art = listOfNotNull(next.imageUrl) + backdrops.filter { it != episode?.imageUrl && it != next.imageUrl }
            // It plays its own library copy, if it has one. Auto Switch starts over: its tries and
            // its switch limit belong to one episode, not the run.
            return copy(episode = next, start = null, following = following.drop(1), backdrops = art, libraryVersion = null,
                        autoSwitchTried = emptySet(), autoSwitchCount = 0, migrationAdoption = null)
        }

    val displayTitle: String get() = episode?.let { "${title.name} · ${it.code}" } ?: title.name
    val displaySubtitle: String? get() = episode?.name

    /**
     * What the server's stream tracker reads off `/api/video/stream` to put this playback on
     * the admin dashboard and match it to its progress heartbeats. Episodes without a server
     * itemId send `{series}:SxxEyy`, as the Expo app does.
     */
    val streamMetadataQuery: Map<String, String>
        get() = buildMap {
            val t = title
            put("mediaType", progressMediaType)
            put("titleId", t.titleId)
            t.tmdbId?.let { put("tmdb", it) }
            t.imdbId?.let { put("imdb", it) }
            t.tvdbId?.let { put("tvdb", it) }
            t.year?.let { put("year", it.toString()) }
            // Absolute art only: a library poster's server path means nothing in a notification.
            t.posterUrl?.takeIf { it.startsWith("http") }?.let { put("posterUrl", it) }
            put("title", t.name)
            if (episode != null) {
                put("itemId", episode.itemId ?: "${t.titleId}:${episode.code}")
                put("seriesId", t.titleId)
                put("seriesName", t.name)
                put("seasonNumber", episode.season.toString())
                put("episodeNumber", episode.episode.toString())
                episode.name?.takeIf { it.isNotEmpty() }?.let { put("episodeName", it) }
            } else {
                put("itemId", t.titleId)
                put("movieName", t.name)
            }
        }

    /** [streamMetadataQuery] for the stream at `path`: an unmatched library file goes by its path. */
    fun streamMetadata(path: String): Map<String, String> =
        if (isUnmatchedLibraryFile) streamMetadataQuery - setOf("seriesId", "titleId") + ("itemId" to path) else streamMetadataQuery

    /**
     * The `/history/progress` body for a position in this playback. A library file's
     * `sourcePath` is how the server knows to report the playback to Plex or Jellyfin; a
     * stream's, with [stream], is what the server weighs its stall and failure reports for that
     * source against (answering with `migrationRequested`).
     */
    fun progressReport(
        position: Double, duration: Double, paused: Boolean, ended: Boolean, sourcePath: String? = null,
        stream: StreamHealth = StreamHealth(),
    ): JsonObject = buildJsonObject {
        val t = title
        put("mediaType", progressMediaType)
        put("position", position)
        put("duration", duration)
        put("timestamp", Instant.now().toString())
        put("isPaused", paused)
        put("playbackEnded", ended)
        put("isBuffering", stream.buffering)
        sourcePath?.let { put("sourcePath", it) }
        stream.bufferAheadSeconds?.let { put("bufferAheadSeconds", it) }
        stream.requiredMbps?.let { put("requiredBandwidthMbps", it) }
        if (isUnmatchedLibraryFile && sourcePath != null) {
            // Keyed by the stream path, with no catalog ids (the Expo app's rule).
            put("itemId", sourcePath)
            if (episode != null) {
                put("seasonNumber", episode.season)
                put("episodeNumber", episode.episode)
                put("seriesName", t.name)
                episode.name?.let { put("episodeName", it) }
            } else {
                put("movieName", t.name)
            }
            return@buildJsonObject
        }
        put("externalIds", buildJsonObject {
            put("titleId", t.titleId)
            t.tmdbId?.let { put("tmdb", it) }
            t.imdbId?.let { put("imdb", it) }
            t.tvdbId?.let { put("tvdb", it) }
        })
        // Episodes without a server itemId: the server derives it from seriesId + season + episode.
        progressItemId?.let { put("itemId", it) }
        t.year?.let { put("year", it) }
        if (episode != null) {
            put("seasonNumber", episode.season)
            put("episodeNumber", episode.episode)
            put("seriesId", t.titleId)
            put("seriesName", t.name)
            episode.name?.let { put("episodeName", it) }
        } else {
            put("movieName", t.name)
        }
        t.posterUrl?.takeIf { it.startsWith("http") }?.let { put("posterUrl", it) }
    }
}

/** How the stream is delivering, for the progress heartbeat. */
data class StreamHealth(
    val buffering: Boolean = false,
    /** Seconds buffered ahead of the playhead. */
    val bufferAheadSeconds: Double? = null,
    /** The bitrate the source needs to keep up. */
    val requiredMbps: Double? = null,
)

/** A source Auto Switch moved to, to hand back to the prequeue it replaced. */
data class MigrationAdoption(val prequeueId: String, val result: com.strmr.tv.api.SourceResult)
