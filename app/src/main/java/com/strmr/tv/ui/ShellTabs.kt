package com.strmr.tv.ui

import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.strmr.tv.api.Profile
import com.strmr.tv.app.MenuTab
import com.strmr.tv.app.MenuTabs
import com.strmr.tv.home.HomeViewStore
import com.strmr.tv.home.HomeViews

internal enum class MainTab(private val english: String, val icon: ImageVector, val menu: MenuTab? = null) {
    HOME(trMark("Home"), Icons.Outlined.Home),
    LIVE(trMark("Live"), AppIcons.LiveTv, MenuTab.LIVE),
    RECORDINGS(trMark("Recordings"), AppIcons.Recordings, MenuTab.RECORDINGS),
    SPORTS(trMark("Sports"), AppIcons.Sports, MenuTab.SPORTS),
    WATCHLIST(trMark("Watchlist"), AppIcons.BookmarkBorder, MenuTab.WATCHLIST),
    LISTS(trMark("Lists"), Icons.AutoMirrored.Outlined.List, MenuTab.LISTS),
    CALENDAR(trMark("Calendar"), AppIcons.Event, MenuTab.CALENDAR),
    SEARCH(trMark("Search"), Icons.Outlined.Search),
    SETTINGS(trMark("Settings"), Icons.Outlined.Settings),
    ;

    val title: String get() = tr(english)
}

/** An entry of the menu (top bar or side menu): a page, or a Home view shown as its own entry (the Home page in that view). */
internal data class ShellTab(val key: String, val title: String, val icon: ImageVector, val page: MainTab, val view: String? = null) {
    /** Its key in Settings › Menu › Tab Order ([MenuTabs.tabOrder]): the view id, else the page's menu key. */
    val orderKey: String get() = view ?: page.name.lowercase()
    /** Home leads the menu and Settings ends it; the rest follow this device's Tab Order. */
    val pinnedFirst: Boolean get() = page == MainTab.HOME && view == null
    val pinnedLast: Boolean get() = page == MainTab.SETTINGS
}

/** The menu's entries, the same in both menu styles. */
internal object ShellTabs {
    /**
     * Visible entries in order: Home, then the views with their own tab and the pages in this
     * device's Tab Order (by default the views, then the pages), then Settings. Kids profiles
     * don't get Live TV (as in Expo).
     */
    fun build(profile: Profile?, viewTabs: List<String>): List<ShellTab> =
        MenuTabs.ordered(defaultOrder(profile, viewTabs), ShellTab::orderKey, ShellTab::pinnedFirst, ShellTab::pinnedLast)

    /** The entries Tab Order can move, in their current order. */
    fun orderable(profile: Profile?, viewTabs: List<String>): List<ShellTab> =
        build(profile, viewTabs).filterNot { it.pinnedFirst || it.pinnedLast }

    private fun defaultOrder(profile: Profile?, viewTabs: List<String>): List<ShellTab> = MainTab.entries.filter { tab ->
        val menu = tab.menu ?: return@filter true
        MenuTabs.isVisible(menu) && !(menu == MenuTab.LIVE && profile?.isKidsProfile == true)
    }.flatMap { tab ->
        val own = ShellTab(tab.name, if (tab == MainTab.HOME) HomeViewTabs.homeTitle(viewTabs) else tab.title, tab.icon, tab)
        if (tab != MainTab.HOME) listOf(own)
        else listOf(own) + viewTabs.map { ShellTab("view:$it", HomeViewStore.label(it), HomeViewTabs.icon(it), MainTab.HOME, it) }
    }

    /** The entry for [key]; a view tab turned off shows its page on the Home tab. */
    fun indexOf(tabs: List<ShellTab>, key: String): Int = tabs.indexOfFirst { it.key == key }.takeIf { it >= 0 }
        ?: tabs.indexOfFirst { it.page.name == key || (key.startsWith("view:") && it.page == MainTab.HOME) }.coerceAtLeast(0)

    /**
     * Shows [tab]'s Home view: a view's own tab shows Home in it; the Home tab its own view (one
     * without a tab), else All. A view tab leaves Home's remembered view as it is.
     */
    fun showView(tab: ShellTab, viewTabs: List<String>) {
        val homeView = HomeViewStore.home
        if (tab.view != null) HomeViewStore.show(tab.view)
        else if (tab.page == MainTab.HOME) HomeViewStore.select(if (homeView in viewTabs) HomeViews.ALL else homeView)
    }
}
