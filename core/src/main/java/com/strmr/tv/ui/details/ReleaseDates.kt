package com.strmr.tv.ui.details

import com.strmr.tv.api.Release
import com.strmr.tv.api.Title
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Which window a release date is; the UI picks the icon (as the Expo details page does). */
enum class ReleaseKind(val label: String) {
    THEATRICAL("Theatrical release"),
    DIGITAL("Digital release"),
    PHYSICAL("Physical release"),
    TV("TV release"),
    HOME("Home release"),
}

/** One release window on a movie's details page: "Mar 5, 2026 · US". */
data class ReleaseDateEntry(val kind: ReleaseKind, val text: String)

object ReleaseDates {
    fun entries(title: Title?): List<ReleaseDateEntry> {
        if (title == null || title.mediaType != "movie") return emptyList()
        val out = mutableListOf<ReleaseDateEntry>()
        title.theatricalRelease?.let(::describe)?.let { out += ReleaseDateEntry(ReleaseKind.THEATRICAL, it) }
        title.homeRelease?.let { r ->
            val kind = when (r.type?.lowercase()) {
                "digital" -> ReleaseKind.DIGITAL
                "physical" -> ReleaseKind.PHYSICAL
                "tv" -> ReleaseKind.TV
                else -> ReleaseKind.HOME
            }
            describe(r)?.let { out += ReleaseDateEntry(kind, it) }
        }
        return out
    }

    fun describe(r: Release): String? {
        val raw = r.date?.takeIf { it.isNotBlank() } ?: return null
        val date = runCatching {
            LocalDate.parse(raw.take(10)).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        }.getOrDefault(raw)
        return listOfNotNull(date, r.country?.takeIf { it.isNotBlank() }?.uppercase()).joinToString(" · ")
    }
}
