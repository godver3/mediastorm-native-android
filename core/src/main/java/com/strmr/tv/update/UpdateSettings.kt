package com.strmr.tv.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

/** Settings › Updates › Automatic Updates, kept on this device. */
object UpdateSettings {
    enum class Mode(private val englishLabel: String, private val englishDetail: String) {
        /** Download in the background; install when the app is left, or ask where the system must. */
        Auto(trMark("On"), trMark("Download new builds and install them when you leave the app")),
        /** Download in the background, then ask before installing. */
        Ask(trMark("Ask First"), trMark("Download new builds, then ask before installing")),
        Off(trMark("Off"), trMark("Only check from this screen"));

        val label: String get() = tr(englishLabel)
        val detail: String get() = tr(englishDetail)
    }

    private val prefs by lazy { App.context.getSharedPreferences("strmr", Context.MODE_PRIVATE) }
    private const val KEY = "updateMode"

    var mode by mutableStateOf(read())
        private set

    fun set(value: Mode) {
        mode = value
        prefs.edit().putString(KEY, value.name).apply()
    }

    /** On → Ask First → Off → On. */
    fun cycle() = set(Mode.entries[(mode.ordinal + 1) % Mode.entries.size])

    private fun read(): Mode = prefs.getString(KEY, null)?.let { name -> Mode.entries.firstOrNull { it.name == name } } ?: Mode.Auto
}
