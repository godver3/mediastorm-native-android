package com.strmr.tv.search

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.Title
import com.strmr.tv.app.AppLog
import com.strmr.tv.app.tr
import kotlinx.coroutines.CancellationException

/**
 * The Search page's AI mode: the field takes a description instead of a title, and the
 * server's AI picks run only on submit (never per keystroke). Offered only while the server
 * reports AI available; the mode is remembered for the app session.
 */
@Stable
class AiSearchState {
    /** Whether the server can answer AI searches; false until known, and on any failure. */
    var available by mutableStateOf(false); private set
    var enabled by mutableStateOf(sessionMode); private set

    var results by mutableStateOf<List<Title>>(emptyList()); private set
    /** The prompt `results` answer, or that is running. */
    var prompt by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Bumped by submit and Retry; the screen runs [run] keyed on it. */
    var submitToken by mutableIntStateOf(0); private set

    /** Whether the page is in AI mode (on, and offered). */
    val active get() = enabled && available

    suspend fun loadAvailability() {
        available = try {
            ApiClient.aiSearchAvailable()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "status failed", e)
            false
        }
    }

    /** Switches mode, clearing the last answer either way. */
    fun toggle() {
        enabled = !enabled
        sessionMode = enabled
        clear()
    }

    fun clear() {
        results = emptyList()
        prompt = null
        loading = false
        error = null
    }

    /** Asks for `text` (trimmed); blank does nothing. */
    fun submit(text: String) {
        val p = text.trim()
        if (p.isEmpty()) return
        prompt = p
        submitToken++
    }

    fun retry() { if (prompt != null) submitToken++ }

    /** Runs the submitted prompt; cancelled by the next submit or a mode change. */
    suspend fun run() {
        val p = prompt ?: return
        if (!active) return
        loading = true
        error = null
        results = emptyList()
        val started = System.currentTimeMillis()
        try {
            results = ApiClient.aiSearch(p).distinctBy { it.id }
            AppLog.i(TAG, "AI \"$p\": ${results.size} titles in ${System.currentTimeMillis() - started} ms")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "AI search failed", e)
            error = tr("AI search failed. Try again.")
        } finally {
            loading = false
        }
    }

    companion object {
        const val TAG = "Search"
        val PLACEHOLDER: String get() = tr("Describe what you want to watch")
        /** The mode for this app session (not persisted). */
        private var sessionMode = false
    }
}
