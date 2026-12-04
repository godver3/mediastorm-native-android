package com.strmr.tv.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Settings › Menu › Menu Style: the top tab bar (the default) or a side menu, Expo's TV drawer.
 * This device's choice over the profile's `clientUI.menuStyle` ("side" / "drawer" or "top").
 * "Show Rail When Closed" follows the profile's `hideTvDrawerRail` unless this device chooses.
 */
object MenuStyle {
    private const val LOG = "Menu"
    private val prefs by lazy { App.context.getSharedPreferences("strmr.menuStyle", Context.MODE_PRIVATE) }

    val setting = deviceOverride("side", OverrideCodec.bool, prefs = "strmr.menuStyle", server = { fromServer(ServerUI.clientUI.menuStyle) }) { false }

    /** True for the side menu. */
    val side: Boolean get() = setting.value

    /** "side" / "drawer" / "rail" is the side menu; "top" / "tabs" / "bar" the tab bar. */
    fun fromServer(raw: String?): Boolean? = when (raw?.normalizedEnumKey()) {
        "side", "drawer", "rail", "sidemenu" -> true
        "top", "tabs", "bar", "topbar", "tabbar" -> false
        else -> null
    }

    /** This device's rail choice; null follows the profile. */
    var railOverride by mutableStateOf(if (prefs.contains("showRail")) prefs.getBoolean("showRail", true) else null)
        private set

    /** The profile's (or its device override's) `hideTvDrawerRail`, as last loaded by [MenuTabs.refresh]. */
    var profileHidesRail by mutableStateOf(false)
        internal set

    val showsRail get() = railOverride ?: !profileHidesRail

    /** Null follows the server. */
    fun chooseSide(value: Boolean?) {
        setting.override = value
        AppLog.i(LOG, "style ${if (side) "side" else "top"} (${if (value == null) "default" else "chosen"})")
    }

    fun chooseRail(value: Boolean?) {
        railOverride = value
        prefs.edit().apply { if (value == null) remove("showRail") else putBoolean("showRail", value) }.apply()
        AppLog.i(LOG, "rail ${value ?: "default"} (shows: $showsRail)")
    }
}
