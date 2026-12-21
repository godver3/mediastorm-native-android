package com.strmr.mobile.player

import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.App
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

/**
 * The phone player's device settings, kept across sessions: how it is oriented (the iPhone
 * app's Player Orientation, landscape until the viewer picks another) and whether audio keeps
 * playing with the app in the background (the Expo player's `playInBackground`). The player's
 * Settings sheet changes both; Settings › Playback can offer them too.
 */
object PlayerPrefs {
    enum class Orientation(private val english: String) {
        LANDSCAPE(trMark("Landscape")),
        PORTRAIT(trMark("Portrait")),
        DEVICE(trMark("Follow Device Rotation"));

        val title: String get() = tr(english)
    }

    private val prefs by lazy { App.context.getSharedPreferences("strmr", Context.MODE_PRIVATE) }
    private const val ORIENTATION_KEY = "phonePlayerOrientation"
    private const val TRAILER_ORIENTATION_KEY = "phoneTrailerOrientation"
    private const val BACKGROUND_KEY = "phonePlayerBackgroundAudio"

    private var orientationState by mutableStateOf(readOrientation(ORIENTATION_KEY, Orientation.LANDSCAPE))
    private var trailerOrientationState by mutableStateOf(readOrientation(TRAILER_ORIENTATION_KEY, Orientation.DEVICE))

    /** A trailer is playing: [current] then reads and writes [trailerOrientation]. */
    var trailerPlaying by mutableStateOf(false)
    /** This device's choice over the profile's `clientUI.playerBackgroundAudio`; off when neither says. */
    val backgroundSetting = com.strmr.tv.app.deviceOverride(
        BACKGROUND_KEY, com.strmr.tv.app.OverrideCodec.bool, server = { com.strmr.tv.app.ServerUI.clientUI.playerBackgroundAudio },
    ) { false }

    var orientation: Orientation
        get() = orientationState
        set(value) {
            orientationState = value
            prefs.edit().putString(ORIENTATION_KEY, value.name).apply()
        }

    /** Trailers' own orientation (the iPhone app's Trailer Orientation), following the device until picked. */
    var trailerOrientation: Orientation
        get() = trailerOrientationState
        set(value) {
            trailerOrientationState = value
            prefs.edit().putString(TRAILER_ORIENTATION_KEY, value.name).apply()
        }

    /** The orientation for what's playing now: the trailer's while a trailer plays, else the player's. */
    var current: Orientation
        get() = if (trailerPlaying) trailerOrientation else orientation
        set(value) { if (trailerPlaying) trailerOrientation = value else orientation = value }

    var backgroundAudio: Boolean
        get() = backgroundSetting.value
        set(value) { backgroundSetting.override = value }

    private fun readOrientation(key: String, default: Orientation): Orientation =
        prefs.getString(key, null)?.let { runCatching { Orientation.valueOf(it) }.getOrNull() } ?: default
}

/**
 * The player activity's requested orientation: a tablet turns freely; a phone follows the
 * choice (Follow Device Rotation still honours the system's rotation lock, as iOS does).
 */
fun playerOrientation(tablet: Boolean, choice: PlayerPrefs.Orientation): Int = when {
    tablet -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    choice == PlayerPrefs.Orientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    choice == PlayerPrefs.Orientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    else -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
}
