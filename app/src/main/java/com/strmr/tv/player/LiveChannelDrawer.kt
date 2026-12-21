package com.strmr.tv.player

import com.strmr.tv.app.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.strmr.tv.live.LiveChannel
import com.strmr.tv.live.LiveFilter
import com.strmr.tv.live.LiveStore
import com.strmr.tv.ui.AppIcons
import com.strmr.tv.ui.live.ChannelLogo
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch

/**
 * The live player's channel drawer, as the tvOS one: the Live page's categories on the left, its
 * channels on the right with what's on now, over a scrim that leaves the playing channel in
 * view. It opens on the playing channel; Back closes it. A category changes the Live page's
 * filter (so channel up / down follows it); a channel is tuned in place by [onPick].
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LiveChannelDrawer(store: LiveStore, playingChannel: LiveChannel?, onPick: (LiveChannel) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val playingId = playingChannel?.id
    val scope = rememberCoroutineScope()
    val channels = store.visibleChannels
    val filters = remember(store.categories) {
        listOf<LiveFilter>(LiveFilter.All, LiveFilter.Favorites) + store.categories.map { LiveFilter.Categories(setOf(it)) }
    }
    val playing = remember { FocusRequester() }
    val firstChannel = remember { FocusRequester() }
    val playingIndex = channels.indexOfFirst { it.id == playingId }
    val headerRows = if (playingChannel != null) 1 else 0
    val list = rememberLazyListState(initialFirstVisibleItemIndex = if (playingIndex < 0) 0 else (playingIndex + headerRows - 3).coerceAtLeast(0))
    val selectedFilter = remember { FocusRequester() }
    val selectedIndex = filters.indexOf(store.filter).coerceAtLeast(0)
    val filterList = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0))
    // The rows aren't attached on the first frame, so a request then fails and focus fell to the
    // top: retry for a few frames until the playing row (or else the first) takes it.
    LaunchedEffect(Unit) {
        repeat(10) {
            awaitFrame()
            val target = if (playingIndex >= 0) playing else firstChannel
            if (runCatching { target.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.92f), 0.45f to Color.Black.copy(alpha = 0.85f), 0.8f to Color.Transparent),
        ),
    ) {
        Row(Modifier.fillMaxHeight().padding(start = 40.dp)) {
            // Entering the categories lands on the active one, not the top.
            LazyColumn(Modifier.width(280.dp).fillMaxHeight()
                .focusProperties { enter = { selectedFilter } }, state = filterList, contentPadding = PaddingValues(vertical = 40.dp),
                       verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(filters, key = { it.label }) { filter ->
                    DrawerRow(modifier = if (filter == store.filter) Modifier.focusRequester(selectedFilter) else Modifier, onClick = {
                        if (filter != store.filter) {
                            store.filter = filter
                            scope.launch { store.reload() }
                        }
                    }) {
                        Text(filter.label, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (filter == store.filter) Text("✓", fontSize = 16.sp)
                    }
                }
            }
            LazyColumn(Modifier.width(480.dp).fillMaxHeight(), state = list, contentPadding = PaddingValues(vertical = 40.dp, horizontal = 16.dp),
                       verticalArrangement = Arrangement.spacedBy(4.dp)) {
                playingChannel?.let { now -> item(key = "now-playing") { NowPlayingHeader(store, now) } }
                if (channels.isEmpty()) item { Text(store.loadError ?: tr("No channels"), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(16.dp)) }
                itemsIndexed(channels, key = { _, c -> c.id }) { index, channel ->
                    LaunchedEffect(channel.id) {
                        store.needNowNext(channel)
                        if (index >= channels.size - 8) store.loadMore()
                    }
                    val requester = when {
                        channel.id == playingId -> playing
                        index == 0 -> firstChannel
                        else -> null
                    }
                    DrawerRow(onClick = { onPick(channel) }, modifier = requester?.let { Modifier.focusRequester(it) } ?: Modifier) {
                        ChannelLogo(channel, 72.dp, 40.dp, 10.sp, namesChannel = false)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(channel.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            NowNextLines(store, channel)
                        }
                        if (channel.id == playingId) Icon(AppIcons.Audio, contentDescription = tr("Playing"), modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/** What's on the playing channel, so it reads even when the chosen category doesn't list it. */
@Composable
private fun NowPlayingHeader(store: LiveStore, channel: LiveChannel) {
    LaunchedEffect(channel.id) { store.needNowNext(channel) }
    Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(channel, 72.dp, 40.dp, 10.sp, namesChannel = false)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(tr("NOW PLAYING"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(channel.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            NowNextLines(store, channel)
        }
    }
}

/** What's on now (start time, title, time left over a thin progress bar) and what's on next. */
@Composable
private fun NowNextLines(store: LiveStore, channel: LiveChannel) {
    val now = System.currentTimeMillis()
    store.current(channel)?.let { p ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${epgClock(p.startMs)}  ${p.title}", fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f),
                 maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            val left = ((p.endMs - now) / 60_000).coerceAtLeast(0)
            if (p.endMs > p.startMs) {
                Box(Modifier.padding(start = 10.dp).width(40.dp).height(3.dp).background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(2.dp))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.progress(now)).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                }
                Text("${left}m", fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
    store.next(channel)?.let { p ->
        Text("${epgClock(p.startMs)}  " + tr("Next: %s", p.title), fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f),
             maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A guide time as the device clock shows it (12 or 24 hour). */
@Composable
fun epgClock(ms: Long): String =
    android.text.format.DateFormat.getTimeFormat(androidx.compose.ui.platform.LocalContext.current).format(java.util.Date(ms))

/** A drawer row: plain at rest; focused, a grey pill with a white hairline (logos stay readable). */
@Composable
private fun DrawerRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, contentColor = Color.White,
            focusedContainerColor = Color.White.copy(alpha = 0.22f), focusedContentColor = Color.White,
            pressedContainerColor = Color.White.copy(alpha = 0.3f), pressedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(1.dp, Color.White))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
