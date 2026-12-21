package com.strmr.mobile.ui.details

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.strmr.tv.app.tr
import com.strmr.tv.ui.details.QualityPresetPicks
import com.strmr.mobile.ui.components.ActionSheet
import com.strmr.mobile.ui.components.SheetAction
import com.strmr.mobile.ui.components.SheetHeader
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.Episode
import com.strmr.tv.home.continueWatching
import com.strmr.tv.library.CustomListsStore
import com.strmr.tv.library.HiddenItemsStore
import com.strmr.tv.library.SetAsideStore
import com.strmr.tv.library.TitleActions
import com.strmr.tv.player.WarmPrequeue
import com.strmr.tv.ui.AppIcons
import com.strmr.tv.ui.details.isTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The top bar's More (the Expo page's More Options with the TV page's extras): Audio &
 * Subtitles, Choose Source, Versions, Add to List…, Watch State…, Set Aside and Remove from
 * Continue Watching while the title is in Continue Watching, Remove from Set Aside, Episode
 * Order…, then Hide from This Profile (which leaves the page) or Unhide, and any added actions.
 */
@Composable
fun DetailsMoreSheet(state: DetailsPageState, warm: WarmPrequeue?, scope: CoroutineScope, extras: DetailsActionContext, onHidden: () -> Unit) {
    val model = state.model
    val target = model.target
    var inContinueWatching by remember { mutableStateOf(false) }
    LaunchedEffect(target.titleId) {
        SetAsideStore.refresh()
        inContinueWatching = runCatching { ApiClient.continueWatching() }.getOrNull().orEmpty().any { it.isTitle(target) }
    }
    val actions = buildList {
        model.shuffleChoices.forEach { (label, season) -> add(SheetAction(label, Icons.Outlined.Shuffle) { model.shuffle(season) }) }
        if (state.prequeueTracks.visible(warm)?.tracks != null) add(SheetAction(tr("Audio & Subtitles"), AppIcons.Waveform) { state.prequeueTracks.open = true })
        if (target.isMovie || state.activeEpisode != null) add(SheetAction(tr("Choose Source"), Icons.Outlined.Search) { state.sourcesFor = EpisodeTarget(state.activeEpisode) })
        if (model.quality.visible && !QualityPresetPicks.besidePlay()) add(SheetAction("${model.quality.label}…", Icons.Outlined.HighQuality) { state.quality = true })
        if (model.libraryVersions(state.activeEpisode).isNotEmpty()) {
            add(SheetAction(tr("Versions"), Icons.Outlined.Storage) { state.versionsFor = EpisodeTarget(state.activeEpisode) })
        }
        DetailsExtras.providers.forEach { addAll(it.moreActions(extras)) }
        add(SheetAction(tr("Add to List…"), Icons.AutoMirrored.Outlined.PlaylistAdd) { CustomListsStore.picking = target })
        if (!target.isMovie && model.seasons.isNotEmpty()) add(SheetAction(tr("Watch State…"), Icons.Outlined.Checklist) { state.watchState = true })
        if (inContinueWatching) {
            add(SheetAction(tr("Set Aside"), Icons.Outlined.PauseCircle) { scope.launch { TitleActions.setAside(target) } })
            add(SheetAction(tr("Remove from Continue Watching"), Icons.Outlined.RemoveCircleOutline) {
                scope.launch { TitleActions.hideFromContinueWatching(target) }
            })
        }
        if (SetAsideStore.contains(target)) {
            add(SheetAction(tr("Remove from Set Aside"), Icons.Outlined.PauseCircle) { scope.launch { TitleActions.removeFromSetAside(target) } })
        }
        if (model.offersOrderings) {
            add(SheetAction(tr("Episode Order: %s…", model.currentOrdering?.name ?: tr("Default")), Icons.Outlined.FormatListNumbered) { state.episodeOrder = true })
        }
        if (HiddenItemsStore.isHidden(target)) {
            add(SheetAction(tr("Unhide"), Icons.Outlined.Visibility) { scope.launch { TitleActions.unhide(target) } })
        } else {
            add(SheetAction(tr("Hide from This Profile"), Icons.Outlined.VisibilityOff, destructive = true) {
                scope.launch { if (TitleActions.hide(target)) onHidden() }
            })
        }
    }
    ActionSheet({ state.more = false }, header = { SheetHeader(target.name, model.metadataLine, target.posterUrl) }, actions = actions)
}

