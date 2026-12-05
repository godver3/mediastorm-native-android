package com.strmr.tv.ui.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App

/**
 * Dolby Vision Profile 7: rewrite Profile 7 video on this device (to Profile 8.1, or the HDR10
 * base layer) so its decoders can play it; read when a playback starts (player/dv7/Dv7Playback).
 * Always on: off only made Profile 7 files fail, so the Settings row is retired and a choice
 * stored earlier is cleared.
 */
object DolbyVisionSettings {
    private val prefs by lazy { App.context.getSharedPreferences("strmr", Context.MODE_PRIVATE) }
    private const val KEY = "dolbyVisionProfile7"

    val profile7Enabled: Boolean
        get() {
            if (prefs.contains(KEY)) prefs.edit().remove(KEY).apply()
            return true
        }
}
