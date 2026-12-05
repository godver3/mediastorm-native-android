package com.strmr.tv.ui.settings

import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride

/**
 * Settings › Playback › Auto Switch Sources: a movie or episode moves to another source by
 * itself when the server reports its source broken or too slow, or playback keeps stalling
 * (player/AutoSwitch). Follows the profile's `clientUI.autoSwitchSources` (settings.json);
 * on when it doesn't say. The Settings row and this device's override are retired: turning it
 * off only leaves a broken source stalling, so an override stored earlier is cleared.
 */
object AutoSwitchSettings {
    val setting = deviceOverride("autoSwitchSources", OverrideCodec.bool, server = { ServerUI.clientUI.autoSwitchSources }) { true }

    init { setting.override = null }

    val enabled: Boolean get() = setting.value
}
