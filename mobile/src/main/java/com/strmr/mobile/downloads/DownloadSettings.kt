package com.strmr.mobile.downloads

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Settings › Downloads, kept on this device (as the iPhone and Expo apps keep them): Wi-Fi
 * only, simultaneous downloads (1–3), delete once watched, and the Downloads list's sort.
 * Compose state for the settings page; [changes] for the queue.
 */
object DownloadSettings {
    enum class Sort(private val english: String) {
        NEWEST(trMark("Newest First")),
        OLDEST(trMark("Oldest First")),
        NAME_ASCENDING(trMark("Name (A–Z)")),
        NAME_DESCENDING(trMark("Name (Z–A)"));

        val label: String get() = tr(english)
    }

    private val prefs by lazy { App.context.getSharedPreferences("strmr.downloads", Context.MODE_PRIVATE) }
    private val _changes = MutableStateFlow(0)
    /** Bumped when a setting the queue follows changes. */
    val changes: StateFlow<Int> = _changes

    private var wifiOnlyState by mutableStateOf(prefs.getBoolean("wifiOnly", false))
    private var maxConcurrentState by mutableStateOf(prefs.getInt("maxConcurrent", 1).coerceIn(1, 3))
    /** This device's choice over the profile's `clientUI.downloadsDeleteWatched`; off when neither says. */
    val deleteWatchedSetting = com.strmr.tv.app.deviceOverride(
        "deleteWatched", com.strmr.tv.app.OverrideCodec.bool, prefs = "strmr.downloads",
        server = { com.strmr.tv.app.ServerUI.clientUI.downloadsDeleteWatched },
    ) { false }
    private var keepAwakeState by mutableStateOf(prefs.getBoolean("keepScreenAwake", false))
    private var sortState by mutableStateOf(
        prefs.getString("sort", null)?.let { runCatching { Sort.valueOf(it) }.getOrNull() } ?: Sort.NEWEST,
    )

    var wifiOnly: Boolean
        get() = wifiOnlyState
        set(value) {
            wifiOnlyState = value
            prefs.edit().putBoolean("wifiOnly", value).apply()
            _changes.value += 1
        }

    var maxConcurrent: Int
        get() = maxConcurrentState
        set(value) {
            maxConcurrentState = value.coerceIn(1, 3)
            prefs.edit().putInt("maxConcurrent", maxConcurrentState).apply()
            _changes.value += 1
        }

    var deleteWatched: Boolean
        get() = deleteWatchedSetting.value
        set(value) { deleteWatchedSetting.override = value }

    /** Keeps the screen on while Downloads is open with downloads running (this device only). */
    var keepScreenAwake: Boolean
        get() = keepAwakeState
        set(value) {
            keepAwakeState = value
            prefs.edit().putBoolean("keepScreenAwake", value).apply()
        }

    var sort: Sort
        get() = sortState
        set(value) {
            sortState = value
            prefs.edit().putString("sort", value.name).apply()
        }
}
