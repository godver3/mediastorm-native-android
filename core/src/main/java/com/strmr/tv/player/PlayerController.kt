package com.strmr.tv.player

import com.strmr.tv.app.AppBuild
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.ApiError
import com.strmr.tv.api.SourceResult
import com.strmr.tv.api.StartPoint
import com.strmr.tv.api.mediaHeaders
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.AppLog
import com.strmr.tv.live.LiveCatchups
import com.strmr.tv.player.dv7.Dv7Playback
import com.strmr.tv.ui.settings.PlaybackDebugFlag
import com.strmr.tv.ui.settings.PlaybackDebugFlags
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * One playback: ExoPlayer on the raw stream (platform decoders first, the FFmpeg extension
 * for audio the box can't decode, passthrough where the sink supports it), the server's track
 * choice applied once the tracks are known, the resume point, and progress every 10 s.
 */
@OptIn(UnstableApi::class)
class PlayerController(
    context: Context,
    val session: PlayerSession,
    /**
     * Holds the start until it calls back (Match Frame Rate switching the display first, so the
     * HDMI resync lands before playback rather than during it); null starts at once.
     */
    startGate: ((start: () -> Unit) -> Unit)? = null,
    private val onVideoFormat: (Format) -> Unit,
) {
    /** What plays; channel up / down moves it on to the next channel ([stepChannel]). */
    var request by mutableStateOf(session.request)
        private set
    val player: ExoPlayer
    val isPlaying = MutableStateFlow(false)
    val buffering = MutableStateFlow(true)
    val tracks = MutableStateFlow(Tracks.EMPTY)
    val error = MutableStateFlow<String?>(null)
    val ended = MutableStateFlow(false)
    /** Position and duration (0 until known), ticked by the clock for the chrome. */
    val position = MutableStateFlow(0L)
    val duration = MutableStateFlow(0L)
    val speed = MutableStateFlow(1f)
    /**
     * A live channel whose server session keeps a timeshift window: it pauses, seeks inside the
     * window and returns to live ([goLive]). False for a direct stream or with timeshift off.
     */
    val timeshift = MutableStateFlow(session.isLive && session.liveStream?.timeshift == true)
    /** How far behind the live edge a timeshift channel plays, in ms (0 at the edge), ticked by the clock. */
    val behindLive = MutableStateFlow(0L)
    /** A switch between the channel and its catch-up archive is loading. */
    val switching = MutableStateFlow(false)
    /** A short message over the player (a catch-up that couldn't open), cleared by the chrome. */
    val notice = MutableStateFlow<String?>(null)
    /** Info's Source row: the session's, then the channel a channel step tuned (the session keeps the first). */
    val sourceLabel = MutableStateFlow(session.sourceLabel)
    /** The player's controls are on screen (set by the chrome): the Watch Together presence strip follows them. */
    val controlsVisible = MutableStateFlow(false)
    /** Set when playback moves on to the next episode; the activity closes and starts it. */
    val advanceTo = MutableStateFlow<PlaybackRequest?>(null)
    /** Set by Switch Source; the activity closes and resumes on the chosen source. */
    val switchTo = MutableStateFlow<SourceSwitchRequest?>(null)
    /** The cues on screen, drawn by [SubtitleOverlay] in the device's style. */
    val cues = MutableStateFlow<List<Cue>>(emptyList())
    /** The video's display aspect (0 until known), so subtitles sit on the picture. */
    val videoAspect = MutableStateFlow(0f)
    /** The selected video and audio tracks' formats (null until known), for the Info panel's stream details. */
    val videoFormat = MutableStateFlow<Format?>(null)
    val audioFormat = MutableStateFlow<Format?>(null)

    /**
     * The track preferences after this device's overrides (Settings › Playback). A library file
     * has no server choice to map: the profile's languages pick both kinds here.
     */
    val effectiveTracks = when {
        session.manualTracks -> EffectiveTracks.resolve(session.tracks, session.playback, null, null, null)
        session.pickTracksOnDevice -> EffectiveTracks.current(null, session.playback).copy(clientAudio = true, clientSubtitles = true)
        else -> EffectiveTracks.current(session.tracks, session.playback)
    }
    private val prefs = TrackPreferences(session.tracks, effectiveTracks)
    private var prefsApplied = false
    private var startApplied = false
    private var audioRetried = false
    /** The playback's main-thread scope, cancelled shortly after [release]. */
    val scope = MainScope()
    internal val progress: ProgressReporter
    /** A downloaded or translated subtitle, drawn in place of ExoPlayer's cues while selected. */
    val external = ExternalSubtitles(scope, { player.currentPosition }) { cues.value = it }
    val online = OnlineSubtitles(this, scope)
    private val autoSwitch = AutoSwitch(this)

    /** Match Frame Rate switched the display mode: the resync's hitch isn't counted as a stall. */
    fun displayModeSwitched() = autoSwitch.resettle()

    /**
     * Seek previews, for a resolved stream or a finished recording (`recording:{id}`); not
     * trailers, live, a recording still being written, or a downloaded file.
     */
    val thumbnails: PlaybackThumbnails? = when {
        session.isLive || session.localFile -> null
        session.reportsProgress -> session.streamPath
        request.recordingId != null && session.growingRestart == null -> "recording:${request.recordingId}"
        else -> null
    }?.let { PlaybackThumbnails(it, request) }
    /** The video surface, set by the player screen's PlayerView: credits detection reads frames from it. */
    var videoSurface: android.view.SurfaceView? = null
    /** A recording still recording, over its growing HLS session (set as the player is built). */
    private var recordingHls: RecordingHls? = null
    /** A live channel: its server session, and tuning it again when the source drops (set as the player is built). */
    var liveRetune: LiveRetune? = null
        private set
    /** A live channel with provider catch-up: rewinding past what the player holds plays the archive. */
    var catchup: CatchupJoin? = null
        private set
    // Watch Together: Up Next and next-episode autoplay are the host's; guests follow its episode.
    // Recordings report no progress but get the skip pill for their commercial breaks.
    val upNext: UpNext? = if ((session.reportsProgress || request.recordingId != null) && !session.isLive &&
        com.strmr.tv.watchtogether.WatchRoomSync.launchFor(session).let { com.strmr.tv.watchtogether.WatchSyncRules.upNextAllowed(it != null, it?.isHost == true) }) {
        UpNext(request, session.streamPath?.takeIf { !session.localFile }, scope, { videoSurface }, onSkip = { seekTo(it) }) { next ->
            progress.finishByUser()
            advanceTo.value = next.copy(speed = speed.value)
        }
    } else null

    /** Watch Together: the room this playback syncs with, when opened from a lobby; null otherwise. */
    var watchRoom: com.strmr.tv.watchtogether.WatchRoomSync? = null
        private set

    private val stallLog by lazy { StallLog(player) }
    /** Debug builds' player event log; removed on release, as a handed-back player plays on. */
    private val eventLogger = androidx.media3.exoplayer.util.EventLogger()
    /** Null when switched off (Settings › Playback Debugging). */
    private val healthLog: HealthLog?
    private val audioLog: AudioHealthLog?

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying.value = playing
            if (playing) {
                liveRetune?.playing()
                progress.start()
            } else if (player.playbackState == Player.STATE_READY) report(paused = true)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                AppLog.i("Player", "paused by the system (reason=$reason)")
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            buffering.value = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
            if (state == Player.STATE_READY) applyPercentStart()
            if (state == Player.STATE_BUFFERING) liveRetune?.buffering()
            if (state == Player.STATE_ENDED && advanceTo.value == null) {
                if (upNext?.ended() == true) return
                if (watchRoom?.holdsAtEnd() == true) {
                    // A guest waits at the end for the host's next episode (the room switches it).
                    report(ended = true)
                    return
                }
                if (catchup?.ended() == true) return
                recordingHls?.let { hls ->
                    hls.ended { ended.value = true }
                    return
                }
                liveRetune?.let { live ->
                    live.ended()
                    return
                }
                report(ended = true)
                ended.value = true
            }
        }

        override fun onTracksChanged(next: Tracks) {
            tracks.value = next
            if (!prefsApplied && !next.isEmpty) {
                prefsApplied = true
                player.trackSelectionParameters = prefs.apply(next, player.trackSelectionParameters)
                if (session.manualTracks) {
                    val audio = player.trackSelectionParameters.overrides.values.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
                    AppLog.i("ManualTracks", "player applied: audio=${audio?.mediaTrackGroup?.getFormat(audio.trackIndices.firstOrNull() ?: 0)?.id} " +
                        "subtitle=${prefs.subtitlePick?.format?.id} (${prefs.subtitlePick?.format?.language})")
                }
                if (effectiveTracks.clientAudio || effectiveTracks.clientSubtitles) {
                    AppLog.i("Player", "device track overrides: $effectiveTracks pick=${prefs.subtitlePick?.format?.language}")
                }
                session.carried?.let { carried ->
                    player.trackSelectionParameters = carried.apply(next, player.trackSelectionParameters)
                    AppLog.i("SourceSwitch", "carried tracks applied: $carried")
                }
                online.tracksReady(next, prefs.subtitlePick)
            }
            next.ofType(C.TRACK_TYPE_VIDEO).firstOrNull { it.selected }?.let {
                videoFormat.value = it.format
                onVideoFormat(it.format)
            }
            audioFormat.value = next.ofType(C.TRACK_TYPE_AUDIO).firstOrNull { it.selected }?.format
        }

        override fun onCues(cueGroup: CueGroup) {
            if (!external.selected.value) cues.value = cueGroup.cues
        }

        override fun onVideoSizeChanged(size: VideoSize) {
            if (size.width > 0 && size.height > 0) videoAspect.value = size.width * size.pixelWidthHeightRatio / size.height
        }

        override fun onPlayerError(e: PlaybackException) {
            // A passthrough track the output refused: PassthroughGuard now offers PCM, so prepare again once.
            if (e.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED && !audioRetried) {
                audioRetried = true
                AppLog.w("Player", "audio output failed (${e.message}); retrying with decoded audio")
                player.prepare()
                return
            }
            // A platform audio decoder that rejects the stream (Atmos on some phones): FFmpeg takes over.
            AudioDecoderFallback.exclude(e)?.let { decoder ->
                AppLog.w("Player", "audio decoder $decoder failed (${e.message}); retrying with FFmpeg")
                player.prepare()
                return
            }
            if (catchup?.failed(e.message ?: e.errorCodeName) == true) return
            // A live stream that fell behind its window rejoins at the live edge.
            if (session.isLive && e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                AppLog.w("Player", "behind the live window; rejoining")
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            if (liveRetune?.failed(e) == true) {
                AppLog.w("Player", "live source error ${e.errorCodeName}: ${e.message}")
                return
            }
            AppLog.e("Player", "playback error ${e.errorCodeName}: ${e.message}", e)
            // A source that can't be read or parsed fails the same way on every retry (a release
            // with missing Usenet articles): try the next ranked source before the error screen.
            if (!session.isLive && AutoSwitch.switchesOnError(e.errorCode) &&
                autoSwitch.trigger("player error ${e.errorCodeName}") { showError(e) }) return
            showError(e)
        }

        private fun showError(e: PlaybackException) {
            thumbnails?.cancel()
            error.value = e.message ?: e.errorCodeName
        }
    }

    /** Pauses for a display mode switch; what it returns plays again if it was playing. */
    fun pauseForSwitch(): () -> Unit {
        val wasPlaying = player.playWhenReady
        player.pause()
        return { if (wasPlaying && !released) player.play() }
    }

    /** Set by [release]; a start the gate lets go of afterwards is dropped. */
    private var released = false
    /** Live TV watch time for the dashboard (VOD time rides on [progress]). */
    private val liveWatch = if (session.isLive) LiveWatchReporter(scope, { liveRetune?.channel ?: session.liveChannel }) { player.isPlaying }.also { it.start() } else null

    init {
        // The audio offset is per stream: this one's saved value, 0 when it has none.
        AudioOffsetStore.activate(AudioOffsetKeys.of(session))
        // The guide preview's player when this is its channel, already playing (LiveGuidePreview).
        player = session.adoptedPlayer ?: PlayerFactory.build(context)
        player.addListener(listener)
        if (PlaybackDebugFlags.on(PlaybackDebugFlag.STALL_LOG)) player.addListener(stallLog)
        healthLog = if (PlaybackDebugFlags.on(PlaybackDebugFlag.HEALTH_LOG)) HealthLog(context, player) else null
        healthLog?.let { player.addAnalyticsListener(it); it.start(scope) }
        audioLog = if (PlaybackDebugFlags.on(PlaybackDebugFlag.AUDIO_LOG)) AudioHealthLog(context, player) else null
        audioLog?.let { player.addAnalyticsListener(it); it.start(scope) }
        progress = ProgressReporter(player, session, scope, onMigration = { autoSwitch.trigger(it) }, onStopped = {
            AppLog.i("Player", "stopped from the server dashboard")
            PlaybackCoordinator.errorMessage.value = ApiError.STOPPED_BY_ADMIN
            ended.value = true
        }, onHealthy = { autoSwitch.adoptIfSettled() })
        recordingHls = session.growingRestart?.let { RecordingHls(player, scope, session.liveSessionId, it) }
        liveRetune = session.retuneLive?.let {
            LiveRetune(player, scope, session.liveSessionId, session.liveChannel, it, ::liveGaveUp, session.liveStream) { next ->
                timeshift.value = next.timeshift
                // A retune onto another channel plays that channel's offset; the same channel keeps it.
                liveRetune?.channel?.id?.let { id ->
                    val k = AudioOffsetKeys.live(id)
                    if (k != AudioOffsetStore.key) AudioOffsetStore.activate(k)
                }
            }
        }
        catchup = session.liveChannel?.takeIf { session.isLive && LiveCatchups.window(it) > 0 }?.let { CatchupJoin(this, it) }
        // Debug builds log every player event under the EventLogger tag.
        if (AppBuild.DEBUG) player.addAnalyticsListener(eventLogger)
        if (session.adoptedPlayer != null) {
            // Already playing: take up its state, and let Match Frame Rate see its format now.
            isPlaying.value = player.isPlaying
            buffering.value = player.playbackState != Player.STATE_READY
            listener.onTracksChanged(player.currentTracks)
            player.videoFormat?.let(onVideoFormat)
            player.play()
        } else {
            // A growing recording's playlist plays from its start (0), not its live edge.
            recordingHls?.let { player.setMediaItem(it.mediaItem(session.url), 0) }
                ?: player.setMediaItem(Timeshift.mediaItem(session.url, timeshift.value))
            request.startPosition?.let { player.seekTo((it * 1000).toLong()) }
            // Up Next / Switch Source: the previous playback's speed (live always plays at 1x).
            if (request.speed != 1f && !session.isLive) setSpeed(request.speed)
            // Buffering goes ahead while the gate holds; only the start waits for it.
            player.playWhenReady = startGate == null
            player.prepare()
            startGate?.invoke { if (!released) player.play() }
        }
        autoSwitch.start()
        watchRoom = com.strmr.tv.watchtogether.WatchRoomSync.attach(this)
        AppLog.i("Player", "play ${request.displayTitle} start=${request.start?.label ?: "0"}")
        thumbnails?.start(scope) {
            val video = tracks.value.ofType(C.TRACK_TYPE_VIDEO).firstOrNull { it.selected }?.format
            PlaybackThumbnails.Context(duration.value, player.currentPosition, buffering.value,
                                       hdr = video?.isHdr == true, dolbyVision = video?.isDolbyVision == true)
        }
    }

    /** Position for the chrome, skip segments and up next. */
    private val clock: Job = scope.launch {
        while (isActive) {
            position.value = player.currentPosition
            duration.value = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            if (timeshift.value && catchup?.inArchive?.value != true) behindLive.value = Timeshift.behindLiveMs(player)
            catchup?.tick()
            upNext?.tick(position.value, duration.value, player.isPlaying)
            delay(250)
        }
    }

    /** Seeking is possible: anything but live, or live with a timeshift window or catch-up. */
    val seekable: Boolean get() = !session.isLive || timeshift.value || catchup?.timeline?.value != null

    /**
     * Channel up (+1) / down (−1) through the Live page's list ([LiveLineup]): the player stays
     * and the next channel is tuned in place ([LiveRetune.switchChannel]), its title and
     * catch-up bar with it.
     */
    /** Channel up / down has been used: a failing channel no longer closes the player. */
    private var hasSteppedChannel = false

    /** Tunes [next] in place (channel up / down, the channel drawer). */
    fun switchChannel(next: com.strmr.tv.live.LiveChannel, program: com.strmr.tv.live.EpgProgram?) {
        val retune = liveRetune ?: return
        if (next.id == retune.channel?.id && catchup?.inArchive?.value != true) return
        hasSteppedChannel = true
        // The session still names the channel the player opened on: Info and the audio offset follow the new one.
        sourceLabel.value = StreamInfo.live(next.name)
        AudioOffsetStore.activate(AudioOffsetKeys.live(next.id))
        request = request.copy(title = request.title.copy(titleId = next.id, name = program?.title ?: next.name, logoUrl = next.logoUrl))
        catchup?.release()
        catchup = next.takeIf { LiveCatchups.window(it) > 0 }?.let { CatchupJoin(this, it) }
        behindLive.value = 0
        retune.switchChannel(next, PlaybackCoordinator.liveTuner(next, program?.title), CHANNEL_STEP_SETTLE_MS)
    }

    /** The bar's programme on a catch-up channel; scrubbing then works in ms from its start. */
    private val programme: ProgrammeTimeline? get() = catchup?.timeline?.value

    /** Where a scrub starts, and how far it can go, in the bar's terms. */
    fun scrubPosition(): Long = programme?.positionMs ?: player.currentPosition
    fun scrubEnd(): Long = programme?.availableMs ?: duration.value.let { if (it > 0) it - 1_000 else Long.MAX_VALUE }

    /** Remote rewind / fast forward. */
    fun skip(deltaMs: Long) = seekTo(scrubPosition() + deltaMs)

    /** Back to the live edge: a timeshift channel's, or the channel again from its catch-up archive. */
    fun goLive() {
        catchup?.let { return it.goLive() }
        if (!timeshift.value) return
        AppLog.i("Player", "timeshift: back to live from ${behindLive.value / 1000}s behind")
        player.seekToDefaultPosition()
        player.play()
        behindLive.value = 0
    }

    fun seekTo(ms: Long) {
        if (!seekable) return
        programme?.let { return catchup!!.seek(ms.coerceIn(0, it.availableMs)) }
        val end = duration.value.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo(ms.coerceIn(0, end))
        position.value = player.currentPosition
    }

    fun setSpeed(value: Float) {
        player.setPlaybackSpeed(value)
        speed.value = value
    }

    /** A percentage resume (Trakt import) once the duration is known. */
    private fun applyPercentStart() {
        if (startApplied) return
        startApplied = true
        val start = request.start as? StartPoint.Percent ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: return
        player.seekTo((duration * start.value / 100).toLong())
    }

    /** A live channel that couldn't be kept on air closes, its message over the page beneath (as on tvOS). */
    private fun liveGaveUp(message: String) {
        // Surfing: a channel that won't play says so on its cover and the player stays, so the
        // next channel is a press away ([stepChannel]).
        // A stop by the server admin closes the player even after a step.
        if (hasSteppedChannel && message != ApiError.STOPPED_BY_ADMIN) {
            AppLog.w("Live", "channel failed after a step: $message")
            player.stop()
            liveRetune?.note?.value = message
            liveRetune?.reconnecting?.value = true
            return
        }
        PlaybackCoordinator.errorMessage.value = message
        ended.value = true
    }

    fun report(paused: Boolean = false, ended: Boolean = false, closing: Boolean = false) =
        progress.report(paused, ended, closing)

    /**
     * Switch Source: the position and the playing audio / subtitle languages go with the
     * request; the activity closes this playback (saving the position) and starts the other.
     */
    fun switchSource(source: SourceResult) {
        val position = player.currentPosition
        val carried = CarriedTracks.capture(player.currentTracks, player.trackSelectionParameters, external.selected.value, online.offChosen)
        AppLog.i("SourceSwitch", "switch from \"${session.releaseName}\" to \"${source.title}\" at ${position / 1000}s carried=$carried")
        switchTo.value = SourceSwitchRequest(SourceSwitchRules.resumeAt(request, position).copy(speed = speed.value), source, carried)
    }

    /** Saves the position and lets go of the player; returns the last report, still finishing. */
    fun release(): Job? {
        released = true
        // First: the player stopping isn't a pause for the room.
        watchRoom?.stop()
        if (!ended.value && advanceTo.value == null) report(paused = true, closing = true)
        clock.cancel()
        online.cancel()
        external.cancel()
        thumbnails?.cancel()
        upNext?.cancel()
        autoSwitch.cancel()
        progress.stop()
        liveWatch?.stop()
        // The guide's preview carries on with the channel, or each stops its server session.
        val back = GuidePreviewHandBack.offer(this)
        recordingHls?.release()
        catchup?.release()
        if (back == null) liveRetune?.release()
        stallLog.summary()
        healthLog?.let { it.stop(); player.removeAnalyticsListener(it) }
        audioLog?.let { it.stop(); player.removeAnalyticsListener(it) }
        player.removeListener(listener)
        player.removeListener(stallLog)
        player.removeAnalyticsListener(eventLogger)
        if (back == null) player.release() else back()
        // Let the last report finish on its own.
        MainScope().launch { delay(5_000); scope.cancel() }
        return progress.lastReport
    }

}

private val Format.isDolbyVision: Boolean
    get() = sampleMimeType == androidx.media3.common.MimeTypes.VIDEO_DOLBY_VISION ||
        codecs?.let { it.startsWith("dvh") || it.startsWith("dva") } == true

private val Format.isHdr: Boolean
    get() = colorInfo?.colorTransfer.let { it == C.COLOR_TRANSFER_ST2084 || it == C.COLOR_TRANSFER_HLG }

/** Channel up / down: a run of presses tunes only the channel it ends on. */
private const val CHANNEL_STEP_SETTLE_MS = 600L
