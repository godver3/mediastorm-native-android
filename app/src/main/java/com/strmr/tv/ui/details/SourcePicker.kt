package com.strmr.tv.ui.details

import com.strmr.tv.app.tr
import com.strmr.tv.app.trCount
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import com.strmr.tv.ui.MarqueeText
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.ApiError
import com.strmr.tv.api.DetailsTarget
import com.strmr.tv.api.Episode
import com.strmr.tv.api.SourceHealth
import com.strmr.tv.api.SourceResult
import com.strmr.tv.api.searchSources
import com.strmr.tv.api.sourceHealth
import com.strmr.tv.library.LibraryVersion
import com.strmr.tv.player.ManualSourceTracks
import com.strmr.tv.player.SourceSwitchRules
import com.strmr.tv.ui.BrandBackground
import com.strmr.tv.ui.library.LibraryVersionItem

/**
 * Full-screen list of the backend's indexer / scraper results for one movie or episode, with
 * debrid cache / usenet health badges (pending ones long-polled until they settle). Long press
 * on a result opens its track panel ([SourceTracks]); the tracks chosen there are remembered
 * for this visit and also apply when the result is selected directly. The movie's or episode's
 * library copies are listed first, as the Expo app does. When a quality preset ranks the title
 * ([quality]), the header names it, each result carries its preset tags (quality, custom-format
 * score), and the releases the preset rejected are listed, still playable, under a collapsed
 * "Other qualities".
 */
@Composable
fun SourcePicker(
    title: DetailsTarget,
    episode: Episode?,
    quality: QualityPresetState?,
    onPick: (SourceResult, ManualSourceTracks?) -> Unit,
    onDismiss: () -> Unit,
    libraryVersions: List<LibraryVersion> = emptyList(),
    onPickLibrary: (LibraryVersion) -> Unit = {},
) {
    val tracks = rememberSourceTracks()
    var results by remember { mutableStateOf<List<SourceResult>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var showOther by remember { mutableStateOf(false) }
    val sections = remember(results) { SourceSections.of(results) }
    val health = remember { mutableStateMapOf<Int, SourceHealth>() }
    val heading = episode?.let { "${title.name} · ${it.code}" } ?: title.name
    val first = remember { FocusRequester() }
    val firstCopy = remember { FocusRequester() }
    // Focus starts on the first library copy, else the first result, whichever arrives first
    // (the library lookup can finish after the picker opens); once placed it isn't moved again.
    var focusPlaced by remember { mutableStateOf(false) }
    LaunchedEffect(libraryVersions.isNotEmpty(), results.isNotEmpty()) {
        if (focusPlaced) return@LaunchedEffect
        val target = if (libraryVersions.isNotEmpty()) firstCopy else if (results.isNotEmpty()) first else return@LaunchedEffect
        withFrameNanos { }
        focusPlaced = runCatching { target.requestFocus() }.isSuccess
    }

    // A new preset pick searches again (the server ranks, and caches, per preset).
    LaunchedEffect(quality?.revision) {
        val query = SourceSwitchRules.query(title, episode?.code)
        loading = true
        val preset = quality?.requested
        val includeFiltered = quality?.presetRanked == true
        try {
            results = try {
                ApiClient.searchSources(query, title, episode?.numbering, preset, includeFiltered)
            } catch (e: ApiError) {
                // A preset the server no longer allows (400 / 403): search with its own choice.
                if (preset == null || (e.statusCode != 400 && e.statusCode != 403)) throw e
                note = tr("Quality preset unavailable: %s", e.message)
                ApiClient.searchSources(query, title, episode?.numbering, includeFiltered = includeFiltered)
            }
            results.forEach { r -> r.health?.let { health[r.index] = it } }
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
        // Long-polls each pending check until it completes, applying results by index.
        for (token in health.values.filter { it.state == "pending" }.mapNotNull { it.token }.toSet()) {
            var complete = false
            while (!complete) {
                val snapshot = runCatching { ApiClient.sourceHealth(token) }.getOrNull() ?: break
                snapshot.results.forEach { health[it.index] = it.health }
                complete = snapshot.complete
            }
        }
        // Anything still pending (poll failed or token expired) stops spinning.
        health.filterValues { it.state == "pending" }.keys.forEach { health[it] = SourceHealth("unknown") }
    }

    val row: @Composable (SourceResult, Boolean) -> Unit = { result, isFirst ->
        SourceRow(
            result, health[result.index], tracks.hasChoice(result),
            if (isFirst) Modifier.focusRequester(first) else Modifier,
            onLongClick = { tracks.open(result) },
        ) {
            onDismiss()
            onPick(result, tracks.manualFor(result))
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(BrandBackground), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 760.dp),
                contentPadding = PaddingValues(vertical = 36.dp, horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        Text(heading, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        val n = sections.main.size
                        if (!loading && error == null && n > 0) {
                            Text(trCount(n, "%d source", "%d sources"), color = Color.White.copy(alpha = 0.6f))
                        }
                        sections.rankedBy?.let { Text(tr("Ranked by: %s", it), color = Color.White.copy(alpha = 0.6f)) }
                        note?.let { Text(it, color = Color.White.copy(alpha = 0.6f)) }
                    }
                }
                if (libraryVersions.isNotEmpty()) {
                    item {
                        Text(if (libraryVersions.size == 1) tr("In your libraries") else tr("%d in your libraries", libraryVersions.size),
                             color = Color.White.copy(alpha = 0.6f), fontWeight = FontWeight.SemiBold)
                    }
                    items(libraryVersions, key = { "library:${it.id}" }) { version ->
                        LibraryVersionItem(version, if (version == libraryVersions.first()) Modifier.focusRequester(firstCopy) else Modifier) {
                            onDismiss()
                            onPickLibrary(version)
                        }
                    }
                    item {
                        Text(tr("Streams"), color = Color.White.copy(alpha = 0.6f), fontWeight = FontWeight.SemiBold,
                             modifier = Modifier.padding(top = 18.dp))
                    }
                }
                when {
                    loading -> item {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            Text(tr("Searching sources…"), color = Color.White.copy(alpha = 0.6f))
                        }
                    }
                    error != null -> item { Text(error!!, color = Color.White.copy(alpha = 0.6f)) }
                    sections.main.isEmpty() && sections.otherQualities.isEmpty() -> item { Text(tr("No sources found"), color = Color.White.copy(alpha = 0.6f)) }
                    else -> {
                        if (sections.main.isEmpty()) item { Text(tr("No release matched the quality preset"), color = Color.White.copy(alpha = 0.6f)) }
                        val shown = sections.main + if (showOther) sections.otherQualities else emptyList()
                        val firstShown = shown.firstOrNull()
                        items(sections.main, key = { it.index }) { result -> row(result, result == firstShown) }
                        if (sections.otherQualities.isNotEmpty()) {
                            item(key = "other") {
                                ListItem(
                                    selected = false,
                                    onClick = { showOther = !showOther },
                                    headlineContent = { Text(tr("Other qualities (%d)", sections.otherQualities.size), fontWeight = FontWeight.SemiBold) },
                                    trailingContent = { Text(if (showOther) tr("Hide") else tr("Show")) },
                                    modifier = if (sections.main.isEmpty()) Modifier.focusRequester(first) else Modifier,
                                )
                            }
                            if (showOther) items(sections.otherQualities, key = { it.index }) { result -> row(result, false) }
                        }
                    }
                }
            }
        }
        tracks.Panel { result, manual ->
            onDismiss()
            onPick(result, manual)
        }
    }
}

