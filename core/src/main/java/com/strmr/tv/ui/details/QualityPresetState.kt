package com.strmr.tv.ui.details

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.DetailsTarget
import com.strmr.tv.api.QualityPreset
import com.strmr.tv.api.LibraryCopyRule
import com.strmr.tv.api.QualityPresetChoices
import com.strmr.tv.api.libraryCopyRule
import com.strmr.tv.api.qualityPresets
import com.strmr.tv.app.tr
import com.strmr.tv.player.PlaybackCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * The quality preset picked on this device, plus the name of the preset that ranks each title
 * (for the Play error when nothing matched it).
 *
 * A preset picked on a details page is the device's choice for every title of that media type
 * (per profile), kept across restarts until another is picked: Play, the warm-up and Choose
 * Source send it with every title, so the server ranks with it. A title it isn't offered for
 * (or the server refuses it for) falls back to the server's choice. "Library copy" is about one
 * title's file, so it stays a pick for that title until the app restarts.
 */
object QualityPresetPicks {
    private val titlePicks = ConcurrentHashMap<String, String>()
    private val refused = ConcurrentHashMap.newKeySet<String>()
    private val active = ConcurrentHashMap<String, String>()
    /** Offered presets per title, so a device pick the title isn't offered is not sent. */
    private val offeredIds = ConcurrentHashMap<String, Set<String>>()
    private fun key(profile: String, titleId: String) = "$profile|$titleId"

    /** Where the device picks are kept; swapped in tests. */
    internal var store: PickStore = PrefsPickStore
    private var revision by mutableStateOf(0)

    interface PickStore {
        fun get(key: String): String?
        fun set(key: String, id: String)
    }

    private object PrefsPickStore : PickStore {
        private val prefs by lazy {
            com.strmr.tv.app.App.context.getSharedPreferences("strmr", android.content.Context.MODE_PRIVATE)
        }
        override fun get(key: String) = prefs.getString(key, null)
        override fun set(key: String, id: String) { prefs.edit().putString(key, id).apply() }
    }

    private fun deviceKey(profile: String, isMovie: Boolean) =
        "qualityPresets.devicePick.$profile.${if (isMovie) "movie" else "series"}"

    /** The device's pick for a media type (null: none yet, the server chooses). */
    fun devicePick(isMovie: Boolean, profile: String = ApiClient.profileId): String? {
        revision
        return store.get(deviceKey(profile, isMovie))
    }

    /**
     * The preset sent with [target]'s prequeues and searches: its "Library copy" pick, else the
     * device's pick for its media type when the title is offered it (null: the server chooses).
     */
    fun picked(target: DetailsTarget, profile: String = ApiClient.profileId): String? {
        val k = key(profile, target.titleId)
        titlePicks[k]?.let { return it }
        if (k in refused) return null
        val d = devicePick(target.isMovie, profile) ?: return null
        val offered = offeredIds[k]
        return if (offered != null && d !in offered) null else d
    }

    /** Picks [id] on [target]'s page: see the class comment. [both]: a preset for either media type. */
    fun pick(target: DetailsTarget, id: String, both: Boolean = false, profile: String = ApiClient.profileId) {
        val k = key(profile, target.titleId)
        if (id == QualityPresetChoices.LIBRARY) {
            titlePicks[k] = id
        } else {
            titlePicks.remove(k)
            refused.remove(k)
            (if (both) listOf(true, false) else listOf(target.isMovie)).forEach { store.set(deviceKey(profile, it), id) }
        }
        revision++
    }

    /**
     * Phone page: whether the Quality dropdown sits beside Play (the default) or is listed in
     * More, per profile. The TV page keeps this with its other buttons (Customize Buttons).
     */
    fun besidePlay(profile: String = ApiClient.profileId): Boolean {
        revision
        return store.get("qualityPresets.inMore.$profile") != "1"
    }

    fun setBesidePlay(shown: Boolean, profile: String = ApiClient.profileId) {
        store.set("qualityPresets.inMore.$profile", if (shown) "0" else "1")
        revision++
    }

    /** The server refused the pick for [target]: it falls back to the server's choice. */
    fun reject(target: DetailsTarget, profile: String = ApiClient.profileId) {
        val k = key(profile, target.titleId)
        if (titlePicks.remove(k) == null) refused.add(k)
        revision++
    }

    internal fun setOffered(target: DetailsTarget, ids: Set<String>?, profile: String = ApiClient.profileId) {
        if (ids == null) offeredIds.remove(key(profile, target.titleId)) else offeredIds[key(profile, target.titleId)] = ids
    }

