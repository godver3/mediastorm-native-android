package com.strmr.tv.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App
import com.strmr.tv.app.AppLog
import com.strmr.tv.app.DeviceOrder
import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride
import com.strmr.tv.app.serverEnum
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

/** Log tag area for the Home carousel (`adb logcat -s strmr.HomeCarousel`). */
const val CAROUSEL_LOG = "HomeCarousel"

/** Where the focused card sits in a Home row once it has scrolled to it (`homeShelfFocusModel`). */
enum class FocusedCardPosition(private val english: String) {
    LEFT(trMark("Left")), CENTER(trMark("Center")), RIGHT(trMark("Right"));

    val label: String get() = tr(english)
}

/** How much the hero (logo, line, overview) says above the focused row. */
enum class HeroSize(private val english: String) {
    FULL(trMark("Full")), COMPACT(trMark("Compact")), MINIMAL(trMark("Minimal")), OFF(trMark("Off"));

    val label: String get() = tr(english)

    /**
     * Focused Title Info is one shelf to a screen: the hero's text over the focused row alone, on
     * the bottom safe area, the rows above and below it out of sight. Every size with text is;
     * Off, with none, lists the rows under the menu.
     */
    val oneShelf: Boolean get() = this != OFF

    companion object {
        /** The size nearest the profile's `homeHeroScale` (0.5–1). */
        fun fromProfile(scale: Double) = if (scale >= 0.9) FULL else if (scale >= 0.7) COMPACT else MINIMAL
    }
}

enum class HeroTextSize(private val english: String, val scale: Float) {
    SMALL(trMark("Small"), 0.85f), MEDIUM(trMark("Medium"), 1f), LARGE(trMark("Large"), 1.15f);

    val label: String get() = tr(english)
}

/**
 * How Focused Title Info, one shelf to a screen, moves between shelves (and from the
 * carousel's controls into the first one): the rows scroll, or the page fades out, the next shelf
 * takes the place and it fades back in.
 */
enum class ShelfTransition(private val english: String) {
    SLIDE(trMark("Slide")), SWAP(trMark("Swap"));

    val label: String get() = tr(english)
}

enum class CardSize(private val english: String, val scale: Double) {
    SMALL(trMark("Small"), 0.6), MEDIUM(trMark("Medium"), 0.8), LARGE(trMark("Large"), 1.0),
    /** About 1.25 × Large: a 169 dp poster (tvOS 225 × 338 pt). */
    EXTRA_LARGE(trMark("Extra Large"), 1.25);

    val label: String get() = tr(english)

    companion object {
        fun nearest(scale: Double) = entries.minBy { kotlin.math.abs(it.scale - scale) }
    }
}

/**
 * Where a card's title and its year / episode line go: under the card, over
 * its bottom edge on a gradient (Expo's `showLandscapeTextOverlay` look), or nowhere.
 */
enum class CardText(private val english: String) {
    BELOW(trMark("Below")), OVERLAY(trMark("Overlay")),
    /** Over 16:9 cards only (landscape rows and posters opened on focus); posters stay bare. */
    OVERLAY_WIDE(trMark("Overlay on Expanded")),
    NONE(trMark("None"));

    val label: String get() = tr(english)

    /** Whether a card drawing its 16:9 art ([wide]) or its poster puts the text over it. */
    fun overlays(wide: Boolean) = this == OVERLAY || (this == OVERLAY_WIDE && wide)
}

/** How a Home row draws its cards. */
enum class ShelfStyle(private val english: String, private val englishCardSize: String) {
    POSTER(trMark("Poster"), trMark("Poster Cards")),
    /** The focused poster opens to a 16:9 card with the title's backdrop (`tvLandscapeOnFocus`). */
    EXPANDING_POSTER(trMark("Poster, Expands on Focus"), trMark("Expanding Poster Cards")),
    LANDSCAPE(trMark("Landscape"), trMark("Landscape Cards"));

    val label: String get() = tr(english)
    val cardSizeLabel: String get() = tr(englishCardSize)

    companion object {
        /** Shelves the Expo TV home draws landscape; the rest are posters. */
        fun isLandscapeByDefault(config: ShelfConfig) = config.id in landscapeIds || config.type == "collection-hub"

        private val landscapeIds = setOf(
            "continue-watching", "my-upcoming", "watch-something", "dashboard", "streaming-services",
            "recently-watched", "watch-together", "tonight", "live-favorites", "recordings",
        )
    }
}

