package com.strmr.tv.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.CardEpisode
import com.strmr.tv.api.DetailsTarget
import com.strmr.tv.api.deleteMovieProgress
import com.strmr.tv.api.setWatched
import com.strmr.tv.app.AppLog
import com.strmr.tv.app.tr
import com.strmr.tv.home.hideFromContinueWatching
import com.strmr.tv.home.showInContinueWatching
import com.strmr.tv.ui.AppToast
import kotlinx.coroutines.CancellationException

/**
 * The title actions the long-press menus and the details page share (the Expo app's Home
 * actions): Set Aside, Hide from Continue Watching, Hide from this profile / Unhide and Mark
 * as watched / unwatched, each with the Expo app's toast. [changes] is bumped after every
 * one, so Home's playback rows, list grids and details pages refresh. Main thread only.
 */
object TitleActions {
    var changes by mutableIntStateOf(0)
        private set

    /** Runs `action`, then the success toast; a failure shows `failure` and is logged. True on success. */
    private suspend fun run(name: String, target: DetailsTarget, success: String, failure: String, action: suspend () -> Unit): Boolean =
        try {
            action()
            changes++
            AppLog.i("TitleActions", "$name ${target.titleId} (${target.name})")
            AppToast.show(success)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("TitleActions", "$name ${target.titleId} failed: ${e.message}")
            AppToast.show(failure)
            false
        }

    suspend fun setAside(target: DetailsTarget) =
        run("set-aside", target, tr("Added to Set Aside"), tr("Failed to add to Set Aside")) { SetAsideStore.add(target) }

    suspend fun removeFromSetAside(target: DetailsTarget) =
        run("remove-set-aside", target, tr("Removed from Set Aside"), tr("Failed to remove from Set Aside")) { SetAsideStore.remove(target) }

    suspend fun hideFromContinueWatching(target: DetailsTarget) =
        run("hide-continue-watching", target, tr("Removed from Continue Watching"), tr("Failed to remove from Continue Watching")) {
            ApiClient.hideFromContinueWatching(target.titleId)
        }

    /** Undoes [hideFromContinueWatching] (Settings › Hidden Items). */
    suspend fun showInContinueWatching(target: DetailsTarget) =
        run("show-continue-watching", target, tr("Back in Continue Watching"), tr("Failed to show in Continue Watching")) {
            ApiClient.showInContinueWatching(target.titleId)
        }

    suspend fun hide(target: DetailsTarget) =
        run("hide", target, tr("Hidden from this profile"), tr("Failed to hide item")) { HiddenItemsStore.hide(target) }

    suspend fun unhide(target: DetailsTarget) =
        run("unhide", target, tr("Unhidden"), tr("Failed to unhide item")) { HiddenItemsStore.unhide(target) }

    suspend fun setMovieWatched(movie: DetailsTarget, watched: Boolean) = run(
        if (watched) "mark-watched" else "mark-unwatched", movie,
        if (watched) tr("Marked as watched") else tr("Marked as unwatched"), tr("Failed to update watched state"),
    ) {
        // As the Expo app and tvOS: unwatched also drops the resume point, after the history change.
        ApiClient.setWatched(watched, movie)
        if (!watched) ApiClient.deleteMovieProgress(movie)
    }

    suspend fun setEpisodeWatched(series: DetailsTarget, episode: CardEpisode, watched: Boolean) = run(
        if (watched) "mark-watched ${episode.code}" else "mark-unwatched ${episode.code}", series,
        if (watched) tr("Marked as watched") else tr("Marked as unwatched"), tr("Failed to update watched state"),
    ) { ApiClient.setWatched(watched, episode, series) }

    /** Something else changed a title's state (a details page's watched button): refresh what shows it. */
    fun changed() { changes++ }
}
