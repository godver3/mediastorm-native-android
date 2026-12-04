package com.strmr.tv.ui.settings

import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride

/**
 * Settings › Home › Home / Details Title Logo Size: scales the title logos on Home (Focused
 * Title Info and Top Carousel) and, separately, on details pages. This device's choices over the
 * profile's `clientUI.homeLogoScale` / `detailsLogoScale`; 100% when neither says.
 */
object LogoSettings {
    enum class Scale(val percent: Int) {
        P25(25), P50(50), P75(75), P100(100), P125(125), P150(150);

        val label get() = "$percent%"
        val factor get() = percent / 100f

        companion object {
            /** The size nearest a server factor (1.0 = 100%). */
            fun nearest(factor: Double?): Scale? =
                factor?.takeIf { it.isFinite() && it > 0 }?.let { f -> entries.minBy { kotlin.math.abs(it.factor - f) } }

            internal fun ofPercent(percent: Int?) = entries.firstOrNull { it.percent == percent }
        }
    }

    /** Where a title logo is drawn, each with its own size. */
    enum class Place { HOME, DETAILS }

    private val percentCodec = object : OverrideCodec<Scale> {
        override fun read(prefs: android.content.SharedPreferences, key: String) =
            if (prefs.contains(key)) Scale.ofPercent(runCatching { prefs.getInt(key, 100) }.getOrNull()) else null
        override fun write(editor: android.content.SharedPreferences.Editor, key: String, value: Scale) { editor.putInt(key, value.percent) }
    }

    val homeSetting = deviceOverride("logoScale", percentCodec, server = { Scale.nearest(ServerUI.clientUI.homeLogoScale) }) { Scale.P100 }
    val detailsSetting = deviceOverride("detailsLogoScale", percentCodec, server = { Scale.nearest(ServerUI.clientUI.detailsLogoScale) }) { Scale.P100 }

    val scale: Scale get() = homeSetting.value
    val detailsScale: Scale get() = detailsSetting.value

    fun scale(place: Place) = if (place == Place.DETAILS) detailsScale else scale

    /** Null follows the server. */
    fun set(value: Scale?) { homeSetting.override = value }

    /** Null follows the server. */
    fun setDetails(value: Scale?) { detailsSetting.override = value }
}