/** The Home layout values the profile's `homeShelves` carry; the device settings override each. */
data class ProfileHomeLayout(
    val focusPosition: FocusedCardPosition = FocusedCardPosition.LEFT,
    val expandPosters: Boolean = true,
    val cardScale: Double = 1.0,
    val heroScale: Double = 1.0,
    /** `excludeUpcomingFromContinue`: Continue Watching leaves upcoming shows to My Upcoming. */
    val excludeUpcomingFromContinue: Boolean = true,
) {
    val heroSize: HeroSize get() = HeroSize.fromProfile(heroScale)

    companion object {
        fun from(
            focusModel: String?, disableCardExpansion: Boolean?, shelfScale: Double?, heroScale: Double?,
            excludeUpcomingFromContinue: Boolean? = null,
        ) = ProfileHomeLayout(
            focusPosition = FocusedCardPosition.entries.firstOrNull { it.name.equals(focusModel, ignoreCase = true) } ?: FocusedCardPosition.LEFT,
            expandPosters = disableCardExpansion != true,
            cardScale = clamp(shelfScale),
            heroScale = clamp(heroScale),
            excludeUpcomingFromContinue = excludeUpcomingFromContinue ?: true,
        )

        /** As the Expo app reads the scales: unset or non-positive is 1, else 0.5–1. */
        private fun clamp(scale: Double?) = if (scale == null || !scale.isFinite() || scale <= 0) 1.0 else scale.coerceIn(0.5, 1.0)
    }
}

/** The old "Home Style" pref (Classic / Carousel) as the two settings (Top Carousel, Focused Title Info). */
object HomeStyleMigration {
    const val OLD_KEY = "homeStyle"

    fun migrate(old: String?): Pair<Boolean, Boolean> = if (old == "CAROUSEL") true to false else false to true
}

/** Which Home Layout sub-settings show for the two switches. */
data class HomeLayoutOptions(val topCarousel: Boolean, val focusedInfo: Boolean) {
    val showsCarouselRow get() = topCarousel
    val showsHeroSize get() = focusedInfo
    /** Hero Text Size scales the Focused Title Info and the carousel's text. */
    val showsTextSize get() = topCarousel || focusedInfo
    val textSizeLabel get() = when {
        topCarousel && focusedInfo -> tr("Hero & Carousel Text Size")
        topCarousel -> tr("Carousel Text Size")
        else -> tr("Hero Text Size")
    }
}

/** Card sizes chosen for one kind of row, as saved in preferences ("LANDSCAPE=SMALL"). */
object StyleCardSizes {
    fun encode(sizes: Map<ShelfStyle, CardSize>): Set<String> = sizes.map { "${it.key.name}=${it.value.name}" }.toSet()

    fun decode(saved: Set<String>): Map<ShelfStyle, CardSize> = saved.mapNotNull { entry ->
        val style = ShelfStyle.entries.firstOrNull { it.name == entry.substringBefore('=') }
        val size = CardSize.entries.firstOrNull { it.name == entry.substringAfter('=') }
        if (style != null && size != null) style to size else null
    }.toMap()

    /** A style's card scale: its own size, else [cardSize]'s (the Card Size setting). */
    fun scale(sizes: Map<ShelfStyle, CardSize>, style: ShelfStyle, cardSize: Double) = sizes[style]?.scale ?: cardSize
}

/**
 * A row the profile has, for the per-row settings. [enabledOnServer] is the profile's own
 * on / off (`homeShelves.shelves[].enabled`): a row it turns off is hidden unless this device shows it.
 */
data class ShelfLayoutInfo(val id: String, val title: String, val landscapeByDefault: Boolean, val enabledOnServer: Boolean = true)

/** How the per-row maps (row → style, style → size) sit in preferences and come from the server. */
internal object LayoutMaps {
    fun styles(saved: Set<String>): Map<String, ShelfStyle> = saved.mapNotNull { entry ->
        val id = entry.substringBeforeLast('=')
        ShelfStyle.entries.firstOrNull { it.name == entry.substringAfterLast('=') }?.let { id to it }
    }.toMap()