/**
 * An episode's long press: Play (or Resume) and Start Over, Choose Version (library copies),
 * Choose Source, Mark as Watched / Unwatched, and any added actions (Download).
 */
@Composable
fun EpisodeMenuSheet(state: DetailsPageState, episode: Episode, scope: CoroutineScope, extras: DetailsActionContext) {
    val model = state.model
    val resumeAt = model.resumePoint(episode)
    val watched = model.isWatched(episode)
    val actions = buildList {
        add(SheetAction(resumeAt?.let { tr("Resume from %s", it.label) } ?: tr("Play"), Icons.Outlined.PlayArrow) { state.play(episode, resumeAt) })
        if (resumeAt != null) add(SheetAction(tr("Start Over"), Icons.Outlined.Replay) { state.play(episode, null) })
        if (model.libraryVersions(episode).isNotEmpty()) add(SheetAction(tr("Choose Version"), Icons.Outlined.Storage) { state.versionsFor = EpisodeTarget(episode) })
        add(SheetAction(tr("Choose Source"), Icons.Outlined.Search) { state.sourcesFor = EpisodeTarget(episode) })
        DetailsExtras.providers.forEach { addAll(it.episodeActions(extras, episode)) }
        add(SheetAction(if (watched) tr("Mark as Unwatched") else tr("Mark as Watched"), Icons.Outlined.CheckCircle) {
            scope.launch { model.toggleWatched(episode) }
        })
    }
    ActionSheet(
        { state.episodeMenu = null },
        header = { SheetHeader("${episode.code} · ${episode.name}", model.target.name, null) },
        actions = actions,
    )
}

/**
 * Episode Order (TVDB season types: Aired, DVD, Absolute, …): the current one checked. Picking
 * one saves it for the profile and reloads the page in it. A non-default order pauses
 * watch-history sync for the show, which the header says.
 */
@Composable
fun EpisodeOrderSheet(state: DetailsPageState, scope: CoroutineScope) {
    val model = state.model
    val current = model.currentOrdering
    val actions = model.orderings.map { ordering ->
        val label = if (ordering.isOfficial) tr("%s (Default)", ordering.name) else ordering.name
        SheetAction(label, if (ordering.type == current?.type) Icons.Outlined.CheckCircle else Icons.Outlined.FormatListNumbered) {
            state.selectedEpisodeId = null
            scope.launch { model.pickOrdering(ordering) }
        }
    }
    ActionSheet(
        { state.episodeOrder = false },
        header = { SheetHeader(tr("Episode Order"), tr("Non-default orders pause watch-history sync for this show."), null) },
        actions = actions,
    )
}

/**
 * Quality: the presets the server offers for the title, in its order, the default marked and
 * the current one checked. The pick ranks Play and Choose Source for every title on this device
 * until another is picked; the last action moves the dropdown between Play's side and More.
 */
@Composable
fun QualityPresetSheet(state: DetailsPageState) {
    val quality = state.model.quality
    val active = quality.activeId
    val actions = quality.offered.map { preset ->
        val label = if (preset.id == quality.defaultId) tr("%s (default)", preset.name) else preset.name
        SheetAction(label, if (preset.id == active) Icons.Outlined.CheckCircle else Icons.Outlined.HighQuality) { quality.pick(preset.id) }
    } + if (QualityPresetPicks.besidePlay()) {
        SheetAction(tr("Move to More"), Icons.Outlined.MoreHoriz) { QualityPresetPicks.setBesidePlay(false) }
    } else {
        SheetAction(tr("Show Beside Play"), Icons.Outlined.MoreHoriz) { QualityPresetPicks.setBesidePlay(true) }
    }
    ActionSheet(
        { state.quality = false },
        header = { SheetHeader(tr("Quality"), tr("Used for every title on this device."), null) },
        actions = actions,
    )
}
