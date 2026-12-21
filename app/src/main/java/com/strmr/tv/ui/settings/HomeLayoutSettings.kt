package com.strmr.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.strmr.tv.app.DeviceOverride
import com.strmr.tv.app.tr
import com.strmr.tv.home.CardSize
import com.strmr.tv.home.CardText
import com.strmr.tv.home.FocusedCardPosition
import com.strmr.tv.home.HeroSize
import com.strmr.tv.home.HeroTextSize
import com.strmr.tv.home.CarouselPick
import com.strmr.tv.home.HomeLayoutStore
import com.strmr.tv.home.HomeLayoutOptions
import com.strmr.tv.home.ShelfLayoutInfo
import com.strmr.tv.home.ShelfStyle
import com.strmr.tv.home.ShelfTransition
import com.strmr.tv.ui.LocalNavigator
import com.strmr.tv.ui.Page
import com.strmr.tv.ui.pageBackground

/**
 * Settings › Home Layout: each choice is this device's, over the profile's value ("Default"
 * follows it). "View Switcher on Home" shows the Home View pill under the tab bar. Select steps through the choices, as a tvOS option row does.
 */
@Composable
fun HomeLayoutSettings() {
    val s = HomeLayoutStore
    val profile = s.profile
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize().pageBackground(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { Text(tr("Home Layout"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) }
            item { Header(tr("Home View")) }
            item {
                Choice(tr("View Switcher on Home"), onOff(s.viewSwitcherSetting), Modifier.focusRequester(first)) { s.chooseViewSwitcher(toggle(s.viewSwitcherSetting)) }
            }
            val options = HomeLayoutOptions(s.topCarousel, s.focusedInfo)
            item { Header(tr("Carousel")) }
            item {
                // An independent carousel from one row, above the rows.
                Choice(tr("Top Carousel"), onOff(s.topCarouselSetting)) { s.chooseTopCarousel(toggle(s.topCarouselSetting)) }
            }
            if (options.showsCarouselRow) {
                item {
                    val rows = s.shelves
                    val chosen = rows.firstOrNull { it.id == s.carouselRow }
                    Choice(tr("Carousel Row"), chosen?.title ?: tr("Default (%s)", defaultCarouselRow(rows))) {
                        // Default → each of the profile's rows → Default.
                        s.chooseCarouselRow(cycleNullable(chosen, rows)?.id)
                    }
                }
                // The top half of the first row under the carousel's buttons.
                item { Choice(tr("Peek Next Row"), onOff(s.peekNextRowSetting)) { s.choosePeekNextRow(toggle(s.peekNextRowSetting)) } }
            }
            item { Header(tr("Hero")) }
            item {
                // The Classic hero: backdrop, logo, line and synopsis following the focused card.
                Choice(tr("Focused Title Info"), onOff(s.focusedInfoSetting)) { s.chooseFocusedInfo(toggle(s.focusedInfoSetting)) }
            }
            if (options.showsHeroSize) item {
                Choice(tr("Hero Size"), label(s.heroSize?.label, profile.heroSize.label)) {
                    s.chooseHeroSize(cycleNullable(s.heroSize, HeroSize.entries))
                }
            }
            // Hero text shows one shelf to a screen: Slide scrolls to the next, Swap fades to it.
            if (options.showsHeroSize && s.effectiveHeroSize.oneShelf) item {
                Choice(tr("Shelf Transition"), s.shelfTransitionSetting.label { it.label }) {
                    s.chooseShelfTransition(nextOverride(s.shelfTransitionSetting.override, ShelfTransition.entries))
                }
            }
            if (options.showsTextSize) item {
                Choice(options.textSizeLabel, s.heroTextSizeSetting.label { it.label }) { s.chooseHeroTextSize(nextOverride(s.heroTextSizeSetting.override, HeroTextSize.entries)) }
            }
            item { Header(tr("Cards")) }
            item {
                Choice(tr("Focused Card Position"), label(s.focusPosition?.label, profile.focusPosition.label)) {
                    s.chooseFocusPosition(cycleNullable(s.focusPosition, FocusedCardPosition.entries))
                }
            }
            item {
                Choice(tr("Card Size"), label(s.cardSize?.label, CardSize.nearest(profile.cardScale).label)) {
                    s.chooseCardSize(cycleNullable(s.cardSize, CardSize.entries))
                }
            }
            // One kind of row's card size; Default follows Card Size.
            items(ShelfStyle.entries, key = { "size-${it.name}" }) { style ->
                val chosen = s.styleCardSizes[style]
                Choice(style.cardSizeLabel, label(chosen?.label, CardSize.nearest(s.effectiveCardScale).label)) {
                    s.chooseStyleCardSize(style, cycleNullable(chosen, CardSize.entries))
                }
            }
            item { Choice(tr("Card Titles"), s.cardTextSetting.label { it.label }) { s.chooseCardText(nextOverride(s.cardTextSetting.override, CardText.entries)) } }
            item {
                Choice(tr("Posters Expand on Focus"), label(s.expandPosters?.let(::onOff), onOff(profile.expandPosters))) {
                    s.chooseExpandPosters(when (s.expandPosters) { null -> true; true -> false; false -> null })
                }
            }
            // Opening and folding in motion, the row gliding with it; off, they snap.
            if (s.usesExpandingPosters) item {
                Choice(tr("Animate Expansion"), onOff(s.animateExpansionSetting)) { s.chooseAnimateExpansion(toggle(s.animateExpansionSetting)) }
            }
            // The title's logo, line and overview on the opened card.
            if (s.usesExpandingPosters) item {
                Choice(tr("Show Info When Expanded"), onOff(s.expandedCardInfoSetting)) { s.chooseExpandedCardInfo(toggle(s.expandedCardInfoSetting)) }
            }
            item { Header(tr("Continue Watching")) }
            item {
                // Default → Shown → Hidden → Default.
                val profileShows = if (profile.excludeUpcomingFromContinue) tr("Hidden") else tr("Shown")
                Choice(tr("Upcoming Episodes in Continue Watching"), label(s.upcomingInContinue?.let(::shownHidden), profileShows)) {
                    s.chooseUpcomingInContinue(when (s.upcomingInContinue) { null -> true; true -> false; false -> null })
                }
            }
            item { Footer(upcomingInContinueFooter()) }
            if (s.shelves.isNotEmpty()) item { Header(tr("Rows")) }
            if (s.shelves.isNotEmpty()) item(key = "row-order") {
                val navigator = LocalNavigator.current
                Choice(tr("Row Order"), if (s.shelfOrder.isEmpty()) tr("Default") else tr("Custom")) { navigator.open(Page.RowOrder) }
            }
            items(s.ordered(s.shelves) { it.id }, key = { it.id }) { shelf ->
                val hidden = s.isHidden(shelf.id)
                val chosen = s.shelfStyles[shelf.id]
                val value = if (hidden) tr("Hidden") else label(chosen?.label, s.defaultStyle(shelf.id).label)
                // Default → each style → Hidden → Default.
                Choice(shelf.title, value) {
                    when {
                        hidden -> { s.setHidden(false, shelf.id); s.setStyle(null, shelf.id) }
                        chosen == null -> s.setStyle(ShelfStyle.entries.first(), shelf.id)
                        chosen == ShelfStyle.entries.last() -> s.setHidden(true, shelf.id)
                        else -> s.setStyle(ShelfStyle.entries[chosen.ordinal + 1], shelf.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ListItem(selected = false, onClick = onClick, headlineContent = { Text(title) }, supportingContent = { Text(value) }, modifier = modifier)
}

@Composable
private fun Header(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 14.dp, start = 4.dp))
}

@Composable
private fun Footer(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
}

private fun upcomingInContinueFooter() = tr(
    "Shown keeps a show whose next episode airs within the next 7 days in Continue Watching (it stays in My Upcoming too). " +
        "Hidden leaves it to My Upcoming. Saved on this device only.",
)

private fun shownHidden(value: Boolean) = if (value) tr("Shown") else tr("Hidden")

/** What Default shows: Top 10, else Trending, else the first row ([com.strmr.tv.home.CarouselPick]). */
private fun defaultCarouselRow(rows: List<ShelfLayoutInfo>): String =
    (rows.firstOrNull { it.id == CarouselPick.TOP_TEN } ?: rows.firstOrNull { it.id.startsWith("trending") } ?: rows.firstOrNull())?.title ?: tr("Top 10")

private fun label(chosen: String?, profile: String) = chosen ?: tr("Default (%s)", profile)

private fun onOff(value: Boolean) = if (value) tr("On") else tr("Off")

/** A synced on / off choice's label: this device's, else "Default (the server's)". */
private fun onOff(setting: DeviceOverride<Boolean>) = setting.label(::onOff)

/** Default → On → Off → Default. */
private fun toggle(setting: DeviceOverride<Boolean>) = nextOverride(setting.override, listOf(true, false))

/** null (Default) → each value → null. */
private fun <T> cycleNullable(current: T?, all: List<T>): T? {
    if (current == null) return all.first()
    val next = all.indexOf(current) + 1
    return if (next >= all.size) null else all[next]
}