    fun serverStyles(raw: Map<String, String>?): Map<String, ShelfStyle> =
        raw.orEmpty().mapNotNull { (id, v) -> serverEnum<ShelfStyle>(v)?.let { id to it } }.toMap()

    fun serverSizes(raw: Map<String, String>?): Map<ShelfStyle, CardSize> =
        raw.orEmpty().mapNotNull { (k, v) -> serverEnum<ShelfStyle>(k)?.let { st -> serverEnum<CardSize>(v)?.let { st to it } } }.toMap()
}

/**
 * The Home layout choices made on this device, each over the server's value: the profile's
 * `homeShelves` / `display` fields ([profile], [ServerUI.display]) or its `clientUI` ([ServerUI.clientUI]).
 * A null (cleared) choice follows the server, else the app's default. Saved in preferences;
 * Compose state, so Home redraws as either side changes.
 */
object HomeLayoutStore {
    private const val PREFS = "strmr.homeLayout"
    private val prefs by lazy { App.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    var profile by mutableStateOf(ProfileHomeLayout())
        private set
    var shelves by mutableStateOf<List<ShelfLayoutInfo>>(emptyList())
        private set

    init { migrateHomeStyle() }

    private val ui get() = ServerUI.clientUI
    private val isTv get() = App.platform.isTv

    private inline fun <reified E : Enum<E>> enumSetting(key: String, noinline server: () -> E?, noinline default: () -> E) =
        deviceOverride(key, OverrideCodec.enum<E>(), PREFS, server, default)
    private fun boolSetting(key: String, server: () -> Boolean?, default: () -> Boolean) =
        deviceOverride(key, OverrideCodec.bool, PREFS, server, default)

    val focusPositionSetting = enumSetting<FocusedCardPosition>("focusPosition", { profile.focusPosition }) { FocusedCardPosition.LEFT }
    val expandPostersSetting = boolSetting("expandPosters", { profile.expandPosters }) { true }
    val heroSizeSetting = enumSetting<HeroSize>("heroSize", { profile.heroSize }) { HeroSize.FULL }
    /** Card Size: null-able [CardSize]; the server's is the nearest to the profile's `homeShelfScale`. */
    val cardSizeSetting = enumSetting<CardSize>("cardSize", { null }) { CardSize.nearest(profile.cardScale) }
    /**
     * "Animate Expansion": an expanding poster opens and folds in motion, the row gliding with
     * it (on by default); off, the card and the row snap into place.
     */
    val animateExpansionSetting = boolSetting(ANIMATE_EXPANSION, { ui.animateExpansion }) { true }
    /** "Show Info When Expanded": an opened poster draws the logo, line and overview over its art (off by default). */
    val expandedCardInfoSetting = boolSetting(EXPANDED_CARD_INFO, { ui.expandedCardInfo }) { false }
    /**
     * "Top Carousel": an independent carousel fed by one row above the rows. Off by default on a
     * TV, on by default on a phone or tablet (as the iPhone app), where it is Home's only hero. The
     * server's: `display.disableMobileTopCarousel` / `homeShelves.mobileTopShelfMode` on a phone,
     * `tvTopShelfMode` "disabled" on a TV.
     */
    val topCarouselSetting = boolSetting(TOP_CAROUSEL, { serverTopCarousel() }) { !isTv }
    /** "Focused Title Info": the Classic hero following the focused card. On by default. */
    val focusedInfoSetting = boolSetting(FOCUSED_INFO, { ui.focusedInfo }) { true }
    val shelfTransitionSetting = enumSetting<ShelfTransition>("shelfTransition", { serverEnum<ShelfTransition>(ui.shelfTransition) }) { ShelfTransition.SLIDE }
    /** "Peek Next Row" (off by default): the carousel's buttons sit over the top half of the first row. */
    val peekNextRowSetting = boolSetting(PEEK_NEXT_ROW, { ui.peekNextRow }) { false }
    val heroTextSizeSetting = enumSetting<HeroTextSize>("heroTextSize", { serverEnum<HeroTextSize>(ui.heroTextSize) }) { HeroTextSize.MEDIUM }
    /** The card text; reads the old on/off "cardTitles" choice as Below / None. Below by default. */
    val cardTextSetting = deviceOverride("cardText", object : OverrideCodec<CardText> {
        override fun read(prefs: android.content.SharedPreferences, key: String): CardText? =
            OverrideCodec.enum<CardText>().read(prefs, key)
                ?: if (prefs.contains("cardTitles")) (if (prefs.getBoolean("cardTitles", true)) CardText.BELOW else CardText.NONE) else null
        override fun write(editor: android.content.SharedPreferences.Editor, key: String, value: CardText) {
            editor.putString(key, value.name).remove("cardTitles")
        }
    }, PREFS, { serverEnum<CardText>(ui.cardText) }) { CardText.BELOW }
    /** "View Switcher on Home": the Home View pill under the tab bar (off by default). */
    val viewSwitcherSetting = boolSetting("viewSwitcher", { ui.viewSwitcher }) { false }
    /** The row the carousel shows; the default (null) picks Top 10, else Trending, else the first row with titles. */
    val carouselRowSetting = deviceOverride("carouselRow", OverrideCodec.string, PREFS, { serverCarouselRow() }) { "" }
    /** This device's row order, by shelf id; empty follows the profile's ([DeviceOrder]). */
    val shelfOrderSetting = deviceOverride(SHELF_ORDER, OverrideCodec.list, PREFS, { null }) { emptyList() }

    val focusPosition: FocusedCardPosition? get() = focusPositionSetting.override
    val expandPosters: Boolean? get() = expandPostersSetting.override
    val heroSize: HeroSize? get() = heroSizeSetting.override
    val cardSize: CardSize? get() = cardSizeSetting.override
    val animateExpansion: Boolean get() = animateExpansionSetting.value
    val expandedCardInfo: Boolean get() = expandedCardInfoSetting.value
    val topCarousel: Boolean get() = topCarouselSetting.value
    val focusedInfo: Boolean get() = focusedInfoSetting.value
    val shelfTransition: ShelfTransition get() = shelfTransitionSetting.value
    val peekNextRow: Boolean get() = peekNextRowSetting.value
    val heroTextSize: HeroTextSize get() = heroTextSizeSetting.value
    val cardText: CardText get() = cardTextSetting.value
    val viewSwitcher: Boolean get() = viewSwitcherSetting.value
    /** The carousel's row: this device's, else the server's top shelf source; null picks one. */
    val carouselRow: String? get() = carouselRowSetting.value.takeIf { it.isNotEmpty() }
    val shelfOrder: List<String> get() = shelfOrderSetting.value

    /** Row styles chosen on this device, by shelf id. */
    var localShelfStyles by mutableStateOf(LayoutMaps.styles(prefs.getStringSet("shelfStyles", emptySet())!!))
        private set
    /** Every row's chosen style: this device's over the profile's `clientUI.shelfStyles`. */
    val shelfStyles: Map<String, ShelfStyle> get() = LayoutMaps.serverStyles(ui.shelfStyles) + localShelfStyles
    /** Card sizes chosen on this device for one kind of row; a kind not listed takes Card Size. */
    var localStyleCardSizes by mutableStateOf(StyleCardSizes.decode(prefs.getStringSet(STYLE_CARD_SIZES, emptySet())!!))
        private set
    /** This device's per-kind card sizes over the profile's `clientUI.styleCardSizes`. */
    val styleCardSizes: Map<ShelfStyle, CardSize> get() = LayoutMaps.serverSizes(ui.styleCardSizes) + localStyleCardSizes
    /**
     * Rows hidden (true) or shown (false) on this device; a row not listed follows the profile's
     * `enabled`. Hidden rows still load, so showing one again is immediate.
     */
    var hiddenOverrides by mutableStateOf(readHidden())
        private set
    /**
     * "Upcoming Episodes in Continue Watching" (device only): Shown keeps a show whose next
     * episode airs within [COMING_SOON_WINDOW_MS] in Continue Watching, Hidden leaves it to My
     * Upcoming; null follows the profile's `excludeUpcomingFromContinue`.
     */
    var upcomingInContinue by mutableStateOf(if (prefs.contains(UPCOMING_IN_CONTINUE)) prefs.getBoolean(UPCOMING_IN_CONTINUE, false) else null)
        private set

    /** Whether Continue Watching leaves out upcoming shows, given the view's profile value. */
    fun excludesUpcoming(profileExcludes: Boolean) = upcomingInContinue?.not() ?: profileExcludes

    val effectiveFocusPosition get() = focusPositionSetting.value
    val effectiveExpandPosters get() = expandPostersSetting.value
    /** Whether any row on Home draws expanding posters: by default, or set on a row. */
    val usesExpandingPosters get() = effectiveExpandPosters || ShelfStyle.EXPANDING_POSTER in shelfStyles.values
    val effectiveHeroSize get() = heroSizeSetting.value
    /** The same Card Size in every Top Carousel / Focused Title Info combination. */
    val effectiveCardScale get() = cardSize?.scale ?: profile.cardScale

    /** The card scale of rows drawn in a style: its own size, else Card Size's. */
    fun cardScale(style: ShelfStyle) = StyleCardSizes.scale(styleCardSizes, style, effectiveCardScale)

    fun chooseFocusPosition(v: FocusedCardPosition?) { focusPositionSetting.override = v }
    fun chooseExpandPosters(v: Boolean?) { expandPostersSetting.override = v }
    fun chooseAnimateExpansion(v: Boolean?) { animateExpansionSetting.override = v }
    fun chooseExpandedCardInfo(v: Boolean?) { expandedCardInfoSetting.override = v }
    fun chooseHeroSize(v: HeroSize?) { heroSizeSetting.override = v }
    fun chooseTopCarousel(v: Boolean?) {
        topCarouselSetting.override = v
        AppLog.i(CAROUSEL_LOG, "top carousel ${v?.let(::onOff) ?: "default"}")
    }
    fun chooseFocusedInfo(v: Boolean?) {
        focusedInfoSetting.override = v
        AppLog.i(CAROUSEL_LOG, "focused title info ${v?.let(::onOff) ?: "default"}")
    }
    fun choosePeekNextRow(v: Boolean?) {
        peekNextRowSetting.override = v
        AppLog.i(CAROUSEL_LOG, "peek next row ${v?.let(::onOff) ?: "default"}")
    }
    fun chooseCarouselRow(v: String?) {
        carouselRowSetting.override = v
        AppLog.i(CAROUSEL_LOG, "carousel row ${v ?: "default"}")
    }
    fun chooseHeroTextSize(v: HeroTextSize?) { heroTextSizeSetting.override = v }
    fun chooseShelfTransition(v: ShelfTransition?) { shelfTransitionSetting.override = v }
    fun chooseCardSize(v: CardSize?) { cardSizeSetting.override = v }
    /** Sets one kind of row's card size; null follows the server, else Card Size. */
    fun chooseStyleCardSize(style: ShelfStyle, v: CardSize?) {
        localStyleCardSizes = if (v == null) localStyleCardSizes - style else localStyleCardSizes + (style to v)
        prefs.edit().putStringSet(STYLE_CARD_SIZES, StyleCardSizes.encode(localStyleCardSizes)).apply()
    }
    fun chooseCardText(v: CardText?) { cardTextSetting.override = v }
    fun chooseUpcomingInContinue(v: Boolean?) {
        upcomingInContinue = v
        prefs.edit().apply { if (v == null) remove(UPCOMING_IN_CONTINUE) else putBoolean(UPCOMING_IN_CONTINUE, v) }.apply()
    }
    fun chooseViewSwitcher(v: Boolean?) { viewSwitcherSetting.override = v }

    fun defaultStyle(shelf: String): ShelfStyle = when {
        shelves.any { it.id == shelf && it.landscapeByDefault } -> ShelfStyle.LANDSCAPE
        effectiveExpandPosters -> ShelfStyle.EXPANDING_POSTER
        else -> ShelfStyle.POSTER
    }

    fun style(shelf: String) = shelfStyles[shelf] ?: defaultStyle(shelf)

    /** What a row gets with no choice on this device: the server's style, else the default. */
    fun serverStyle(shelf: String) = LayoutMaps.serverStyles(ui.shelfStyles)[shelf] ?: defaultStyle(shelf)

    /** Sets a row's style on this device; null follows the server. */
    fun setStyle(style: ShelfStyle?, shelf: String) {
        localShelfStyles = if (style == null) localShelfStyles - shelf else localShelfStyles + (shelf to style)
        prefs.edit().putStringSet("shelfStyles", localShelfStyles.map { "${it.key}=${it.value.name}" }.toSet()).apply()
    }

    /** Whether the profile itself turns the row off. */
    fun serverHides(shelf: String) = shelves.firstOrNull { it.id == shelf }?.enabledOnServer == false

    fun isHidden(shelf: String) = hiddenOverrides[shelf] ?: serverHides(shelf)

    /** Hides or shows a row on this device; null follows the profile. */
    fun setHidden(hidden: Boolean?, shelf: String) {
        hiddenOverrides = if (hidden == null) hiddenOverrides - shelf else hiddenOverrides + (shelf to hidden)
        prefs.edit()
            .putStringSet("hiddenShelves", hiddenOverrides.filterValues { it }.keys)
            .putStringSet(SHOWN_SHELVES, hiddenOverrides.filterValues { !it }.keys)
            .apply()
    }

    /** Saves the row order; empty returns to the profile's. */
    fun chooseShelfOrder(order: List<String>) { shelfOrderSetting.override = order.takeIf { it.isNotEmpty() } }

    /** [shelves] (in the profile's order) in this device's row order. */
    fun <T> ordered(shelves: List<T>, id: (T) -> String): List<T> = DeviceOrder.apply(shelves, shelfOrder, id)

    /** Called by Home after loading the profile's settings and planning its rows. */
    fun update(profile: ProfileHomeLayout, shelves: List<ShelfLayoutInfo>) {
        if (profile != this.profile) this.profile = profile
        if (shelves != this.shelves) this.shelves = shelves
    }

    /** Clears every Home layout choice made on this device, so each follows the server again. */
    fun clearAll() {
        listOf(
            focusPositionSetting, expandPostersSetting, heroSizeSetting, cardSizeSetting, animateExpansionSetting,
            expandedCardInfoSetting, topCarouselSetting, focusedInfoSetting, shelfTransitionSetting, peekNextRowSetting,
            heroTextSizeSetting, cardTextSetting, viewSwitcherSetting, carouselRowSetting, shelfOrderSetting,
        ).forEach { it.clear() }
        localShelfStyles.keys.toList().forEach { setStyle(null, it) }
        localStyleCardSizes.keys.toList().forEach { chooseStyleCardSize(it, null) }
        hiddenOverrides.keys.toList().forEach { setHidden(null, it) }
        chooseUpcomingInContinue(null)
    }

    private fun serverTopCarousel(): Boolean? {
        val d = ServerUI.display
        return if (isTv) {
            if (d.tvTopShelfMode == "disabled") false else null
        } else {
            d.disableMobileTopCarousel?.not() ?: d.mobileTopShelfMode?.let { it != "disabled" }
        }
    }

    private fun serverCarouselRow(): String? {
        val d = ServerUI.display
        return if (isTv) d.tvTopShelfSourceId?.takeIf { d.tvTopShelfMode == "shelf" }
        else d.mobileTopShelfSourceId?.takeIf { d.mobileTopShelfMode == "shelf" }
    }

    private fun readHidden(): Map<String, Boolean> =
        prefs.getStringSet("hiddenShelves", emptySet())!!.associateWith { true } +
            prefs.getStringSet(SHOWN_SHELVES, emptySet())!!.associateWith { false }

    /** The first pass's one "Home Style" choice becomes the two settings, then its key goes. */
    private fun migrateHomeStyle() {
        if (!prefs.contains(HomeStyleMigration.OLD_KEY)) return
        val (carousel, info) = HomeStyleMigration.migrate(prefs.getString(HomeStyleMigration.OLD_KEY, null))
        prefs.edit().putBoolean(TOP_CAROUSEL, carousel).putBoolean(FOCUSED_INFO, info).remove(HomeStyleMigration.OLD_KEY).apply()
        AppLog.i(CAROUSEL_LOG, "migrated home style: top carousel ${onOff(carousel)}, focused info ${onOff(info)}")
    }

    private fun onOff(v: Boolean) = if (v) "on" else "off"

    private const val TOP_CAROUSEL = "topCarousel"
    private const val PEEK_NEXT_ROW = "peekNextRow"
    private const val FOCUSED_INFO = "focusedInfo"
    private const val STYLE_CARD_SIZES = "styleCardSizes"
    private const val SHELF_ORDER = "shelfOrder"
    private const val SHOWN_SHELVES = "shownShelves"
    private const val ANIMATE_EXPANSION = "animateExpansion"
    private const val EXPANDED_CARD_INFO = "expandedCardInfo"
    private const val UPCOMING_IN_CONTINUE = "upcomingInContinue"
}
