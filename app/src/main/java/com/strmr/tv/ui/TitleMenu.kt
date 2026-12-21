package com.strmr.tv.ui

import com.strmr.tv.app.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.isEpisodeWatched
import com.strmr.tv.api.isMovieWatched
import com.strmr.tv.home.HomeCard
import com.strmr.tv.library.CustomListsStore
import com.strmr.tv.library.HiddenItemsStore
import com.strmr.tv.library.SetAsideStore
import com.strmr.tv.library.TitleActions
import com.strmr.tv.library.WatchlistStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A title's long-press menu, in the Expo app's order: on a Continue Watching card Hide from
 * Continue Watching and Set Aside; Remove from Set Aside for a set-aside title; Manage Lists…;
 * the watchlist toggle; Hide from this profile (Unhide when it is hidden); Mark as watched /
 * unwatched for a movie or the card's one episode (its current state read when the menu
 * opens), the bulk watch-state sheet for a series; then any `extra` choices. Actions run in `scope` (the caller's, which
 * outlives the menu) and report failures to `onError`.
 */
@Composable
fun TitleMenu(
    card: HomeCard,
    scope: CoroutineScope,
    extra: List<DialogChoice> = emptyList(),
    continueWatching: Boolean = false,
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val target = card.target ?: return
    val navigator = LocalNavigator.current
    val inWatchlist = WatchlistStore.contains(target)
    var watched by remember { mutableStateOf<Boolean?>(null) }
    val episode = card.episode
    LaunchedEffect(target.titleId) {
        // Continue Watching's next episode is unwatched by definition.
        watched = when {
            target.isMovie -> runCatching { ApiClient.isMovieWatched(target) }.getOrNull()
            episode != null && !continueWatching -> runCatching { ApiClient.isEpisodeWatched(episode, target) }.getOrNull()
            else -> null
        }
        SetAsideStore.refresh()
    }
    fun act(action: suspend () -> Unit) = scope.launch { action() }

    val choices = buildList {
        if (continueWatching) {
            add(DialogChoice(tr("Hide from Continue Watching")) { act { TitleActions.hideFromContinueWatching(target) } })
            add(DialogChoice(tr("Set Aside")) { act { TitleActions.setAside(target) } })
        }
        if (SetAsideStore.contains(target)) add(DialogChoice(tr("Remove from Set Aside")) { act { TitleActions.removeFromSetAside(target) } })
        add(DialogChoice(tr("Manage Lists…")) { CustomListsStore.picking = target })
        add(DialogChoice(if (inWatchlist) tr("Remove from Watchlist") else tr("Add to Watchlist")) {
            scope.launch { runCatching { WatchlistStore.toggle(target) }.onFailure { onError(it.message ?: tr("Unknown error")) } }
        })
        if (HiddenItemsStore.isHidden(target)) {
            add(DialogChoice(tr("Unhide")) { act { TitleActions.unhide(target) } })
        } else {
            add(DialogChoice(tr("Hide from this profile")) { act { TitleActions.hide(target) } })
        }
        if (target.isMovie) {
            // A partly watched movie (Continue Watching) or an unknown state offers Mark as watched.
            val isWatched = watched == true
            add(DialogChoice(if (isWatched) tr("Mark as unwatched") else tr("Mark as watched")) { act { TitleActions.setMovieWatched(target, !isWatched) } })
        } else {
            if (episode != null) {
                val isWatched = watched == true
                add(DialogChoice(if (isWatched) tr("Mark %s as unwatched", episode.code) else tr("Mark %s as watched", episode.code)) {
                    act { TitleActions.setEpisodeWatched(target, episode, !isWatched) }
                })
            }
            add(DialogChoice(tr("Bulk mark as watched…")) { navigator.openDetails(target, openWatchState = true) })
        }
        addAll(extra)
        add(DialogChoice(tr("Cancel")) {})
    }
    ChoiceDialog(title = card.title, choices = choices, onDismiss = onDismiss)
}
