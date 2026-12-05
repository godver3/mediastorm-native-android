package com.strmr.mobile.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.strmr.tv.ui.settings.AccentColor

/**
 * The accent (the TV apps' tint), for primary actions, progress and selection: the profile's
 * `display.appearance.accentColor`, else the brand amber. Compose state, so it follows profile changes.
 */
val Accent: Color get() = AccentColor.current
val BrandBackground = Color(0xFF0D0F12)

/**
 * Material 3's dark scheme over the TV apps' near-black, with NEUTRAL primary and secondary
 * containers: the accent marks only selected / focused / active state (as the iPhone app), so
 * Material's defaults that paint ordinary actions with `primary` (filled and text buttons,
 * spinners, tonal buttons) come out white and grey. Selection controls take the accent through
 * [Accented]; state colours elsewhere use [Accent] directly.
 * Fixed (no wallpaper colours), so the app looks the same on every phone.
 */
private val Scheme = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A3C40),
    onPrimaryContainer = Color.White,
    inversePrimary = Color(0xFF45474B),
    secondary = Color(0xFFC6C6CA),
    onSecondary = Color(0xFF2E3034),
    secondaryContainer = Color(0xFF34363A),
    onSecondaryContainer = Color(0xFFF2F2F2),
    tertiary = Color(0xFFB2CFA8),
    onTertiary = Color(0xFF1E361A),
    tertiaryContainer = Color(0xFF344D2F),
    onTertiaryContainer = Color(0xFFCDEBC2),
    background = BrandBackground,
    onBackground = Color(0xFFE9E2D4),
    surface = BrandBackground,
    onSurface = Color(0xFFE9E2D4),
    surfaceVariant = Color(0xFF2A2721),
    onSurfaceVariant = Color(0xFFCFC6B2),
    surfaceTint = Color(0xFF34363A),
    inverseSurface = Color(0xFFE9E2D4),
    inverseOnSurface = Color(0xFF34302A),
    outline = Color(0xFF989080),
    outlineVariant = Color(0xFF4D4637),
    surfaceDim = BrandBackground,
    surfaceBright = Color(0xFF34322E),
    surfaceContainerLowest = Color(0xFF08090B),
    surfaceContainerLow = Color(0xFF15171A),
    surfaceContainer = Color(0xFF1A1C20),
    surfaceContainerHigh = Color(0xFF24262A),
    surfaceContainerHighest = Color(0xFF2F3135),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

/** The scheme with the accent as primary and a tinted secondary container, for selection controls. */
private fun accentedScheme(base: ColorScheme, accent: Color): ColorScheme = base.copy(
    primary = accent,
    onPrimary = AccentColor.onColor(accent),
    primaryContainer = lerp(accent, BrandBackground, 0.6f),
    onPrimaryContainer = lerp(accent, Color.White, 0.7f),
    secondaryContainer = lerp(accent, BrandBackground, 0.7f),
    onSecondaryContainer = lerp(accent, Color.White, 0.8f),
)

/**
 * Selected / active state: switches, checkboxes, radio buttons, sliders, progress, selected
 * chips and the navigation bar's selection take the accent inside this.
 */
@Composable
fun Accented(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val accent = Accent
    val scheme = remember(base, accent) { accentedScheme(base, accent) }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}

@Composable
fun MediaStormTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
