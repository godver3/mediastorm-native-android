package com.strmr.tv.ui.settings

import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride

/**
 * Settings › Appearance › Show Clock: the current time at the top right of Home and of the
 * player's chrome. This device's choice over the profile's `clientUI.showClock`; on by default.
 */
object ClockSettings {
    val setting = deviceOverride("showClock", OverrideCodec.bool, server = { ServerUI.clientUI.showClock }) { true }

    val enabled: Boolean get() = setting.value

    /** Null follows the server. */
    fun set(value: Boolean?) { setting.override = value }
}
