package com.strmr.tv.ui.settings

import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride

/**
 * Settings › Playback › Auto Switch Sources: a movie or episode moves to another source by
 * itself when the server reports its source broken or too slow, or playback keeps stalling
 * (player/AutoSwitch). This device's choice over the profile's `clientUI.autoSwitchSources`;
 * on when neither says.
 */
object AutoSwitchSettings {
    val setting = deviceOverride("autoSwitchSources", OverrideCodec.bool, server = { ServerUI.clientUI.autoSwitchSources }) { true }

    val enabled: Boolean get() = setting.value

    /** Null follows the server. */
    fun set(value: Boolean?) { setting.override = value }
}
