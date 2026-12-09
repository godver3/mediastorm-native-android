package com.strmr.tv.ui.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App

/**
 * Settings › Playback › Up/Down Changes Channel (this device only, off by default). When on, a
 * live channel's Up / Down with the controls hidden step the channel; the controls open on
 * the button row, and the seek bar is reached through the row's Seek button.
 */
object LiveChannelKeysSettings {
    private val prefs by lazy { App.context.getSharedPreferences("strmr", Context.MODE_PRIVATE) }
    private const val KEY = "liveChannelKeys"

    var enabled by mutableStateOf(prefs.getBoolean(KEY, false))
        private set

    fun set(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean(KEY, value).apply()
    }
}
