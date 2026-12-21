package com.strmr.tv.player

import com.strmr.tv.app.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import com.strmr.tv.live.LiveLineup
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.strmr.tv.ui.AppIcons
import com.strmr.tv.ui.ClockText
import kotlinx.coroutines.delay

private enum class Menu { INFO, AUDIO, SUBTITLES, SUBTITLE_STYLE, SUBTITLE_SEARCH, SUBTITLE_TRANSLATE, SPEED, SOURCES, AUDIO_OFFSET, CHANNELS }

/**
 * Media3 has no TV transport UI, so this is the player's chrome in Compose for TV, laid out
 * like the tvOS transport bar: title and the Info / Audio / Subtitles / Speed buttons over a
 * progress bar with a seek preview, menus as popovers above the buttons, and Skip Intro /
 * Next Episode as a pill at the bottom right (alone while the chrome is hidden). A live
 * channel offers Add Screen ([onAddScreen]), which opens it in the multiscreen.
 *
 * Keys: Left / Right scrub (see [ScrubState]) from the bar or with the chrome hidden; select
 * plays / pauses (or commits a scrub); Down on the bar opens Info. Any key shows the chrome,
 * which hides after 5 s while playing. Back closes a menu, cancels a scrub, hides the chrome,
 * dismisses the pill, then closes the player.
 */
