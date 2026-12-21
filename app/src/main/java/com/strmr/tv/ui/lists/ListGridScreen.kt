package com.strmr.tv.ui.lists

import com.strmr.tv.app.tr
import com.strmr.tv.app.trCount
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.strmr.tv.home.BrowseList
import com.strmr.tv.home.BrowseOptions
import com.strmr.tv.home.BrowseSort
import com.strmr.tv.home.HomeLink
import com.strmr.tv.home.filters
import com.strmr.tv.home.indexesLetters
import com.strmr.tv.home.offersRandom
import com.strmr.tv.home.sorts
import com.strmr.tv.library.CustomListsStore
import com.strmr.tv.library.TitleActions
import com.strmr.tv.ui.ChoiceDialog
import com.strmr.tv.ui.DialogChoice
import com.strmr.tv.ui.GridCardSizeButton
import com.strmr.tv.library.WatchlistStore
import com.strmr.tv.ui.LocalNavigator
import com.strmr.tv.ui.Page
import com.strmr.tv.ui.pageBackground
import com.strmr.tv.ui.PageMargin
import com.strmr.tv.ui.PosterGrid
import com.strmr.tv.ui.fullWidth
import kotlinx.coroutines.launch

/**
 * A whole list as a poster grid, paged from `display-list` as focus nears the end: what a
 * Lists tile, an explore card, a streaming service, a collection hub card or Ask AI opens.
 * The server sorts and filters ([BrowseOptions]); any change reloads from the first page
 * ([ListGridModel]). The profile's own lists can be renamed or deleted here, and long press
 * removes a title.
 */
