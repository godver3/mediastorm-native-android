package com.strmr.tv.ui.recordings

import com.strmr.tv.live.Recording
import com.strmr.tv.live.RecordingRules
import java.text.Normalizer

/**
 * Search and channel narrowing for the Recordings page, applied before the status filter so the
 * status counts follow what the search leaves. Every word must appear in the title, channel or
 * description, ignoring case and accents.
 */
object RecordingSearch {
    fun narrow(recordings: List<Recording>, query: String, channel: String?): List<Recording> {
        val terms = terms(query)
        return recordings.filter { r ->
            (channel == null || r.channelName == channel) && (terms.isEmpty() || matches(r, terms))
        }
    }

    /** Every channel with a recording, by name. */
    fun channels(recordings: List<Recording>): List<String> =
        recordings.map { it.channelName }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

    fun terms(query: String): List<String> = query.split(Regex("\\s+")).filter { it.isNotEmpty() }.map(::fold)

    fun matches(r: Recording, terms: List<String>): Boolean {
        val haystack = fold(listOf(RecordingRules.title(r), r.title, r.channelName, r.description.orEmpty()).joinToString(" "))
        return terms.all { haystack.contains(it) }
    }

    private fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
}