@Composable
fun PlayerChrome(controller: PlayerController, onExit: () -> Unit, onAddScreen: (() -> Unit)? = null) {
    val player = controller.player
    val playing by controller.isPlaying.collectAsState()
    val buffering by controller.buffering.collectAsState()
    val error by controller.error.collectAsState()
    val skip by (controller.upNext?.action ?: remember { kotlinx.coroutines.flow.MutableStateFlow<SkipAction?>(null) }).collectAsState()
    val reconnecting by (controller.liveRetune?.reconnecting ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val reconnectNote by (controller.liveRetune?.note ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }).collectAsState()
    val scope = rememberCoroutineScope()
    val scrub = remember { ScrubState(controller, scope) }
    var visible by remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(visible) { controller.controlsVisible.value = visible }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pillFocused by remember { mutableStateOf(false) }
    val scrubber = remember { FocusRequester() }
    val catcher = remember { FocusRequester() }
    val pill = remember { FocusRequester() }
    /** One per menu button; a closed menu hands focus back to the button that opened it. */
    val buttons = remember { Menu.entries.associateWith { FocusRequester() } }
    var openedFrom by remember { mutableStateOf<FocusRequester?>(null) }
    /** The row's first button (Channel − on a live channel): Up from the bar goes there. */
    val rowStart = remember { FocusRequester() }
    val live = controller.session.isLive
    // A live channel with the server's timeshift window: a scrubber over the window and Go Live.
    val timeshift by controller.timeshift.collectAsState()
    val behindLive by controller.behindLive.collectAsState()
    // A channel with provider catch-up: the bar spans the programme, and rewinding past what the
    // player holds plays the archive (CatchupJoin).
    val programme by (controller.catchup?.timeline ?: remember { kotlinx.coroutines.flow.MutableStateFlow<ProgrammeTimeline?>(null) }).collectAsState()
    val switching by controller.switching.collectAsState()
    val notice by controller.notice.collectAsState()
    val showGoLive = live && (timeshift || programme != null) && !Timeshift.isAtLive(behindLive)
    val showStartOver = live && programme.let { it != null && it.positionMs > START_OVER_MIN_MS }
    val switchable = !live && controller.session.reportsProgress && controller.session.streamPath != null
    val skipShown = skip != null && error == null
    // Settings › Up/Down Changes Channel: with the chrome hidden Up / Down step the channel, the
    // chrome opens on the row, and the seek bar takes focus only through the row's Seek button.
    val channelKeys = live && LiveLineup.available && com.strmr.tv.ui.settings.LiveChannelKeysSettings.enabled
    val canSeek = live && (timeshift || programme != null) && controller.seekable
    var seeking by remember { mutableStateOf(false) }
    // Select that opened the hidden chrome: its key-up must not then press the button that took focus.
    var swallowSelectUp by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (!visible) seeking = false }

    // Auto-hide.
    LaunchedEffect(Unit) {
        while (true) {
            if (visible && menu == null && playing && !scrub.active && System.currentTimeMillis() - lastInput > 5_000) visible = false
            delay(250)
        }
    }
    LaunchedEffect(visible, menu) {
        if (menu != null) return@LaunchedEffect
        val back = openedFrom.takeIf { visible }
        openedFrom = null
        val shown = if (channelKeys && !seeking) rowStart else scrubber
        runCatching { (back ?: if (visible) shown else if (skipShown) pill else catcher).requestFocus() }
    }
    // The pill appearing or going away: it takes the keys while the chrome is hidden.
    LaunchedEffect(skipShown) {
        if (menu != null) return@LaunchedEffect
        runCatching {
            when {
                !visible -> (if (skipShown) pill else catcher).requestFocus()
                !skipShown && pillFocused -> scrubber.requestFocus()
            }
        }
    }

    fun focusRowStart(): Boolean =
        runCatching { rowStart.requestFocus() }.isSuccess || runCatching { buttons.getValue(Menu.INFO).requestFocus() }.isSuccess

    fun open(m: Menu, from: FocusRequester) {
        openedFrom = from
        menu = m
    }

    // playWhenReady, not isPlaying: a press while buffering (a live join, a seek) must pause.
    fun togglePlay() = if (player.playWhenReady) player.pause() else player.play()
    fun show() { visible = true }

    fun activate(action: SkipAction) {
        when (action) {
            is SkipAction.Skip -> controller.skip(action.segment)
            is SkipAction.NextEpisode -> controller.upNext?.advance(action.next)
        }
    }

    /** Left / Right scrub; true when handled. */
    fun scrubKey(e: KeyEvent): Boolean {
        val dir = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return false }
        if (!controller.seekable) return false
        scrub.step(dir, e.nativeKeyEvent.repeatCount)
        show()
        return true
    }

    BackHandler {
        when {
            // Back from Style returns to the Subtitles menu, as a tvOS submenu does.
            menu == Menu.SUBTITLE_STYLE -> menu = Menu.SUBTITLES
            menu == Menu.AUDIO_OFFSET -> menu = Menu.AUDIO
            menu != null -> menu = null
            scrub.active -> scrub.cancel()
            visible && error == null -> visible = false
            skipShown -> controller.upNext?.dismiss()
            else -> onExit()
        }
    }

    val transportFocusable = Modifier.focusProperties { canFocus = menu == null }

    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown) lastInput = System.currentTimeMillis()
            val select = e.key == Key.DirectionCenter || e.key == Key.Enter
            if (swallowSelectUp && select) {
                if (e.type == KeyEventType.KeyUp) swallowSelectUp = false
                return@onPreviewKeyEvent true
            }
            // Remote transport keys work whatever has focus.
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.MediaPlayPause -> { togglePlay(); show(); true }
                e.key == Key.MediaPlay -> { player.play(); true }
                e.key == Key.MediaPause -> { player.pause(); show(); true }
                e.key == Key.MediaFastForward -> { controller.skip(30_000); show(); true }
                e.key == Key.MediaRewind -> { controller.skip(-10_000); show(); true }
                live && (e.key == Key.ChannelUp || e.key == Key.PageUp) -> { controller.stepChannel(1); true }
                live && (e.key == Key.ChannelDown || e.key == Key.PageDown) -> { controller.stepChannel(-1); true }
                else -> false
            }
        },
    ) {
        // Hidden chrome: this takes the keys.
        Box(
            Modifier.fillMaxSize().focusProperties { canFocus = !visible && menu == null }
                .focusRequester(catcher).focusable().onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    if (channelKeys) {
                        when (e.key) {
                            Key.DirectionUp -> controller.stepChannel(1)
                            Key.DirectionDown -> controller.stepChannel(-1)
                            Key.DirectionCenter, Key.Enter -> { swallowSelectUp = true; show() }
                            Key.DirectionLeft, Key.DirectionRight -> show()
                            else -> return@onKeyEvent false
                        }
                        return@onKeyEvent true
                    }
                    if (scrubKey(e)) return@onKeyEvent true
                    when (e.key) {
                        Key.DirectionCenter, Key.Enter -> { swallowSelectUp = true; togglePlay() }
                        Key.DirectionUp, Key.DirectionDown -> Unit
                        else -> return@onKeyEvent false
                    }
                    show()
                    true
                },
        )
        if (reconnecting && error == null) {
            LiveReconnectingCover(controller.request, note = reconnectNote, channelName = controller.liveRetune?.channel?.name)
        } else if ((buffering || switching) && error == null && !scrub.active) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(56.dp), color = Color.White, strokeWidth = 3.dp)
        }
        error?.let { ErrorPanel(it, onExit, Modifier.align(Alignment.Center)) }
        notice?.let { text ->
            LaunchedEffect(text) { delay(4_000); controller.notice.value = null }
            Text(text, style = MaterialTheme.typography.titleMedium,
                 modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp)
                     .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 20.dp, vertical = 8.dp))
        }

        AnimatedVisibility(visible && error == null && menu != Menu.CHANNELS, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f)))) {
                // The time, top right, coming and going with the chrome (Settings › Appearance › Show Clock).
                ClockText(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 64.dp))
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 64.dp, vertical = 40.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f).padding(end = 24.dp)) {
                            controller.request.displaySubtitle?.let {
                                Text(controller.request.displayTitle, color = Color.White.copy(alpha = 0.7f),
                                     style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            }
                            Text(controller.request.displaySubtitle ?: controller.request.displayTitle,
                                 style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                                 maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // A live channel: what's on after this programme.
                            if (live) controller.liveRetune?.channel?.let { ch ->
                                LiveLineup.store?.next(ch)?.let {
                                    Text(tr("Up next · %s  %s", epgClock(it.startMs), it.title), color = Color.White.copy(alpha = 0.7f),
                                         style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.onPreviewKeyEvent { e ->
                            // Channel keys: Up / Down step the channel with the chrome up too.
                            channelKeys && e.type == KeyEventType.KeyDown && when (e.key) {
                                Key.DirectionUp -> { controller.stepChannel(1); true }
                                Key.DirectionDown -> { controller.stepChannel(-1); true }
                                else -> false
                            }
                        }) {
                            @Composable
                            fun MenuButton(m: Menu, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
                                val requester = buttons.getValue(m)
                                TransportButton(icon, label, transportFocusable.focusRequester(requester)) { open(m, requester) }
                            }
                            // Channel − / + first, as the Expo TV HUD has them; focus stays on them across steps.
                            // Channel keys: Up / Down are the channel buttons, so the row drops them.
                            if (live && LiveLineup.available && !channelKeys) {
                                TransportButton(AppIcons.ChannelDown, tr("Channel −"), transportFocusable.focusRequester(rowStart)) { controller.stepChannel(-1) }
                                TransportButton(AppIcons.ChannelUp, tr("Channel +"), transportFocusable) { controller.stepChannel(1) }
                            }
                            if (live && LiveLineup.available) {
                                TransportButton(AppIcons.ChannelList, tr("Channels"),
                                                transportFocusable.then(if (channelKeys) Modifier.focusRequester(rowStart) else Modifier)) { menu = Menu.CHANNELS }
                            }
                            // Channel keys: the seek bar is reached from here.
                            if (channelKeys && canSeek) {
                                TransportButton(AppIcons.Seek, tr("Seek"), transportFocusable) {
                                    seeking = true
                                    runCatching { scrubber.requestFocus() }
                                }
                            }
                            MenuButton(Menu.INFO, Icons.Filled.Info, tr("Info"))
                            MenuButton(Menu.AUDIO, AppIcons.Audio, tr("Audio"))
                            MenuButton(Menu.SUBTITLES, AppIcons.Subtitles, tr("Subtitles"))
                            if (!live) MenuButton(Menu.SPEED, AppIcons.Speed, tr("Playback Speed"))
                            // Not for live TV or trailers: only a resolved title has other sources.
                            if (switchable) MenuButton(Menu.SOURCES, AppIcons.SwapSource, tr("Switch Source"))
                            // A live channel: this channel and another side by side (the multiscreen).
                            if (live && onAddScreen != null) {
                                TransportButton(AppIcons.Multiscreen, tr("Add Screen"), transportFocusable) { onAddScreen() }
                            }
                            // Catch-up: the programme from its start, through the provider's archive.
                            if (showStartOver) {
                                TransportButton(AppIcons.Restart, tr("Start Over"), transportFocusable) { controller.seekTo(0) }
                            }
                            // Timeshift: back to the live edge from a pause or a seek back.
                            if (showGoLive) {
                                TransportButton(AppIcons.SkipNext, tr("Go Live"), transportFocusable) { controller.goLive() }
                            }
                        }
                    }
                    Box(Modifier.padding(top = 20.dp)) {
                        if (live && !timeshift && programme == null) {
                            LiveBadge(transportFocusable.focusRequester(scrubber).onKeyEvent { e ->
                                when {
                                    e.type != KeyEventType.KeyDown -> false
                                    e.key == Key.DirectionDown -> { open(Menu.INFO, scrubber); true }
                                    e.key == Key.DirectionUp -> focusRowStart()
                                    else -> false
                                }
                            })
                        } else {
                            ScrubBar(
                                controller, scrub.target, live = live, timeline = programme,
                                barModifier = transportFocusable.focusProperties { if (channelKeys && !seeking) canFocus = false }
                                    .focusRequester(scrubber).onKeyEvent { e ->
                                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                                    if (channelKeys && e.key == Key.DirectionUp) {
                                        if (scrub.active) scrub.commit()
                                        seeking = false
                                        return@onKeyEvent focusRowStart()
                                    }
                                    if (scrubKey(e)) return@onKeyEvent true
                                    when (e.key) {
                                        Key.DirectionCenter, Key.Enter -> { if (scrub.active) scrub.commit() else togglePlay(); true }
                                        Key.DirectionDown -> { open(Menu.INFO, scrubber); true }
                                        // The row from wherever the playhead is, not the button above it.
                                        Key.DirectionUp -> focusRowStart()
                                        else -> false
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        skip?.takeIf { error == null }?.let { action ->
            SkipPill(
                action,
                Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = if (visible) 200.dp else 64.dp)
                    .then(transportFocusable).focusRequester(pill)
                    .onFocusChanged { pillFocused = it.isFocused }
                    .onKeyEvent { e -> e.type == KeyEventType.KeyDown && scrubKey(e) },
            ) { activate(action) }
        }

        // Menus: popovers above the buttons, Info across the top.
        AnimatedVisibility(menu == Menu.INFO, Modifier.align(Alignment.TopCenter),
                           enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            InfoPanel(controller, Modifier.padding(48.dp).onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key in setOf(Key.DirectionUp, Key.DirectionDown)) menu = null
                e.key in setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)
            })
        }
        val popover = Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 190.dp)
        when (menu) {
            Menu.AUDIO -> TrackMenu(controller, audio = true, onDone = { menu = null }, modifier = popover,
                                    onAudioOffset = { menu = Menu.AUDIO_OFFSET })
            Menu.AUDIO_OFFSET -> AudioOffsetMenu(popover)
            Menu.SUBTITLES -> TrackMenu(controller, audio = false, onDone = { menu = null }, modifier = popover,
                                        onStyle = { menu = Menu.SUBTITLE_STYLE },
                                        onSearch = { menu = Menu.SUBTITLE_SEARCH }.takeIf { !live },
                                        onTranslate = { menu = Menu.SUBTITLE_TRANSLATE }.takeIf { !live })
            Menu.SUBTITLE_TRANSLATE -> TranslateMenu(controller, onDone = { menu = null }, modifier = popover)
            Menu.SUBTITLE_SEARCH -> SubtitleSearchPanel(controller, onDone = { menu = null },
                                                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 64.dp))
            Menu.SUBTITLE_STYLE -> SubtitleStyleMenu(popover)
            Menu.SPEED -> SpeedMenu(controller, onDone = { menu = null }, modifier = popover)
            Menu.SOURCES -> SourceSwitchMenu(controller, onDone = { menu = null }, modifier = popover)
            // The channel drawer: categories and channels over the playing channel.
            Menu.CHANNELS -> LiveLineup.store?.let { store ->
                LiveChannelDrawer(store, controller.liveRetune?.channel,
                                  onPick = { menu = null; visible = false; controller.switchChannel(it, store.current(it)) },
                                  onClose = { menu = null })
            }
            else -> Unit
        }
    }
}

/** In place of the scrubber on a live channel; focusable so the chrome has somewhere to start. */
@Composable
private fun LiveBadge(modifier: Modifier) {
    Text(
        tr("LIVE"), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge,
        modifier = modifier.focusable().background(Color(0xFFE5332A), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun ErrorPanel(message: String, onExit: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        modifier.background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(16.dp)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(tr("Playback Error"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(message, color = Color.White.copy(alpha = 0.7f))
        androidx.tv.material3.Button(onClick = onExit, modifier = Modifier.focusRequester(focus)) { Text(tr("Close")) }
    }
}

/** Start Over shows once the playhead is this far into the programme. */
private const val START_OVER_MIN_MS = 60_000L
