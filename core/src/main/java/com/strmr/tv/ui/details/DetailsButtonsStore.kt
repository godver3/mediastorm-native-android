package com.strmr.tv.ui.details

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.app.App
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.normalizedEnumKey
import com.strmr.tv.app.serverEnum
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

/** The details page's secondary actions that Customize Buttons can move to More, in row order. */
enum class DetailsAction(private val english: String) {
    /** Quality presets, right of Play: only on servers that offer presets for the title. */
    QUALITY(trMark("Quality")),
    START_OVER(trMark("Start Over")),
    VERSIONS(trMark("Versions")),
    CHOOSE_SOURCE(trMark("Choose Source")),
    TRACKS(trMark("Audio & Subtitles")),
    TRAILER(trMark("Trailer")),
    WATCHLIST(trMark("Watchlist")),
    LISTS(trMark("Manage Lists")),
    WATCHED(trMark("Watch State"));

    val title: String get() = tr(english)
}

/**
 * Which of the details page's secondary actions sit in the action row and which are listed in
 * More instead (Customize Buttons…, at the end of More). Play / Resume and More always stay in
 * the row, in a fixed order, so a hidden button only closes its gap. This device's choice (per
 * profile) over the profile's `clientUI.detailsButtonsInMore`; by default Manage Lists starts in More, Quality in the row right of Play (as on tvOS).
 */
object DetailsButtons {
    val defaultInMore = setOf(DetailsAction.LISTS)

    /**
     * Quality used to start in More (stored as "QUALITY", or "row:QUALITY" once moved): it is now
     * the device-wide preset dropdown beside Play, so those are ignored and only "more:QUALITY",
     * a move made since, puts it in More.
     */
    private const val QUALITY_IN_MORE = "more:QUALITY"

    private val prefs by lazy { App.context.getSharedPreferences("strmr", Context.MODE_PRIVATE) }
    private fun key(profileId: String) = "detailsButtons.inMore.$profileId"

    /** Bumped on every change, so the header and More recompose. */
    private var revision by mutableStateOf(0)

    fun inMore(profileId: String = ApiClient.profileId): Set<DetailsAction> {
        revision
        return override(profileId) ?: serverInMore() ?: defaultInMore
    }

    /** This device's choice for the profile; null follows the server. */
    fun override(profileId: String = ApiClient.profileId): Set<DetailsAction>? {
        revision
        return if (prefs.contains(key(profileId))) decode(prefs.getStringSet(key(profileId), emptySet())) else null
    }

    /** The profile's `clientUI.detailsButtonsInMore`, unknown ids dropped; null when unset. */
    fun serverInMore(): Set<DetailsAction>? = ServerUI.clientUI.detailsButtonsInMore?.mapNotNull { id ->
        serverEnum<DetailsAction>(id) ?: DetailsAction.entries.firstOrNull { it.title.normalizedEnumKey() == id.normalizedEnumKey() }
    }?.toSet()

    /** Back to the server's choice. */
    fun clear(profileId: String = ApiClient.profileId) {
        prefs.edit().remove(key(profileId)).apply()
        revision++
    }

    fun inRow(action: DetailsAction): Boolean = action !in inMore()

    fun setInRow(action: DetailsAction, shown: Boolean, profileId: String = ApiClient.profileId) {
        val more = inMore(profileId).let { if (shown) it - action else it + action }
        prefs.edit().putStringSet(key(profileId), encode(more)).apply()
        revision++
    }

    /** The stored names, else (nothing stored) the defaults; unknown names are dropped. */
    fun decode(stored: Set<String>?): Set<DetailsAction> {
        if (stored == null) return defaultInMore
        val named = stored.mapNotNull { name -> DetailsAction.entries.firstOrNull { it.name == name } }.toSet() - DetailsAction.QUALITY
        return if (QUALITY_IN_MORE in stored) named + DetailsAction.QUALITY else named
    }

    fun encode(more: Set<DetailsAction>): Set<String> =
        (more - DetailsAction.QUALITY).map { it.name }.toSet() + listOfNotNull(QUALITY_IN_MORE.takeIf { DetailsAction.QUALITY in more })
}

