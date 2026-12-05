package com.strmr.tv.ui.settings

import androidx.compose.ui.graphics.Color
import com.strmr.tv.app.ServerUI

/**
 * The app's accent: the profile's `display.appearance.accentColor` (as the web client applies
 * it), else a soft grey. Reads Compose state, so themes built from it follow profile changes.
 */
object AccentColor {
    /** The default when the profile sets none: a soft grey (#C7CAD6), as on Apple. */
    val Brand = Color(0xFFC7CAD6)

    val current: Color get() = parse(ServerUI.display.accentColor) ?: Brand

    /** `#RRGGBB` (or `RRGGBB`) to a colour; null when empty or unreadable. */
    fun parse(raw: String?): Color? {
        val hex = raw?.trim()?.removePrefix("#")?.takeIf { it.length == 6 } ?: return null
        val rgb = hex.toLongOrNull(16) ?: return null
        return Color(0xFF000000 or rgb)
    }

    /** Black or white, whichever reads on [color]. */
    fun onColor(color: Color): Color {
        val l = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
        return if (l > 0.55f) Color.Black else Color.White
    }
}
