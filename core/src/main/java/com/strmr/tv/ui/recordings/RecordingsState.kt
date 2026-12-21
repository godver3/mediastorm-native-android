package com.strmr.tv.ui.recordings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.app.AppLog
import com.strmr.tv.app.tr
import com.strmr.tv.live.Recording
import com.strmr.tv.live.RecordingFilter
import com.strmr.tv.live.RecordingRules
import com.strmr.tv.live.SeriesRule
import com.strmr.tv.live.cancelRecording
import com.strmr.tv.live.deleteRecording
import com.strmr.tv.live.deleteRecordingRule
import com.strmr.tv.live.recordingRules
import com.strmr.tv.live.recordings
import com.strmr.tv.live.updateRecordingPadding
import com.strmr.tv.ui.AppToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The Recordings page's data (Expo `NewRecordingsScreen` on TV): the profile's recordings in
 * the server's order (newest start first), the filter, the selected recording, and cancel /
 * delete with a toast and a reload, as Expo does. A failed refresh keeps the last list.
 */
class RecordingsState(private val scope: CoroutineScope) {
    var recordings by mutableStateOf<List<Recording>>(emptyList())
        private set
    /** The profile's recording rules, so a rule's airing offers to cancel the whole series. */
    var rules by mutableStateOf<List<SeriesRule>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var busyId by mutableStateOf<String?>(null)
        private set
    var filter by mutableStateOf(RecordingFilter.ALL)
    /** Search text: narrows by title, channel and description (see [RecordingSearch]). */
    var search by mutableStateOf("")
    /** One channel's recordings only (its name), or every channel. */
    var channel by mutableStateOf<String?>(null)
    var selectedId by mutableStateOf<String?>(null)
    /** Bumped after a delete: the deleted row had focus, so the page puts it on the new selection. */
    var deletions by mutableIntStateOf(0)
        private set

    /** The recordings the search and channel leave, before the status filter. */
    val narrowed: List<Recording> get() = RecordingSearch.narrow(recordings, search, channel)
    val visible: List<Recording> get() = narrowed.filter { filter.matches(it) }
    val channels: List<String> get() = RecordingSearch.channels(recordings)
    val isNarrowed: Boolean get() = channel != null || RecordingSearch.terms(search).isNotEmpty()

    fun clearNarrowing() {
        search = ""
        channel = null
        selectedId = null
    }
    val selected: Recording? get() = visible.firstOrNull { it.id == selectedId } ?: visible.firstOrNull()

    fun count(f: RecordingFilter) = narrowed.count { f.matches(it) }

    /** `quiet`: a poll or a reload after an action, without the Refresh button's spinner. */
    suspend fun load(quiet: Boolean = false) {
        if (!quiet) refreshing = true
        try {
            recordings = ApiClient.recordings()
            runCatching { ApiClient.recordingRules() }.getOrNull()?.let { rules = it }
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Recordings", "load failed: ${e.message}")
            error = e.message ?: tr("Failed to load recordings.")
        } finally {
            loading = false
            refreshing = false
        }
    }

    fun refresh() = scope.launch { load() }

    /** Cancels a scheduled recording or stops one in progress. */
    fun cancel(r: Recording) = act(r, "cancel", { tr("Cancelled %s.", it) }, tr("Failed to cancel recording.")) { ApiClient.cancelRecording(r.id) }

    /** The rule that scheduled a recording still to come or in progress (else null). */
    fun ruleFor(r: Recording): SeriesRule? =
        r.ruleId?.takeIf { RecordingRules.canCancel(r) }?.let { id -> rules.firstOrNull { it.id == id } }

    /** Deletes the recording's rule; the server cancels the airings it scheduled. */
    fun cancelSeries(r: Recording) {
        val rule = ruleFor(r) ?: return
        act(r, "cancel series", { tr("Cancelled the series %s.", it) }, tr("Failed to cancel the series recording.")) { ApiClient.deleteRecordingRule(rule.id) }
    }

    /** The deleted row's neighbour (the next, else the previous) becomes the selection, so its actions aren't a different recording's by surprise. */
    fun delete(r: Recording) = act(r, "delete", { tr("Deleted %s.", it) }, tr("Failed to delete recording.")) {
        ApiClient.deleteRecording(r.id)
        val list = visible
        val i = list.indexOfFirst { it.id == r.id }
        selectedId = (list.getOrNull(i + 1) ?: list.getOrNull(i - 1))?.id
        recordings = recordings.filter { it.id != r.id }
        deletions++
    }

    /**
     * Changes a scheduled or in-progress recording's padding; [before] is ignored once it has
     * started (the server refuses it). Errors (e.g. a recording that finished meanwhile) toast.
     */
    fun adjustPadding(r: Recording, before: Int, after: Int) =
        act(r, "padding", { tr("Padding updated for %s.", it) }, tr("Failed to change the padding.")) {
            val updated = ApiClient.updateRecordingPadding(
                r.id, before = before.takeUnless { com.strmr.tv.live.RecordingPadding.beforeLocked(r) || it == r.paddingBeforeSeconds },
                after = after,
            )
            recordings = recordings.map { if (it.id == updated.id) updated else it }
        }

    private fun act(r: Recording, verb: String, done: (String) -> String, failed: String, call: suspend () -> Unit) {
        if (busyId != null) return
        busyId = r.id
        scope.launch {
            try {
                call()
                AppLog.i("Recordings", "$verb ${r.id} (${r.status})")
                AppToast.show(done(RecordingRules.title(r)))
                load(quiet = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Recordings", "$verb ${r.id} failed: ${e.message}")
                AppToast.show(e.message ?: failed)
            } finally {
                busyId = null
            }
        }
    }
}
