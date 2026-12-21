package com.strmr.tv.ui.live

import com.strmr.tv.app.tr
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import com.strmr.tv.live.LivePrefs
import com.strmr.tv.live.LiveGuidePreview
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.strmr.tv.live.EpgProgram
import com.strmr.tv.live.GuideCell
import com.strmr.tv.live.GuideLayout
import com.strmr.tv.live.LiveCatchups
import com.strmr.tv.live.LiveChannel
import com.strmr.tv.live.LiveGuideData
import com.strmr.tv.live.LiveRecordings
import com.strmr.tv.live.LiveStore
import com.strmr.tv.live.Recording
import com.strmr.tv.player.PlaybackCoordinator
import com.strmr.tv.ui.AppIcons
import com.strmr.tv.ui.PageMargin

private const val SPAN = 2 * 3_600_000L
private const val STEP = LiveGuideData.HALF_HOUR
/** Rows past the one composed whose guide data is fetched with it. */
private const val PREFETCH_ROWS = 20
private val CHANNEL_WIDTH = 150.dp
private val ROW_HEIGHT = 40.dp
private val INSET = PageMargin
private val CELL_GAP = 4.dp
private val ROW_GAP = 5.dp

/** Where focus should land after the window pages: this channel, at this time. */
private data class PendingFocus(val channel: String, val at: Long)

/**
 * The channel guide: a two-hour window of programmes per channel under a panel for the focused
 * one. The window pages by half an hour when focus runs off either end of a row (as the Apple TV
 * guide does), from a day (or the provider's catch-up) back to two weeks ahead; more channels load near the end. Select
 * plays the channel, long press offers recording (see [ChannelMenu]) and favorite / hide.
 */
