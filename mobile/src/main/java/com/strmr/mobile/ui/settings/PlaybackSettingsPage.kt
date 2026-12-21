package com.strmr.mobile.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.strmr.mobile.player.PlayerPrefs
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.playbackSettings
import com.strmr.tv.app.tr
import com.strmr.tv.app.trCount
import com.strmr.tv.live.LiveHlsPreference
import com.strmr.tv.player.TrackOverrides
import com.strmr.tv.ui.settings.LanguageChoices
import com.strmr.tv.ui.settings.CreditsDetectionSettings
import com.strmr.tv.ui.settings.TrailerSettings
import com.strmr.tv.ui.settings.loadTrackDefaults

/**
 * Settings › Playback: the TV's track overrides (each Default, the server's value, or this
 * device's), audio format, the phone player's rotation and background playback, source
 * switching, trailers, Dolby Vision Profile 7 and the live HLS reset.
 */
@Composable
fun PlaybackSettingsPage() {
    val o = TrackOverrides
    LaunchedEffect(Unit) { runCatching { loadTrackDefaults() } }
    LaunchedEffect(Unit) {
        runCatching {
            val settings = ApiClient.playbackSettings()
            TrailerSettings.serverValue = settings.autoPlayTrailers
            CreditsDetectionSettings.serverValue = settings.creditsDetection
        }
    }

    SettingsPage(tr("Playback")) {
        SettingsSection(
            tr("Subtitles"),
            tr("Foreign Audio shows forced subtitles for audio in your language and full ones for any other. Translation translates English subtitles when none are in your language."),
        ) {
            val modes = TrackOverrides.modes
            OverrideRow(
                tr("Subtitles"), modes.map { o.modeName(it) }, o.subtitleMode?.let { modes.indexOf(it) }?.takeIf { it >= 0 },
                o.serverSubtitleMode?.let { o.modeName(it) },
            ) { i -> o.chooseSubtitleMode(i?.let { modes[it] }) }
            LanguageRow(tr("Subtitle Language"), o.subtitleLanguage, o.serverSubtitleLanguage, regional = false, o::chooseSubtitleLanguage)
            if (o.serverTranslation == false) {
                // The server's switch is the admin's: a device can turn translation off, never on.
                ValueRow(tr("Subtitle Translation"), tr("Off (disabled on server)"))
            } else {
                OverrideRow(
                    tr("Subtitle Translation"), listOf(tr("Off"), tr("On")), o.translation?.let { if (it) 1 else 0 },
                    o.serverTranslation?.let(::onOff),
                ) { i -> o.chooseTranslation(i?.let { it == 1 }) }
            }
            PageRow(tr("Subtitle Style"), SettingsKeys.SUBTITLES)
        }
        SettingsSection(tr("Audio"), tr("Audio Format picks which track starts when a source has several in your language.")) {
            LanguageRow(tr("Audio Language"), o.audioLanguage, o.serverAudioLanguage, regional = true, o::chooseAudioLanguage)
            PickerRow(tr("Audio Format"), listOf(tr("Compatible (E-AC-3)"), tr("Lossless (TrueHD)")), if (o.losslessAudio) 1 else 0) {
                o.chooseLosslessAudio(it == 1)
            }
        }
        SettingsSection(tr("Player"), tr("Follow Device Rotation starts the player or trailer the way the phone is held and turns with it. Tablets always turn freely.")) {
            val orientations = PlayerPrefs.Orientation.entries
            PickerRow(tr("Player Orientation"), orientations.map { it.title }, orientations.indexOf(PlayerPrefs.orientation)) {
                PlayerPrefs.orientation = orientations[it]
            }
            PickerRow(tr("Trailer Orientation"), orientations.map { it.title }, orientations.indexOf(PlayerPrefs.trailerOrientation)) {
                PlayerPrefs.trailerOrientation = orientations[it]
            }
            EnumOverrideRow(tr("Background Playback"), listOf(false, true), PlayerPrefs.backgroundSetting) { onOff(it) }
            OverrideRow(
                tr("Credits Detection"), listOf(tr("Off"), tr("On")), CreditsDetectionSettings.override?.let { if (it) 1 else 0 },
                CreditsDetectionSettings.serverValue?.let(::onOff), tr("Find an episode's end credits on screen when they aren't known, for Next Episode"),
            ) { i -> CreditsDetectionSettings.set(i?.let { it == 1 }) }
        }
        SettingsSection(tr("Sources")) {
            OverrideRow(
                tr("Auto-play Trailers"), listOf(tr("Off"), tr("On")), TrailerSettings.override?.let { if (it) 1 else 0 },
                TrailerSettings.serverValue?.let(::onOff), tr("Behind the details page's header"),
            ) { i -> TrailerSettings.set(i?.let { it == 1 }) }
        }
        SettingsSection(
            tr("Live TV Playback Recovery"),
            tr("After a successful HLS recovery, this device remembers HLS for that source. Reset them to try their own stream format again."),
        ) {
            var result by remember { mutableStateOf<String?>(null) }
            ValueRow(tr("Try Direct Again"), result.orEmpty()) {
                result = when (val count = LiveHlsPreference.resetAll()) {
                    0 -> tr("Nothing to reset")
                    else -> trCount(count, "Reset %d source", "Reset %d sources")
                }
            }
        }
    }
}

/** A language override; with [regional], each regional dub ("French (Canada)") follows its language. */
@Composable
private fun LanguageRow(title: String, value: String?, server: String?, regional: Boolean, set: (String?) -> Unit) {
    val options = remember(regional) { LanguageChoices.options(regional) }
    OverrideRow(
        title, options.map { it.name },
        // An override outside the list still shows by name.
        LanguageChoices.indexOf(options, value)?.takeIf { it >= 0 },
        server?.let { TrackOverrides.languageName(it) },
        currentName = value?.let { TrackOverrides.languageName(it) },
    ) { i -> set(i?.let { options[it].settingCode }) }
}
