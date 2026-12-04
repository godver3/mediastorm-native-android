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
import androidx.media3.exoplayer.DefaultLoadControl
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

/** The playback player, built the same for the player screen and the guide's preview (LiveGuidePreview). */
@OptIn(UnstableApi::class)
object PlayerFactory {
    fun build(context: Context): ExoPlayer {
        // Passthrough only where the output takes it (not Bluetooth); PCM otherwise.
        val renderers = PassthroughGuard.renderersFactory(context)
            // Platform decoders first; the FFmpeg extension (TrueHD, DTS…) when none can.
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(AudioDecoderFallback.selector)
        val http = OkHttpDataSource.Factory(ApiClient.http).setDefaultRequestProperties(ApiClient.mediaHeaders)
        // HTTP(S) through OkHttp as before; `file://` (a phone's downloaded copy) from disk.
        val dataSource = DefaultDataSource.Factory(context, http)
        return ExoPlayer.Builder(context, renderers)
            // Dolby Vision Profile 7 rewritten for this box's decoders (player/dv7).
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource, Dv7Playback.extractorsFactory()))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(loadControl())
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setVideoChangeFrameRateStrategy(
                if (PlaybackDebugFlags.on(PlaybackDebugFlag.SURFACE_FRAME_RATE)) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
                else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF,
            )
            .build()
    }

    /**
     * ExoPlayer's buffer lives on the Java heap, and by default only its duration is bounded,
     * so a high-bitrate remux can grow it without limit. Cap it by bytes, generously: the app
     * asks for a large heap (512 MB on a Shield) and the activities release the old player
     * before the next one opens, so only one buffer is ever held.
     */
    private fun loadControl() = DefaultLoadControl.Builder()
        .setTargetBufferBytes(BUFFER_BYTES)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()

    private const val BUFFER_BYTES = 160 * 1024 * 1024
}