@Composable
fun LiveGuide(store: LiveStore, now: Long, entry: FocusRequester, modifier: Modifier = Modifier, pick: LivePick? = null) {
    var windowStart by remember { mutableLongStateOf(LiveGuideData.halfHour(now)) }
    var focused by remember { mutableStateOf<Pair<LiveChannel, GuideCell>?>(null) }
    var pending by remember { mutableStateOf<PendingFocus?>(null) }
    var menuFor by remember { mutableStateOf<Pair<LiveChannel, EpgProgram?>?>(null) }
    val channels = store.visibleChannels
    // Back a day, or as far as the provider's catch-up reaches; ahead two weeks.
    val earliest = LiveGuideData.halfHour(now) - LiveCatchups.guideHistory(channels)
    val latest = LiveGuideData.halfHour(now) + LiveCatchups.GUIDE_AHEAD_MS - SPAN

    // The guide's preview (off by default; not in the multiscreen picker, whose screens hold the connections).
    val previewOn = LivePrefs.guidePreview && pick == null
    val context = androidx.compose.ui.platform.LocalContext.current
    val previewScope = rememberCoroutineScope()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val preview = remember { LiveGuidePreview(context.applicationContext, previewScope) }
    DisposableEffect(Unit) { onDispose { preview.close() } }
    LaunchedEffect(previewOn) { if (previewOn) preview.activate() else preview.stop(pausing = false) }
    LaunchedEffect(focused?.first?.id, previewOn) { if (previewOn) preview.focus(focused?.first) }
    // Back from the full-screen player, which may have changed channel: focus the channel it closed on.
    val returned = preview.returnedTo
    LaunchedEffect(returned?.id) {
        val to = returned ?: return@LaunchedEffect
        preview.consumeReturn()
        val index = channels.indexOfFirst { it.id == to.id }
        if (index < 0 || focused?.first?.id == to.id) return@LaunchedEffect
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) listState.scrollToItem(maxOf(index - 2, 0))
        pending = PendingFocus(to.id, System.currentTimeMillis())
    }

    // Back on the guide (the app reopened, a channel's player closed): the window starts at now
    // again, keeping focus on the same programme if it's still in the window, else what airs now.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event != androidx.lifecycle.Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            val time = System.currentTimeMillis()
            val start = LiveGuideData.halfHour(time)
            if (start == windowStart) return@LifecycleEventObserver
            windowStart = start
            focused?.let { (channel, cell) ->
                val at = cell.program?.startMs?.takeIf { it < start + SPAN && (cell.program?.endMs ?: 0) > start } ?: time
                pending = PendingFocus(channel.id, maxOf(at, start))
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // A move whose target never takes focus must not hold the arrows (see onEdge / onVertical).
    LaunchedEffect(pending) { if (pending != null) { kotlinx.coroutines.delay(1_000); pending = null } }

    Column(modifier) {
        InfoPanel(focused?.first ?: channels.firstOrNull(), focused?.second?.program, now, preview.takeIf { previewOn })
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cellsWidth = maxWidth - INSET * 2 - CHANNEL_WIDTH
            val dpPerMs = cellsWidth.value / SPAN
            Column {
                TimeRuler(windowStart, dpPerMs)
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = INSET, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                    modifier = Modifier.focusRestorer(entry),
                ) {
                    itemsIndexed(channels, key = { _, c -> c.id }) { index, channel ->
                        // This row and the next few, so rows have their guide before scrolling reaches them.
                        LaunchedEffect(channel.id, windowStart) {
                            channels.subList(index, minOf(index + PREFETCH_ROWS, channels.size))
                                .forEach { store.needSchedule(it, windowStart, windowStart + SPAN) }
                        }
                        if (index >= channels.size - 20) LaunchedEffect(channels.size) { store.loadMore() }
                        val cells = GuideLayout.cells(store.schedules[channel.guideKey].orEmpty(), windowStart, windowStart + SPAN)
                        val recordings = store.recordings.active.filter { it.channelId == channel.id }
                        Row(Modifier.height(ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                            ChannelColumn(channel, channel.id in store.favorites,
                                          marked = pick?.marked?.let { it.id == channel.id && it.sourceId == channel.sourceId } == true)
                            Box {
                                // Behind the cells: the unfocused ones are translucent, the focused one covers it.
                                NowLine(now, windowStart, dpPerMs)
                                Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                                    // Keyed by programme: a page change keeps the focused cell's node
                                    // (by position, a row with fewer cells dropped it, focus fell to
                                    // the top bar and a held arrow walked along it).
                                    cells.forEachIndexed { i, cell -> key(cell.id) {
                                        val requester = remember { FocusRequester() }
                                        val p = pending
                                        LaunchedEffect(p, cell.id) {
                                            if (p != null && p.channel == channel.id && p.at in cell.start until cell.end) {
                                                pending = null
                                                // A paged window can keep focus on the same cell
                                                // without a focus change: update the panel here.
                                                focused = channel to cell
                                                runCatching { requester.requestFocus() }
                                            }
                                        }
                                        Cell(
                                            cell, now, cell.program?.let { LiveRecordings.matching(recordings, it, now) },
                                            replayable = LiveCatchups.replaysOnSelect(channel, cell.program, now),
                                            width = maxOf(((cell.end - cell.start) * dpPerMs).dp - CELL_GAP, 16.dp),
                                            onClick = {
                                                val program = cell.program
                                                when {
                                                    pick?.onPick != null -> pick.onPick.invoke(channel)
                                                    // A programme that has ended plays from the provider's archive.
                                                    program != null && LiveCatchups.replaysOnSelect(channel, program) ->
                                                        PlaybackCoordinator.playCatchup(channel, program)
                                                    // Preview on: the first Select plays it in the panel, the second opens it full screen.
                                                    previewOn && preview.select(channel) -> Unit
                                                    else -> PlaybackCoordinator.playLive(channel, program?.takeIf { it.isAiring() }?.title)
                                                }
                                            },
                                            onLongClick = { menuFor = channel to cell.program },
                                            onFocus = { focused = channel to cell },
                                            // Off either end of the row: page the window and keep the time.
                                            // While a page change is still placing focus, held-key
                                            // repeats are dropped rather than racing ahead of it.
                                            onEdge = { forward ->
                                                if (pending != null) true
                                                else if (forward && cell.end >= windowStart + SPAN && windowStart < latest) {
                                                    pending = PendingFocus(channel.id, windowStart + SPAN)
                                                    windowStart += STEP
                                                    true
                                                } else if (!forward && cell.start <= windowStart && windowStart > earliest) {
                                                    pending = PendingFocus(channel.id, windowStart - 1)
                                                    windowStart -= STEP
                                                    true
                                                } else false
                                            },
                                            // Up / down: the adjacent channel's cell at this cell's time. Never
                                            // left to Compose's focus search, which scores by centre distance
                                            // and so passes over a wide cell (a programme that began before the
                                            // window) for a narrow one two rows away.
                                            onVertical = { down ->
                                                val target = index + if (down) 1 else -1
                                                when {
                                                    pending != null -> true
                                                    target < 0 -> false // up off the first row: to the controls
                                                    target >= channels.size -> true
                                                    else -> {
                                                        pending = PendingFocus(channels[target].id, cell.start)
                                                        // A row not composed yet can't take focus: bring it on screen.
                                                        if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                                                            val step = with(density) { (ROW_HEIGHT + ROW_GAP).toPx() }
                                                            previewScope.launch { listState.scrollBy(if (down) step else -step) }
                                                        }
                                                        true
                                                    }
                                                }
                                            },
                                            modifier = Modifier.focusRequester(requester)
                                                .then(if (index == 0 && i == cells.indexOfFirst { now in it.start until it.end }.coerceAtLeast(0)) Modifier.focusRequester(entry) else Modifier),
                                        )
                                    } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    menuFor?.let { (channel, program) -> ChannelMenu(store, channel, program) { menuFor = null } }
    RecordPaddingHost(store)
}

@Composable
private fun ChannelColumn(channel: LiveChannel, favorite: Boolean, marked: Boolean = false) {
    Row(Modifier.width(CHANNEL_WIDTH).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChannelLogo(channel, 50.dp, 28.dp, 10.sp, namesChannel = false)
        Column(Modifier.weight(1f)) {
            Text(channel.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (favorite) Icon(Icons.Filled.Star, contentDescription = tr("Favorite"), tint = Color(0xFFFFD60A), modifier = Modifier.size(10.dp))
                if (marked) Icon(com.strmr.tv.ui.AppIcons.Multiscreen, contentDescription = tr("On this screen"), tint = com.strmr.tv.ui.Accent,
                                 modifier = Modifier.size(10.dp))
            }
        }
    }
}

/** A flat cell that turns white under focus, the airing programme a shade lighter; no scale, so wide cells don't spill. */
@Composable
private fun Cell(
    cell: GuideCell, now: Long, recording: Recording?, replayable: Boolean, width: Dp,
    onClick: () -> Unit, onLongClick: () -> Unit, onFocus: () -> Unit, onEdge: (forward: Boolean) -> Boolean,
    onVertical: (down: Boolean) -> Boolean,
    modifier: Modifier,
) {
    val airing = cell.program?.isAiring(now) == true
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = if (airing) 0.16f else 0.07f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        modifier = modifier.width(width).fillMaxHeight()
            .onFocusChanged { if (it.isFocused) onFocus() }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> onEdge(true)
                    Key.DirectionLeft -> onEdge(false)
                    Key.DirectionDown -> onVertical(true)
                    Key.DirectionUp -> onVertical(false)
                    else -> false
                }
            },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                recording?.let { RecordingBadge(it) }
                if (replayable) Icon(AppIcons.Restart, contentDescription = tr("Catch-up"), modifier = Modifier.size(10.dp))
                if (cell.program?.isNew == true) NewAiringTag()
                Text(
                    (if (cell.program?.let { it.startMs < cell.start } == true) "‹ " else "") + (cell.program?.title ?: tr("No Information")),
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            cell.program?.let { Text(timeRange(it.startMs, it.endMs), fontSize = 9.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp)) }
        }
    }
}

/** Half-hour marks over the programme columns. */
@Composable
private fun TimeRuler(windowStart: Long, dpPerMs: Float) {
    Row(Modifier.padding(start = INSET + CHANNEL_WIDTH, bottom = 2.dp)) {
        for (i in 0 until (SPAN / STEP).toInt()) {
            Text(clock(windowStart + i * STEP), fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                 color = Color.White.copy(alpha = 0.6f), modifier = Modifier.width((STEP * dpPerMs).dp))
        }
    }
}

@Composable
private fun NowLine(now: Long, windowStart: Long, dpPerMs: Float) {
    if (now < windowStart || now >= windowStart + SPAN) return
    Box(Modifier.offset(x = ((now - windowStart) * dpPerMs).dp).width(2.dp).height(ROW_HEIGHT).background(com.strmr.tv.ui.Accent))
}

/** The focused programme: title, LIVE, times, time left, episode and description, with its channel. */
@Composable
private fun InfoPanel(channel: LiveChannel?, program: EpgProgram?, now: Long, preview: LiveGuidePreview? = null) {
    val largest = preview != null && LivePrefs.guidePreviewLargest
    val large = preview != null && LivePrefs.guidePreviewLarge
    Row(Modifier.fillMaxWidth().height(if (largest) 216.dp else if (large) 150.dp else 92.dp).padding(horizontal = INSET), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        // A Large or Largest preview's taller panel: more of the description, and the channel
        // (which the picture took the place of) along the bottom.
        val tall = large || largest
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(program?.title ?: channel?.name ?: "", fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (program != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (program.isAiring(now)) {
                        Text(tr("LIVE"), fontSize = 9.sp, fontWeight = FontWeight.Black,
                             modifier = Modifier.background(Color(0xFFE5332A), RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                    if (program.isNew) NewAiringTag(prominent = true)
                    if (channel != null && LiveCatchups.canReplay(channel, program, now)) {
                        Text(if (program.stopMs <= now) tr("CATCH-UP") else tr("START OVER"), fontSize = 9.sp, fontWeight = FontWeight.Black,
                             modifier = Modifier.background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                    Text(details(program, now), fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                }
                program.description?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f), maxLines = if (largest) 8 else if (large) 5 else 3, overflow = TextOverflow.Ellipsis)
                }
            } else if (!tall) {
                channel?.group?.let { Text(it, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)) }
            }
            if (tall && channel != null) {
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(channel, 60.dp, 30.dp, 12.sp, namesChannel = false)
                    Column {
                        Text(channel.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        channel.group?.let { Text(it, fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1) }
                    }
                }
            }
        }
        if (preview != null) {
            GuidePreviewPicture(preview, channel)
        } else if (channel != null) {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(160.dp)) {
                ChannelLogo(channel, 110.dp, 50.dp, 18.sp, namesChannel = false)
                Spacer(Modifier.height(4.dp))
                Text(channel.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun details(p: EpgProgram, now: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(p.startMs).atZone(zone).toLocalDate()
    // Catch-up pages back days: name the day when it isn't today.
    val range = timeRange(p.startMs, p.endMs)
    val parts = mutableListOf(if (day == java.time.LocalDate.now(zone)) range else
        "${day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())} $range")
    if (p.isAiring(now)) parts += tr("%d min left", (p.endMs - now) / 60_000)
    else if (p.startMs > now) parts += tr("in %d min", (p.startMs - now) / 60_000)
    else parts += tr("%dh ago", (now - p.startMs) / 3_600_000)
    p.episode?.takeIf { it.isNotEmpty() }?.let { parts += it }
    if (p.isRerun && !p.isNew) parts += tr("Rerun")
    p.categories?.firstOrNull()?.let { parts += it }
    return parts.joinToString(" · ")
}

/** The preview's picture in place of the logo: the channel's logo until the first frame, and again if it won't play. */
@Composable
private fun GuidePreviewPicture(preview: LiveGuidePreview, channel: LiveChannel?) {
    val player = preview.player
    val largest = LivePrefs.guidePreviewLargest
    val large = LivePrefs.guidePreviewLarge
    Box(Modifier.size(if (largest) 368.dp else if (large) 256.dp else 160.dp, if (largest) 207.dp else if (large) 144.dp else 90.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF141414)), contentAlignment = Alignment.Center) {
        if (player != null && !preview.failed) {
            androidx.compose.runtime.key(player) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { c ->
                        androidx.media3.ui.PlayerView(c).apply {
                            useController = false
                            isFocusable = false
                            this.player = player
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            subtitleView?.visibility = android.view.View.GONE
                        }
                    },
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize().focusProperties { canFocus = false },
                )
            }
        }
        // The channel playing stays up while focus settles on another; the logo only until a frame is up.
        if (channel != null && (player == null || !preview.rendered || preview.failed)) {
            ChannelLogo(channel, 110.dp, 50.dp, 18.sp, namesChannel = false)
        }
    }
}