@Composable
fun ListGridScreen(list: BrowseList, query: Map<String, String> = emptyMap(), asTab: Boolean = false) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val model = remember { ListGridModel(list, query, scope) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val status = remember { FocusRequester() }

    val customId = model.customId
    val title = model.title
    val manageable = model.manageable
    val options = model.options
    val entries = model.entries
    val total = model.total
    val loadError = model.loadError

    // Only this list's own changes: an add re-reads it, a removal drops the title in place so focus stays near it.
    LaunchedEffect(customId) { model.followItemChanges() }
    LaunchedEffect(model.reloadKey) { model.reload() }
    // The Watchlist: a title added or removed elsewhere (a details page, a card's menu) re-reads in place.
    if (list == BrowseList.Watchlist) {
        val watchlistIds = WatchlistStore.items.map { it.id }
        var seenIds by remember { mutableStateOf(watchlistIds) }
        LaunchedEffect(watchlistIds) {
            if (watchlistIds == seenIds) return@LaunchedEffect
            seenIds = watchlistIds
            model.rereadLoaded()
        }
        LaunchedEffect(Unit) { WatchlistStore.refresh() }
    }
    // A title action (Set Aside, hide / unhide, watched) re-reads the loaded part in place, so its
    // state and badges show while focus stays on the card instead of jumping to the controls.
    var seenChanges by remember { mutableIntStateOf(TitleActions.changes) }
    LaunchedEffect(TitleActions.changes) {
        if (TitleActions.changes == seenChanges) return@LaunchedEffect
        seenChanges = TitleActions.changes
        model.rereadLoaded()
    }
    // Once the first cards are laid out (a frame after they arrive), focus the first. Not as a
    // tab: focus stays on the tab bar while the person moves along it.
    LaunchedEffect(entries.isNotEmpty()) {
        if (asTab || entries.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }

    val cards = model.cards
    // Nothing left to show (the last title removed, unhidden or hidden here): the status line
    // takes focus, so the page keeps it and Back still closes just this page.
    // As a tab, only once cards have shown: a tab that opens empty (an empty Watchlist) leaves
    // focus on the tab bar, else moving along the tabs gets pulled down into it.
    var hadCards by remember { mutableStateOf(false) }
    if (cards.isNotEmpty()) hadCards = true
    val settled = cards.isEmpty() && (loadError != null || total != null)
    LaunchedEffect(settled) {
        if (!settled || (asTab && !hadCards)) return@LaunchedEffect
        withFrameNanos { }
        runCatching { status.requestFocus() }
    }

    fun pickRandom() = model.pickRandom { link ->
        when (link) {
            is HomeLink.Details -> navigator.openDetails(link.target)
            is HomeLink.Library -> navigator.open(Page.LibraryShow(link.entry))
            else -> Unit
        }
    }

    // As a tab the page starts below the top bar, and scrolled cards clip there.
    val page = if (asTab) Modifier.fillMaxSize().padding(top = 76.dp).clipToBounds() else Modifier.fillMaxSize().pageBackground()
    Box(page) {
        PosterGrid(
            cards,
            first = first,
            contentPadding = PaddingValues(start = PageMargin, end = PageMargin, top = if (asTab) 16.dp else 40.dp, bottom = 32.dp),
            onNearEnd = { scope.launch { model.loadPage() } },
            // About half a page ahead, so a cold page (seconds) is usually in before the end.
            nearEndCards = ListGridModel.PAGE / 2,
            continueWatching = list == BrowseList.ContinueWatching,
            // Set Aside titles leave through the menu's Remove from Set Aside.
            extraActions = { card -> if (manageable) listOf(DialogChoice(tr("Remove from List")) { model.remove(card) }) else emptyList() },
            header = {
                fullWidth("header") {
                    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        // As on tvOS: the title with the card size button at its end, the controls below.
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                total?.let { Text(trCount(it, "%d title", "%d titles"), color = Color.White.copy(alpha = 0.6f)) }
                            }
                            GridCardSizeButton()
                        }
                        val parts = (list as? BrowseList.Service)?.parts.orEmpty()
                        if (list.sorts.isNotEmpty() || list.filters || list.offersRandom || parts.size > 1) {
                            BrowseControls(
                                list, options, { model.options = it }, model.genres, parts, model.part, { model.part = it }, model.picking,
                                onRandom = if (list.offersRandom) ::pickRandom else null,
                                onRename = if (manageable) { { renaming = true } } else null,
                                onDelete = if (manageable) { { deleting = true } } else null,
                            )
                        }
                        model.actionError?.let { Text(it, color = Color(0xFFFF6B6B)) }
                        if (list.indexesLetters && options.sort == BrowseSort.NAME && model.letters.isNotEmpty()) {
                            LetterIndex(model.letters, options.letter) { model.options = options.copy(letter = it) }
                        }
                    }
                }
            },
            footer = {
                // The next page is on its way: the grid hasn't ended.
                if (cards.isNotEmpty() && model.loadingMore) fullWidth("more") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                    }
                }
                if (cards.isEmpty()) fullWidth("status") {
                    Box(Modifier.focusRequester(status).focusable().padding(24.dp)) {
                        when {
                            loadError != null -> Text(loadError!!, color = Color(0xFFFF6B6B))
                            total != null -> Text(
                                if (options.isFiltered || options.letter != null) tr("No titles match these filters.") else tr("Nothing in this list yet."),
                                color = Color.White.copy(alpha = 0.6f),
                            )
                            else -> CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                        }
                    }
                }
            },
        )
    }

    if (renaming && customId != null) {
        ListNameDialog(tr("Rename List"), confirm = tr("Rename"), initial = title, renaming = customId, onDismiss = { renaming = false }) { name ->
            if (name != title) CustomListsStore.rename(customId, name)
        }
    }
    if (deleting && customId != null) {
        ChoiceDialog(
            title = tr("Delete “%s”?", title),
            message = tr("The titles stay in your library; only the list goes."),
            choices = listOf(
                DialogChoice(tr("Delete List")) {
                    scope.launch {
                        try {
                            CustomListsStore.delete(customId)
                            navigator.close()
                        } catch (e: Exception) {
                            model.actionError = e.message
                        }
                    }
                },
                DialogChoice(tr("Cancel")) {},
            ),
            onDismiss = { deleting = false },
        )
    }
}
