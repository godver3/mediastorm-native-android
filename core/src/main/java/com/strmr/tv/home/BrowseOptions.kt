package com.strmr.tv.home

import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

enum class BrowseSort(val value: String, private val english: String) {
    DEFAULT("default", trMark("Default")),
    ADDED("added", trMark("Date Added")),
    NAME("name", trMark("Name")),
    YEAR("year", trMark("Year")),
    DURATION("duration", trMark("Duration")),
    RATING("rating", trMark("Rating"));

    val label: String get() = tr(english)

    /** Names read A to Z; dates, lengths and ratings start at the top. */
    val ascendingByDefault: Boolean get() = this == NAME
}

/** Watch-status filter, in the server's vocabulary. */
enum class WatchFilter(val value: String, private val english: String) {
    ALL("all", trMark("Any Status")),
    UNWATCHED("unwatched", trMark("Unwatched")),
    IN_PROGRESS("in_progress", trMark("In Progress")),
    WATCHED("watched", trMark("Watched"));

    val label: String get() = tr(english)
}

enum class RatingSource(val value: String, val label: String) {
    IMDB("imdb", "IMDb"),
    TMDB("tmdb", "TMDB"),
    TRAKT("trakt", "Trakt"),
    LETTERBOXD("letterboxd", "Letterboxd"),
    TOMATOES("tomatoes", "Rotten Tomatoes"),
    AUDIENCE("audience", "RT Audience"),
    METACRITIC("metacritic", "Metacritic"),
}

/** The browse grid's sort and filters. Changing any of them reloads the list. */
data class BrowseOptions(
    val sort: BrowseSort = BrowseSort.DEFAULT,
    val ascending: Boolean = false,
    val ratingSource: RatingSource = RatingSource.IMDB,
    val kind: BrowseKind? = null,
    val watch: WatchFilter = WatchFilter.ALL,
    val genres: Set<String> = emptySet(),
    val letter: String? = null,
) {
    val isFiltered: Boolean get() = kind != null || watch != WatchFilter.ALL || genres.isNotEmpty()

    /** Picks a sort, or flips the direction when it is already the current one. */
    fun choose(sort: BrowseSort): BrowseOptions {
        val next = if (this.sort == sort && sort != BrowseSort.DEFAULT) copy(ascending = !ascending)
        else copy(sort = sort, ascending = sort.ascendingByDefault)
        return if (sort != BrowseSort.NAME) next.copy(letter = null) else next
    }

    fun query(list: BrowseList): Map<String, String> = buildMap {
        if (sort != BrowseSort.DEFAULT && sort in list.sorts) {
            put("sortBy", sort.value)
            put("sortDirection", if (ascending) "asc" else "desc")
            if (sort == BrowseSort.RATING && list.filters) put("ratingSource", ratingSource.value)
        }
        if (!list.filters) return@buildMap
        put("includeFacets", "true")
        kind?.let { put("filterMediaType", it.mediaType) }
        if (watch != WatchFilter.ALL) put("watchStatus", watch.value)
        if (genres.isNotEmpty()) put("genres", genres.sorted().joinToString(","))
        letter?.let { put("alphabet", it) }
    }
}

/**
 * The sorts the server applies for this source. Custom lists are sorted and filtered by
 * `display-list` itself; genre and decade lists pass name / year / rating on to TMDB
 * discover (default: popularity); the charts come in their own order.
 */
val BrowseList.sorts: List<BrowseSort>
    get() = when (this) {
        is BrowseList.Custom, BrowseList.Watchlist, BrowseList.PermanentPrequeue -> BrowseSort.entries
        is BrowseList.Genre, is BrowseList.Decade, is BrowseList.Remote, is BrowseList.Service, is BrowseList.Trending ->
            listOf(BrowseSort.DEFAULT, BrowseSort.NAME, BrowseSort.YEAR, BrowseSort.RATING)
        is BrowseList.Library -> listOf(BrowseSort.DEFAULT, BrowseSort.ADDED, BrowseSort.NAME, BrowseSort.YEAR)
        else -> emptyList()
    }

/** The A–Z index under a Name sort: the profile's own lists and libraries. */
val BrowseList.indexesLetters: Boolean get() = filters || this is BrowseList.Library

/** Movies / Shows, watch status, genre facets and the A–Z index: the profile's own lists. */
val BrowseList.filters: Boolean
    get() = this is BrowseList.Custom || this == BrowseList.Watchlist || this == BrowseList.PermanentPrequeue

/** A random pick only makes sense past a handful of titles. */
val BrowseList.offersRandom: Boolean
    get() = this !is BrowseList.TopTen && this != BrowseList.ContinueWatching && this != BrowseList.Hidden

/** A TMDB genre; the server passes the id straight to TMDB discover. */
data class TmdbGenre(val id: Int, val name: String)

/** TMDB's genres for this kind; movie and TV genre ids differ. */
val BrowseKind.genres: List<TmdbGenre>
    get() = if (this == BrowseKind.MOVIES) movieGenres else tvGenres

/** Decades TMDB discover has enough titles for, newest first. */
val BrowseKind.decades: List<Int>
    get() = (2020 downTo (if (this == BrowseKind.MOVIES) 1930 else 1950) step 10).toList()

private val movieGenres
    get() = listOf(
        TmdbGenre(28, tr("Action")), TmdbGenre(12, tr("Adventure")), TmdbGenre(16, tr("Animation")), TmdbGenre(35, tr("Comedy")), TmdbGenre(80, tr("Crime")),
        TmdbGenre(99, tr("Documentary")), TmdbGenre(18, tr("Drama")), TmdbGenre(10751, tr("Family")), TmdbGenre(14, tr("Fantasy")), TmdbGenre(36, tr("History")),
        TmdbGenre(27, tr("Horror")), TmdbGenre(10402, tr("Music")), TmdbGenre(9648, tr("Mystery")), TmdbGenre(10749, tr("Romance")),
        TmdbGenre(878, tr("Science Fiction")), TmdbGenre(53, tr("Thriller")), TmdbGenre(10752, tr("War")), TmdbGenre(37, tr("Western")),
    )

private val tvGenres
    get() = listOf(
        TmdbGenre(10759, tr("Action & Adventure")), TmdbGenre(16, tr("Animation")), TmdbGenre(35, tr("Comedy")), TmdbGenre(80, tr("Crime")),
        TmdbGenre(99, tr("Documentary")), TmdbGenre(18, tr("Drama")), TmdbGenre(10751, tr("Family")), TmdbGenre(10762, tr("Kids")), TmdbGenre(9648, tr("Mystery")),
        TmdbGenre(10764, tr("Reality")), TmdbGenre(10765, tr("Sci-Fi & Fantasy")), TmdbGenre(10768, tr("War & Politics")), TmdbGenre(37, tr("Western")),
    )
