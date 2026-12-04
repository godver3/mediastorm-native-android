package com.strmr.tv.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App
import com.strmr.tv.app.ServerUI

/**
 * The Home view on show (All, Movies, Shows or a custom page) and the profile's views, which
 * live on the server (`homeShelves.views`; read with Home, not kept on the device). The Home
 * tab's view ([home]) is this device's choice for the profile, else the profile's
 * `clientUI.defaultHomeViewId`, else All; one the views no longer have falls back to All. A
 * view's own tab shows its view ([show]) without changing [home]. Compose state; main thread only.
 */
object HomeViewStore {
    private val prefs by lazy { App.context.getSharedPreferences("strmr.homeView", Context.MODE_PRIVATE) }

    private var profileId: String? = null

    /** The profile's views, as Home last read them from the server. */
    var views by mutableStateOf<Map<String, HomeViewSettings>>(emptyMap())
        private set
    /** The view on show: [home] on the Home tab, or the view of the view tab open. */
    var current by mutableStateOf(HomeViews.ALL)
        private set
    /** This device's Home view for the profile; null follows the server's default. */
    var localHome by mutableStateOf<String?>(null)
        private set
    /** The views have been read from the server since the profile was chosen. */
    private var loaded = false

    /** The Home tab's own view: this device's, else the profile's default, else All. */
    val home: String get() = localHome ?: serverHome ?: HomeViews.ALL

    /** The profile's `clientUI.defaultHomeViewId`, when it names a view this client has. */
    val serverHome: String?
        get() = ServerUI.clientUI.defaultHomeViewId?.takeIf { it.isNotEmpty() }?.let(HomeViews::parse)
            ?.takeIf { it in ids || (!loaded && HomeViews.isCustom(it)) }

    val ids: List<String> get() = HomeViews.ids(views)
    val filter: HomeMediaFilter get() = HomeViews.filter(current, views)

    fun label(view: String) = HomeViews.label(view, views)

    /** The views Movies, Shows and custom pages, in picker order. */
    val pageIds: List<String> get() = ids.filter { it != HomeViews.ALL }

    /** Switches to a profile: its view on this device (else its default), until Home loads its views. */
    fun activate(profileId: String) {
        if (profileId == this.profileId) return
        this.profileId = profileId
        loaded = false
        views = emptyMap()
        // Views were once kept on the device; the server has them.
        prefs.edit().remove("views.$profileId").apply()
        localHome = prefs.getString("view.$profileId", null)?.let(HomeViews::parse)
        current = home
    }

    /** The profile's current views, from a Home load; a view that has gone falls back to All. */
    fun update(next: Map<String, HomeViewSettings>) {
        val wasHome = current == home
        loaded = true
        if (next != views) views = next
        if (localHome != null && localHome !in ids) keepHome(null)
        if (wasHome || current !in ids) current = home.takeIf { it in ids } ?: HomeViews.ALL
    }

    /** Shows [view] on the Home tab and remembers it as Home's view. */
    fun select(view: String) {
        keepHome(valid(view))
        current = home
    }

    /** Back to the profile's default view on this device. */
    fun clearHome() {
        keepHome(null)
        current = valid(home)
    }

    /** Shows [view] for its own tab, leaving Home's remembered view as it is. */
    fun show(view: String) {
        current = valid(view)
    }

    private fun valid(view: String): String {
        val next = HomeViews.parse(view)
        // Before the views load, a page is trusted; Home falls back if it's gone.
        return if (next in ids || (!loaded && HomeViews.isCustom(next))) next else HomeViews.ALL
    }

    private fun keepHome(view: String?) {
        localHome = view
        profileId?.let { id -> prefs.edit().apply { if (view == null) remove("view.$id") else putString("view.$id", view) }.apply() }
    }
}
