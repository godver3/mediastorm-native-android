package com.strmr.tv.player

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.strmr.tv.app.AppLanguage
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.playbackSettings
import com.strmr.tv.live.LiveStream
import com.strmr.tv.ui.live.multiscreen.MultiscreenHandover
import com.strmr.tv.ui.live.multiscreen.MultiscreenLauncher
import com.strmr.tv.ui.StrmrTheme
import com.strmr.tv.ui.settings.MatchFrameRateSettings
import com.strmr.tv.ui.settings.PlaybackDebugFlag
import com.strmr.tv.ui.settings.PlaybackDebugFlags
import kotlinx.coroutines.launch

/**
 * Full-screen playback, its own activity so the system handles it as a player: the window's
 * display mode follows the video's frame rate, and leaving it (Home, sleep) saves progress and
 * returns to the details page, as the tvOS app does after a sleep.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    /** The final progress report of the released player, still finishing. */
    private var saving: kotlinx.coroutines.Job? = null
    private var frameRate: FrameRateMatcher? = null
    /** In place of [frameRate] with Playback Debugging › Old Frame Rate Matcher. */
    private var legacyFrameRate: LegacyFrameRateMatcher? = null
    private var timingLog: PlaybackTimingLog? = null
    /** Add Screen: the channel the multiscreen opens with once this player has let go. */
    private var handover: MultiscreenHandover? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        AppLanguage.attach(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = PlaybackCoordinator.pending
        if (session == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        PlaybackCoordinator.playerOpen = true
        val matcher = FrameRateMatcher(
            window, currentDisplay(),
            onSwitch = { controller?.displayModeSwitched() },
            pauseForSwitch = { controller?.pauseForSwitch() ?: {} },
        )
        val legacy = if (PlaybackDebugFlags.on(PlaybackDebugFlag.LEGACY_MATCHER)) LegacyFrameRateMatcher(window, currentDisplay()) else null
        legacyFrameRate = legacy
        frameRate = matcher.takeIf { legacy == null }
        val gate: ((() -> Unit) -> Unit)? = { start: () -> Unit -> matcher.holdStart(session.sourceFrameRate, start) }
            .takeIf { legacy == null && PlaybackDebugFlags.on(PlaybackDebugFlag.START_HOLD) }
        val c = PlayerController(this, session, startGate = gate) { format ->
            legacy?.match(format.frameRate) ?: matcher.onVideoFormat(format, session.sourceFrameRate)
        }
        controller = c
        val listensToFrames = legacy == null && PlaybackDebugFlags.on(PlaybackDebugFlag.FRAME_LISTENER)
        timingLog = PlaybackTimingLog(window, currentDisplay(), c.player, matcher.takeIf { listensToFrames }).also { it.start() }
        if (legacy == null) matchFrameRate(session, matcher)
        setContent {
            StrmrTheme {
                val ended by c.ended.collectAsState()
                val next by c.advanceTo.collectAsState()
                val switch by c.switchTo.collectAsState()
                LaunchedEffect(ended) { if (ended) finish() }
                // Watch Together: the room ended, back to its lobby (the page under the player).
                val roomEnded by androidx.compose.runtime.remember { c.watchRoom?.ended ?: kotlinx.coroutines.flow.MutableStateFlow(false) }.collectAsState()
                LaunchedEffect(roomEnded) { if (roomEnded) finish() }
                LaunchedEffect(Unit) { SubtitleStyleStore.adopt(ApiClient.playbackSettings().subtitleStyle) }
                // Up Next: close this episode (saved as finished) and start the next over its loading art.
                LaunchedEffect(next) {
                    next?.let {
                        releasePlayer()
                        finish()
                        PlaybackCoordinator.play(it)
                    }
                }
                // Switch Source: close this stream (saved at its position) and resume on the other.
                LaunchedEffect(switch) {
                    switch?.let {
                        releasePlayer()
                        finish()
                        PlaybackCoordinator.play(it.request, it.source, carried = it.carried, resolved = it.resolved)
                    }
                }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        factory = { context ->
                            PlayerView(context).apply {
                                useController = false
                                // Only the Compose chrome takes focus; the stock controller's
                                // hidden buttons would otherwise swallow D-pad keys.
                                isFocusable = false
                                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                player = c.player
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                // Subtitles are drawn by SubtitleOverlay, as the tvOS overlay draws them.
                                subtitleView?.visibility = android.view.View.GONE
                                // Credits detection copies frames from it.
                                c.videoSurface = videoSurfaceView as? android.view.SurfaceView
                            }
                        },
                        modifier = Modifier.fillMaxSize().focusProperties { canFocus = false },
                    )
                    val cues by c.cues.collectAsState()
                    val aspect by c.videoAspect.collectAsState()
                    // The device's subtitle style (Settings, or the Subtitles menu's Style picks), live.
                    SubtitleOverlay(cues, SubtitleStyleStore.style, aspect, Modifier.fillMaxSize())
                    c.watchRoom?.let { WatchRoomOverlays(it, c.controlsVisible.collectAsState().value) }
                    PlayerChrome(c, onExit = { finish() }, onAddScreen = { addScreen(c) }.takeIf { session.liveChannel != null })
                    SubtitleStatusToast(c, Modifier.align(androidx.compose.ui.Alignment.TopEnd))
                }
            }
        }
    }

    /**
     * Add Screen: an HLS session is handed to the multiscreen's first screen as is (the
     * retune gives it up, so closing this player doesn't stop it); a direct stream closes
     * with the player and the first screen tunes the channel again.
     */
    private fun addScreen(c: PlayerController) {
        // After Stremio failover, the stream now playing.
        val channel = c.liveRetune?.channel ?: c.session.liveChannel ?: return
        if (handover != null) return
        val url = c.player.currentMediaItem?.localConfiguration?.uri?.toString()
        val sessionId = url?.let { c.liveRetune?.handOver() }
        handover = MultiscreenHandover(channel, sessionId?.let { LiveStream(url, it) })
        finish()
    }

    override fun onResume() {
        super.onResume()
        PlaybackCoordinator.playerStarted()
    }

    override fun onStop() {
        super.onStop()
        // Home, sleep or another app: keep the position and go back to details.
        if (!isFinishing) finish()
    }

    /**
     * Lets go of the player now. Up Next and Switch Source release it before the next player
     * opens, not in [onDestroy] after it: two players' buffers at once filled the Shield's heap.
     */
    private fun releasePlayer() {
        val c = controller ?: return
        controller = null
        saving = c.release()
    }

    override fun onDestroy() {
        super.onDestroy()
        timingLog?.stop()
        timingLog = null
        releasePlayer()
        frameRate?.reset()
        legacyFrameRate?.reset()
        PlaybackCoordinator.playerOpen = false
        if (isFinishing) PlaybackCoordinator.playerClosed(saving)
        saving = null
        // After the release, so a direct stream's provider connection is closed first.
        handover?.let { MultiscreenLauncher.open(it) }
        handover = null
    }

    /**
     * Match Frame Rate: this device's setting, else the server's (the session's playback
     * settings, read now for live TV and recordings). Trailers keep the display as it is.
     */
    private fun matchFrameRate(session: PlayerSession, matcher: FrameRateMatcher) {
        if (session.request.title.titleId == "trailer") return matcher.enable(false)
        MatchFrameRateSettings.override?.let { return matcher.enable(it) }
        lifecycleScope.launch {
            val server = session.playback?.matchFrameRate
                ?: runCatching { ApiClient.playbackSettings().matchFrameRate }.getOrDefault(false)
            matcher.enable(MatchFrameRateSettings.enabled(server))
        }
    }

    private fun currentDisplay(): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display
        else @Suppress("DEPRECATION") windowManager.defaultDisplay
}