@Composable
private fun SourceRow(result: SourceResult, health: SourceHealth?, tracksChosen: Boolean, modifier: Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val context = LocalContext.current
    val attrs = result.attributes
    // Release name: the first line of the scraper's raw title when present.
    val release = (attrs["raw_title"] ?: result.title).lineSequence().firstOrNull() ?: result.title
    val badges = buildList {
        addAll(SourceSections.tags(result))
        attrs["resolution"]?.takeIf { it.isNotEmpty() }?.let { add(if (it == "2160p") "4K" else it) }
        if (attrs["hasDV"] == "true") add("DV")
        attrs["hdr"]?.let { if (it.contains("HDR10+")) add("HDR10+") else if (it.contains("HDR")) add("HDR") }
        attrs["quality"]?.takeIf { it.isNotEmpty() }?.let { add(it) }
        attrs["codec"]?.takeIf { it.isNotEmpty() }?.let { add(it.uppercase()) }
    }
    val details = buildList {
        if (result.sizeBytes > 0) add(Formatter.formatShortFileSize(context, result.sizeBytes))
        add(if (result.serviceType == "usenet") "Usenet" else attrs["tracker"] ?: result.indexer)
        attrs["seeders"]?.takeIf { it.isNotEmpty() && result.serviceType != "usenet" }?.let { add(tr("%s seeders", it)) }
        attrs["audio"]?.takeIf { it.isNotEmpty() }?.let { add(it) }
        attrs["channels"]?.takeIf { it.isNotEmpty() }?.let { add(it) }
        attrs["languages"]?.takeIf { it.isNotEmpty() }?.let { add(it.replace(",", " ").replace("⚙", "").trim()) }
        if (tracksChosen) add(tr("Tracks chosen"))
    }.filter { it.isNotBlank() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    ListItem(
        selected = false,
        onClick = onClick,
        onLongClick = onLongClick,
        overlineContent = if (badges.isNotEmpty()) { { Text(badges.joinToString("  ·  "), fontWeight = FontWeight.Bold) } } else null,
        headlineContent = { MarqueeText(release, active = focused) },
        supportingContent = { Text(details.joinToString("  ·  "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = health?.let { { HealthBadge(it) } },
        modifier = modifier,
        interactionSource = interaction,
    )
}

/** Debrid cache / usenet health: green when playable, red when not, a spinner while checking. */
@Composable
private fun HealthBadge(health: SourceHealth) {
    when (health.state) {
        "pending" -> CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
        "healthy", "cached" -> Icon(Icons.Filled.CheckCircle, contentDescription = if (health.state == "cached") tr("Cached") else tr("Healthy"), tint = Color(0xFF30D158))
        "unhealthy", "not_cached" -> Icon(Icons.Filled.Clear, contentDescription = if (health.state == "not_cached") tr("Not Cached") else tr("Unhealthy"), tint = Color(0xFFFF453A))
        else -> Box(Modifier.size(24.dp))
    }
}