    /** The preset (not the simple ranking) ranking `titleId`'s releases, by name; null: none. */
    fun activeName(titleId: String, profile: String = ApiClient.profileId): String? = active[key(profile, titleId)]
    fun setActive(titleId: String, name: String?, profile: String = ApiClient.profileId) {
        if (name == null) active.remove(key(profile, titleId)) else active[key(profile, titleId)] = name
    }

    /** The Play / prequeue error when a preset ranked the title and no release passed it. */
    fun noMatchMessage(name: String) =
        tr("No release matched the quality preset “%s”. Try Choose Source → Other qualities, or pick another Quality.", name)
}

/**
 * The details page's Quality action: the presets offered for the title (none hides it
 * everywhere: row, More, Customize Buttons), which one is active, and picking one.
 */
class QualityPresetState(private val target: DetailsTarget, private val episode: () -> com.strmr.tv.api.Episode? = { null }) {
    var choices by mutableStateOf<QualityPresetChoices?>(null)
        private set
    /** Bumped on a pick, so Choose Source searches again instead of reusing its results. */
    var revision by mutableStateOf(0)
        private set
    /** Read through [QualityPresetPicks], whose state recomposes on a pick here or elsewhere. */
    private val pickedHere: String? get() = QualityPresetPicks.picked(target)
    /** Completes once the presets have been asked for the first time (whatever the answer). */
    private val firstLoad = CompletableDeferred<Unit>()

    /** Asks for the presets; again once the series' Play episode is known (it decides "Library copy"). */
    suspend fun load() {
        try {
            choices = ApiClient.qualityPresets(target, episode())
            QualityPresetPicks.setOffered(target, choices?.offeredFor(target.isMovie)?.map { it.id }?.toSet())
            publishActive()
        } finally {
            firstLoad.complete(Unit)
        }
    }

    /**
     * Waits, up to [timeoutMs], for the first load (Play asks [libraryRule] first). A library
     * title (no presets asked) does not wait.
     */
    suspend fun awaitLoaded(timeoutMs: Long = 5_000) {
        if (target.fromLibrary || firstLoad.isCompleted) return
        withTimeoutOrNull(timeoutMs) { firstLoad.await() }
    }

    /** Which library copies Play takes (see [libraryCopyRule]); while the presets load, all of them. */
    val libraryRule: LibraryCopyRule get() = libraryCopyRule(choices, target.isMovie, pickedHere)

    val offered: List<QualityPreset> get() = offered(choices, target.isMovie)
    val visible: Boolean get() = offered.isNotEmpty()
    val activeId: String? get() = activeId(choices, target.isMovie, pickedHere)
    val defaultId: String? get() = choices?.let { QualityPresetChoices.idOf(it.default(target.isMovie)) }
    val activeName: String? get() = activeName(choices, target.isMovie, pickedHere)
    val label: String get() = label(activeName)
    /** The pick to send with a search (null: let the server choose). */
    val requested: String? get() = pickedHere
    /**
     * A preset (not the simple ranking, nor "Library copy", which ranks nothing) ranks this title:
     * Choose Source lists Other qualities.
     */
    val presetRanked: Boolean get() = visible && activeId != null && activeId != QualityPresetChoices.SIMPLE &&
        activeId != QualityPresetChoices.LIBRARY

    /**
     * Picks [id]: this device's preset for every title of the media type ("Library copy": for
     * this title only). The warm prequeue is cancelled and restarted with it and Choose Source
     * searches again.
     */
    fun pick(id: String) {
        if (id == activeId) return
        val both = choices?.offered?.firstOrNull { it.id == id }?.mediaType.isNullOrEmpty()
        QualityPresetPicks.pick(target, id, both)
        revision++
        publishActive()
        PlaybackCoordinator.rewarm(target)
    }

    private fun publishActive() =
        QualityPresetPicks.setActive(target.titleId, if (presetRanked) activeName else null)

    companion object {
        fun offered(c: QualityPresetChoices?, isMovie: Boolean) = c?.offeredFor(isMovie).orEmpty()

        fun activeId(c: QualityPresetChoices?, isMovie: Boolean, picked: String?): String? =
            picked ?: c?.let { QualityPresetChoices.idOf(it.current(isMovie)) }

        fun activeName(c: QualityPresetChoices?, isMovie: Boolean, picked: String?): String? {
            val id = activeId(c, isMovie, picked) ?: return null
            return offered(c, isMovie).firstOrNull { it.id == id }?.name
                ?: c?.current(isMovie)?.name?.ifEmpty { null }
        }

        fun label(name: String?) = if (name.isNullOrEmpty()) tr("Quality") else tr("Quality: %s", name)
    }
}
