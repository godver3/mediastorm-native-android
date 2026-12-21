package com.strmr.tv.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

/**
 * Settings › Appearance › Background: the colour behind every tab and page. This device's choice over the profile's `display.appearance.backgroundColor` (the
 * nearest of these colours); Graphite, the tvOS app's page grey, when neither says.
 */
object AppearanceSettings {
    enum class Background(private val english: String, val color: Color) {
        GRAPHITE(trMark("Graphite"), Color(0xFF1C1C1C)),
        SLATE(trMark("Slate"), Color(0xFF1E2228)),
        MIDNIGHT(trMark("Midnight"), Color(0xFF0D0F12)),
        NAVY(trMark("Navy"), Color(0xFF111A2B)),
        PLUM(trMark("Plum"), Color(0xFF1D1422)),
        FOREST(trMark("Forest"), Color(0xFF111C16)),
        BLACK(trMark("Black"), Color(0xFF000000));

        val label: String get() = tr(english)
    }

    val setting = deviceOverride(
        "pageBackground", OverrideCodec.enum<Background>(),
        server = { fromHex(ServerUI.display.backgroundColor) },
    ) { Background.GRAPHITE }

    val background: Background get() = setting.value

    /**
     * Background Blur: this device only (no server field). On, every page shows a heavily
     * blurred copy of the last focused title's backdrop under the colour.
     */
    val blurSetting = deviceOverride("pageBackgroundBlur", OverrideCodec.bool) { false }

    val blur: Boolean get() = blurSetting.value

    /** Null follows the server. */
    fun choose(value: Background?) { setting.override = value }

    /** The colour nearest `#RRGGBB` (a name is accepted too); null when unreadable. */
    fun fromHex(raw: String?): Background? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        Background.entries.firstOrNull { it.name.equals(text, ignoreCase = true) }?.let { return it }
        val hex = text.removePrefix("#")
        if (hex.length != 6) return null
        val rgb = hex.toIntOrNull(16) ?: return null
        val r = (rgb shr 16) and 0xFF; val g = (rgb shr 8) and 0xFF; val b = rgb and 0xFF
        return Background.entries.minBy {
            val c = it.color.toArgb()
            val dr = ((c shr 16) and 0xFF) - r; val dg = ((c shr 8) and 0xFF) - g; val db = (c and 0xFF) - b
            dr * dr + dg * dg + db * db
        }
    }
}
